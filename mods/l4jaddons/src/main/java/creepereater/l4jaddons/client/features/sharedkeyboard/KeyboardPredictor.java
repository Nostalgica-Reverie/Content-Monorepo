package creepereater.l4jaddons.client.features.sharedkeyboard;

import creepereater.l4jaddons.L4JAddons;
import io.github.mightguy.spellcheck.symspell.common.DictionaryItem;
import io.github.mightguy.spellcheck.symspell.common.Murmur3HashFunction;
import io.github.mightguy.spellcheck.symspell.common.QwertyDistance;
import io.github.mightguy.spellcheck.symspell.common.SpellCheckSettings;
import io.github.mightguy.spellcheck.symspell.common.SuggestionItem;
import io.github.mightguy.spellcheck.symspell.common.Verbosity;
import io.github.mightguy.spellcheck.symspell.common.WeightedDamerauLevenshteinDistance;
import io.github.mightguy.spellcheck.symspell.exception.SpellCheckException;
import io.github.mightguy.spellcheck.symspell.impl.InMemoryDataHolder;
import io.github.mightguy.spellcheck.symspell.impl.SymSpellCheck;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class KeyboardPredictor {
   private static final int LIMIT = 5;
   private static final int PREFIX_SIZE = 6;
   private static final int BUCKET_SIZE = 24;
   private static final String DICTIONARY_PATH = "assets/l4jaddons/keyboard/frequency_dictionary_en_82_765.txt";
   private static final AtomicBoolean STARTED = new AtomicBoolean();
   private static final AtomicReference<Model> MODEL = new AtomicReference<>();

   private KeyboardPredictor() {
   }

   public static void warm() {
      start();
   }

   public static boolean ready() {
      return MODEL.get() != null;
   }

   public static PredictionSet suggest(String text, int cursor) {
      start();
      Model model = MODEL.get();
      return model == null ? PredictionSet.EMPTY : model.suggest(text, cursor);
   }

   private static void start() {
      if (!STARTED.compareAndSet(false, true)) {
         return;
      }

      Thread thread = new Thread(() -> {
         try {
            MODEL.set(load());
         } catch (RuntimeException ex) {
            L4JAddons.LOGGER.error("Failed to load keyboard predictor", ex);
         }
      }, "l4jaddons-keyboard-predictor");
      thread.setDaemon(true);
      thread.start();
   }

   private static Model load() {
      SpellCheckSettings settings = SpellCheckSettings.builder()
         .verbosity(Verbosity.ALL)
         .topK(BUCKET_SIZE)
         .lowerCaseTerms(true)
         .maxEditDistance(2.0)
         .prefixLength(7)
         .ignoreUnknown(true)
         .build();
      InMemoryDataHolder holder = new InMemoryDataHolder(settings, new Murmur3HashFunction());
      Map<String, List<RankedWord>> buckets = new HashMap<>();
      int maxLength = 0;

      try (InputStream stream = KeyboardPredictor.class.getClassLoader().getResourceAsStream(DICTIONARY_PATH)) {
         if (stream == null) {
            throw new IllegalStateException("Missing keyboard dictionary: " + DICTIONARY_PATH);
         }

         try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
               int split = line.indexOf(' ');
               if (split <= 0) {
                  continue;
               }

               String term = line.substring(0, split).trim().toLowerCase(Locale.ROOT);
               if (!isDictionaryWord(term)) {
                  continue;
               }

               double count = Double.parseDouble(line.substring(split + 1).trim());
               maxLength = Math.max(maxLength, term.length());
               addBuckets(buckets, term, count);

               try {
                  holder.addItem(new DictionaryItem(term, count, 0.0));
               } catch (SpellCheckException ex) {
                  throw new IllegalStateException("Failed to load keyboard dictionary entry: " + term, ex);
               }
            }
         }
      } catch (IOException ex) {
         throw new IllegalStateException("Failed to read keyboard dictionary", ex);
      }

      settings.setMaxLength(maxLength);
      WeightedDamerauLevenshteinDistance distance = new WeightedDamerauLevenshteinDistance(
         settings.getDeletionWeight(),
         settings.getInsertionWeight(),
         settings.getReplaceWeight(),
         settings.getTranspositionWeight(),
         new QwertyDistance()
      );
      return new Model(new SymSpellCheck(holder, distance, settings), buckets);
   }

   private static void addBuckets(Map<String, List<RankedWord>> buckets, String term, double count) {
      int length = Math.min(PREFIX_SIZE, term.length());

      for (int i = 1; i <= length; i++) {
         String prefix = term.substring(0, i);
         List<RankedWord> words = buckets.computeIfAbsent(prefix, key -> new ArrayList<>());
         insert(words, new RankedWord(term, count));
      }
   }

   private static void insert(List<RankedWord> words, RankedWord word) {
      int index = 0;

      while (index < words.size()) {
         RankedWord current = words.get(index);
         if (word.count() > current.count() || word.count() == current.count() && word.term().compareTo(current.term()) < 0) {
            break;
         }

         index++;
      }

      if (index < BUCKET_SIZE) {
         words.add(index, word);
         if (words.size() > BUCKET_SIZE) {
            words.remove(words.size() - 1);
         }
      }
   }

   private static boolean isDictionaryWord(String term) {
      if (term.isEmpty()) {
         return false;
      }

      for (int i = 0; i < term.length(); i++) {
         if (!Character.isLetter(term.charAt(i))) {
            return false;
         }
      }

      return true;
   }

   private static boolean isWordChar(char value) {
      return Character.isLetter(value);
   }

   public record PredictionSet(String text, int start, int cursor, String token, List<String> suggestions) {
      public static final PredictionSet EMPTY = new PredictionSet("", 0, 0, "", List.of());

      public boolean isEmpty() {
         return this.suggestions.isEmpty();
      }
   }

   private record Query(String text, int start, int cursor, String token, String bucket) {
   }

   private record RankedWord(String term, double count) {
   }

   private static final class Model {
      private final SymSpellCheck checker;
      private final Map<String, List<RankedWord>> buckets;

      private Model(SymSpellCheck checker, Map<String, List<RankedWord>> buckets) {
         this.checker = checker;
         this.buckets = buckets;
      }

      private PredictionSet suggest(String text, int cursor) {
         Query query = this.query(text, cursor);
         if (query == null) {
            return PredictionSet.EMPTY;
         }

         List<String> suggestions = new ArrayList<>(LIMIT);
         List<RankedWord> words = this.buckets.get(query.bucket());
         if (words != null) {
            for (RankedWord word : words) {
               if (word.term().startsWith(query.token()) && !word.term().equals(query.token())) {
                  suggestions.add(word.term());
                  if (suggestions.size() == LIMIT) {
                     break;
                  }
               }
            }
         }

         if (suggestions.size() < LIMIT && query.token().length() >= 3) {
            try {
               List<SuggestionItem> matches = this.checker.lookup(query.token(), Verbosity.ALL, 2.0);
               for (SuggestionItem match : matches) {
                  String term = match.getTerm().toLowerCase(Locale.ROOT);
                  if (!term.equals(query.token()) && !suggestions.contains(term)) {
                     suggestions.add(term);
                     if (suggestions.size() == LIMIT) {
                        break;
                     }
                  }
               }
            } catch (SpellCheckException ignored) {
            }
         }

         return suggestions.isEmpty() ? PredictionSet.EMPTY : new PredictionSet(
            query.text(),
            query.start(),
            query.cursor(),
            query.token(),
            List.copyOf(suggestions)
         );
      }

      private Query query(String text, int cursor) {
         String value = text == null ? "" : text;
         int end = Math.max(0, Math.min(cursor, value.length()));
         if (end < value.length() && isWordChar(value.charAt(end))) {
            return null;
         }

         int start = end;
         while (start > 0 && isWordChar(value.charAt(start - 1))) {
            start--;
         }

         if (start == end) {
            return null;
         }

         String token = value.substring(start, end).toLowerCase(Locale.ROOT);
         if (!isDictionaryWord(token)) {
            return null;
         }

         return new Query(value, start, end, token, token.substring(0, Math.min(PREFIX_SIZE, token.length())));
      }
   }
}
