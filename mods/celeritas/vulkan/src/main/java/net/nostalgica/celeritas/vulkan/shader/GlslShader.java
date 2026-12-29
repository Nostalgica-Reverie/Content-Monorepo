package net.nostalgica.celeritas.vulkan.shader;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One parsed GLSL stage. Interface declarations (uniforms, inputs, outputs, blocks) are pulled out into lists, because
 * their Vulkan form depends on the whole program. Everything else stays as token ranges.
 */
public final class GlslShader {
    public static final int VERTEX = 0x8B31, FRAGMENT = 0x8B30, GEOMETRY = 0x8DD9;

    record Uniform(String name, String emitName, GlslType type, double[] initial, Map<String, Integer> layout) {
    }

    /** {@code interpolation} holds flat, noperspective, centroid and so on, ready to print. */
    record Variable(String name, String emitName, GlslType type, Map<String, Integer> layout, String interpolation) {
    }

    /** {@code storage}: uniform, buffer, in or out. {@code instance} may be null. */
    record Block(String storage, String name, String instance, int[] instanceDimensions, List<BlockField> fields, Map<String, Integer> layout, String qualifiers) {
    }

    record BlockField(String name, String emitName, GlslType type, String qualifiers, boolean unsized) {
    }

    /** Words that became keywords or built-in names after the version that shaders may use them in. */
    private static final Map<String, Integer> KEYWORDS = new HashMap<>();
    /** Function names of GLSL 450 that older shaders use for their own variables or functions. */
    private static final Set<String> FUNCTIONS = Set.of("texture", "textureLod", "textureProj", "textureGrad", "textureSize", "textureOffset",
            "texelFetch", "textureGather", "textureProjLod", "textureProjGrad", "textureLodOffset", "textureQueryLod", "textureQueryLevels", "textureSamples");
    private static final Set<String> QUALIFIERS = Set.of("attribute", "varying", "uniform", "buffer", "in", "out", "inout", "const", "flat", "smooth",
            "noperspective", "centroid", "sample", "patch", "invariant", "precise", "highp", "mediump", "lowp", "coherent", "volatile", "restrict",
            "readonly", "writeonly", "shared", "layout");

    static {
        String[][] words = {
                {"130", "flat smooth noperspective uint uvec2 uvec3 uvec4 switch case default isampler1D isampler2D isampler3D usampler1D usampler2D usampler3D"},
                {"140", "layout"},
                {"400", "sample patch subroutine precise dvec2 dvec3 dvec4 double"},
                {"420", "coherent volatile restrict readonly writeonly atomic_uint image1D image2D image3D imageCube image2DArray imageBuffer resource"},
                {"430", "buffer shared"},
                {"999", "input output common partition active filter sizeof cast namespace using asm class union enum typedef template this goto inline noinline "
                        + "public static extern external interface long short half fixed superp hvec2 hvec3 hvec4 fvec2 fvec3 fvec4 "
                        + "sampler samplerShadow texture1D texture2D texture3D textureCube texture1DArray texture2DArray textureBuffer texture2DRect texture2DMS "
                        + "subpassInput noise1 noise2 noise3 noise4 shadow1D shadow2D"},
        };
        for (String[] group : words) for (String word : group[1].split(" ")) KEYWORDS.put(word, Integer.parseInt(group[0]));
    }

    public final int stage;
    final int version;
    final boolean modernKeywords;
    final List<Token> tokens;
    final Map<String, GlslType.Struct> structs = new LinkedHashMap<>();
    final Map<String, Uniform> uniforms = new LinkedHashMap<>();
    final Map<String, Variable> inputs = new LinkedHashMap<>();
    final Map<String, Variable> outputs = new LinkedHashMap<>();
    final List<Block> blocks = new ArrayList<>();
    /** Global declarations and functions in source order. */
    final List<List<Token>> body = new ArrayList<>();
    /** {@code layout(...) in;} style lines. */
    final List<List<Token>> stageLayouts = new ArrayList<>();
    /** Every identifier the body mentions. */
    final Set<String> referenced = new HashSet<>();
    final Set<String> functions = new HashSet<>();
    private final Map<String, double[]> constants = new HashMap<>();
    private int at;

    public GlslShader(int stage, String source) throws GlslException {
        this(stage, new GlslPreprocessor(source));
    }

    private GlslShader(int stage, GlslPreprocessor source) throws GlslException {
        this(stage, source.version, source.version >= 130 || source.extensions.contains("GL_EXT_gpu_shader4"), source.output);
    }

    private GlslShader(int stage, int version, boolean modernKeywords, List<Token> tokens) throws GlslException {
        this.stage = stage;
        this.version = version;
        this.modernKeywords = modernKeywords;
        this.tokens = tokens;
        findFunctions();
        parse();
        for (List<Token> part : body) for (Token token : part) if (token.ident()) referenced.add(token.text());
    }

    /** GL links several objects of one stage together; here they become one source. */
    static GlslShader merge(List<GlslShader> parts) throws GlslException {
        GlslShader first = parts.getFirst();
        if (parts.size() == 1) return first;
        List<Token> tokens = new ArrayList<>();
        int version = 0;
        boolean modern = false;
        for (GlslShader part : parts) {
            tokens.addAll(part.tokens);
            version = Math.max(version, part.version);
            modern |= part.modernKeywords;
        }
        return new GlslShader(first.stage, version, modern, tokens);
    }

    boolean defines(String function) {
        return functions.contains(function);
    }

    private void findFunctions() {
        int depth = 0;
        for (int i = 0; i + 1 < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.is("{") || token.is("(")) depth++;
            else if (token.is("}") || token.is(")")) depth--;
            else
                if (depth == 0 && i > 0 && token.ident() && tokens.get(i - 1).ident() && tokens.get(i + 1).is("(")
                        && !tokens.get(i - 1).is("layout") && !token.is("layout"))
                    functions.add(token.text());
        }
    }

    /** Name to print for a user identifier; {@code call} when a parenthesis follows. */
    String rename(String name, boolean call) {
        if (name.equals("main")) return call ? "cv_main" : "cv_main_";
        if (FUNCTIONS.contains(name)) return call && !functions.contains(name) ? name : "cv_" + name;
        Integer since = KEYWORDS.get(name);
        if (since == null) return name;
        if (since == 999) return "cv_" + name;
        if (version >= since || since == 130 && modernKeywords) return name;
        // Newer constructs behind an extension appear as qualifiers, which the declaration parser has already consumed.
        return "cv_" + name;
    }

    private Token peek() throws GlslException {
        if (at >= tokens.size()) {
            throw new GlslException("ERROR: 0:" + (tokens.isEmpty() ? 1 : tokens.getLast().line()) + ": unexpected end of shader\n");
        }
        return tokens.get(at);
    }

    private boolean next(int ahead, String text) {
        return at + ahead < tokens.size() && tokens.get(at + ahead).is(text);
    }

    private void expect(String text) throws GlslException {
        if (!peek().is(text)) throw unexpected(peek());
        at++;
    }

    private static GlslException unexpected(Token token) {
        return new GlslException("ERROR: 0:" + token.line() + ": '" + token.text() + "' : syntax error\n");
    }

    /** Index of the bracket that closes the one at {@code open}. */
    static int close(List<Token> tokens, int open) throws GlslException {
        int depth = 0;
        for (int i = open; i < tokens.size(); i++) {
            String text = tokens.get(i).text();
            if (text.equals("(") || text.equals("[") || text.equals("{")) depth++;
            else if ((text.equals(")") || text.equals("]") || text.equals("}")) && --depth == 0) return i;
        }
        throw new GlslException("ERROR: 0:" + tokens.get(open).line() + ": '" + tokens.get(open).text() + "' is never closed\n");
    }

    private static final class Qualifiers {
        final Map<String, Integer> layout = new LinkedHashMap<>();
        final Set<String> words = new HashSet<>();

        boolean has(String word) {
            return words.contains(word);
        }

        String interpolation() {
            StringBuilder out = new StringBuilder();
            for (String word : new String[]{"flat", "noperspective", "centroid", "sample"}) if (words.contains(word)) out.append(word).append(' ');
            return out.toString();
        }

        String memory() {
            StringBuilder out = new StringBuilder();
            for (String word : new String[]{"coherent", "volatile", "restrict", "readonly", "writeonly"}) if (words.contains(word)) out.append(word).append(' ');
            return out.toString();
        }
    }

    private boolean qualifierAt() {
        Token token = tokens.get(at);
        if (!QUALIFIERS.contains(token.text())) return false;
        // Old shaders may have a variable or type called "sample" or "buffer"; a qualifier is followed by another word.
        return token.is("layout") ? next(1, "(") : at + 1 < tokens.size() && tokens.get(at + 1).ident();
    }

    private Qualifiers qualifiers() throws GlslException {
        Qualifiers out = new Qualifiers();
        while (at < tokens.size() && qualifierAt()) {
            Token token = tokens.get(at++);
            if (!token.is("layout")) {
                out.words.add(token.text());
                continue;
            }
            int end = close(tokens, at);
            for (int i = at + 1; i < end; i++) {
                String key = tokens.get(i).text();
                int value = 1;
                if (tokens.get(i + 1).is("=")) {
                    int stop = i + 2;
                    while (stop < end && !tokens.get(stop).is(",")) stop++;
                    value = integer(tokens.subList(i + 2, stop));
                    i = stop - 1;
                }
                out.layout.put(key, value);
                i++;
            }
            at = end + 1;
        }
        return out;
    }

    private int integer(List<Token> expression) throws GlslException {
        double[] value = new ConstantExpression(expression, constants::get).evaluate();
        if (value == null) throw new GlslException("ERROR: 0:" + expression.getFirst().line() + ": constant integer expression expected\n");
        return (int) value[0];
    }

    private void parse() throws GlslException {
        while (at < tokens.size()) {
            if (peek().is(";")) {
                at++;
                continue;
            }
            if (peek().is("precision")) {
                while (!peek().is(";")) at++;
                continue;
            }
            int start = at;
            Qualifiers qualifiers = qualifiers();
            Token word = peek();
            if ((word.is("in") || word.is("out") || word.is("uniform") || word.is("buffer")) && next(1, ";")) {
                at += 2;
                if (word.is("in") || word.is("out")) stageLayouts.add(tokens.subList(start, at));
                continue;
            }
            if (!word.ident()) throw unexpected(word);
            if (at > start && (next(1, ";") || next(1, ","))) {
                // Redeclarations such as "invariant gl_Position;". Positions are always invariant here.
                while (!peek().is(";")) at++;
                continue;
            }
            GlslType type;
            if (word.is("struct")) {
                type = struct();
                if (peek().is(";")) continue;
            } else if (next(1, "{")) {
                block(qualifiers);
                continue;
            } else {
                at++;
                type = new GlslType(word.text(), new int[0], structs.get(word.text()));
            }
            int[] outer = dimensions(null);
            if (peek().ident() && next(1, "(") && !qualifiers.has("uniform")) {
                functions.add(peek().text());
                int end = close(tokens, at + 1) + 1;
                if (end < tokens.size() && tokens.get(end).is("{")) end = close(tokens, end);
                at = end + 1;
                body.add(tokens.subList(start, Math.min(at, tokens.size())));
                continue;
            }
            declarators(start, qualifiers, type, outer);
        }
        at = 0;
    }

    private GlslType struct() throws GlslException {
        at++;
        String name = peek().is("{") ? "cv_struct" + structs.size() : tokens.get(at++).text();
        expect("{");
        List<GlslType.Field> fields = new ArrayList<>();
        for (BlockField field : fields()) fields.add(new GlslType.Field(field.name, field.emitName, field.type));
        GlslType.Struct struct = new GlslType.Struct(name, fields);
        structs.put(name, struct);
        return new GlslType(name, new int[0], struct);
    }

    /** Reads members up to and including the closing brace. */
    private List<BlockField> fields() throws GlslException {
        List<BlockField> out = new ArrayList<>();
        while (!peek().is("}")) {
            Qualifiers qualifiers = qualifiers();
            Token typeName = tokens.get(at++);
            if (!typeName.ident()) throw unexpected(typeName);
            int[] outer = dimensions(null);
            String layout = qualifiers.layout.containsKey("row_major") ? "layout(row_major) " : qualifiers.layout.containsKey("column_major") ? "layout(column_major) " : "";
            do {
                Token name = peek();
                if (!name.ident()) throw unexpected(name);
                at++;
                boolean unsized = next(0, "[") && next(1, "]");
                int[] dimensions = join(dimensions(null), outer);
                out.add(new BlockField(name.text(), rename(name.text(), false), new GlslType(scalar(typeName.text()), dimensions, structs.get(typeName.text())),
                        layout + qualifiers.interpolation() + qualifiers.memory(), unsized));
            } while (next(0, ",") && at++ >= 0);
            expect(";");
        }
        at++;
        return out;
    }

    private void block(Qualifiers qualifiers) throws GlslException {
        String storage = qualifiers.has("uniform") ? "uniform" : qualifiers.has("buffer") ? "buffer" : qualifiers.has("in") ? "in" : qualifiers.has("out") ? "out" : null;
        if (storage == null) throw unexpected(peek());
        String name = tokens.get(at).text();
        at += 2;
        List<BlockField> fields = fields();
        String instance = null;
        int[] dimensions = {};
        if (peek().ident()) {
            instance = tokens.get(at++).text();
            dimensions = dimensions(null);
        }
        expect(";");
        if (name.equals("gl_PerVertex")) return;
        blocks.add(new Block(storage, name, instance, dimensions, fields, qualifiers.layout, qualifiers.interpolation() + qualifiers.memory()));
    }

    /** Array suffix at the cursor. An empty size is 0, or the length of {@code initial} when known. */
    private int[] dimensions(double[] initial) throws GlslException {
        int[] out = {};
        while (at < tokens.size() && tokens.get(at).is("[")) {
            int end = close(tokens, at);
            int size = end == at + 1 ? initial == null ? 0 : initial.length : integer(tokens.subList(at + 1, end));
            out = join(out, new int[]{size});
            at = end + 1;
        }
        return out;
    }

    private static int[] join(int[] first, int[] second) {
        int[] out = new int[first.length + second.length];
        System.arraycopy(first, 0, out, 0, first.length);
        System.arraycopy(second, 0, out, first.length, second.length);
        return out;
    }

    /** Metal has no doubles; they are stored and computed as floats. */
    static String scalar(String type) {
        return type.equals("double") ? "float" : type.startsWith("dvec") || type.startsWith("dmat") ? type.substring(1) : type;
    }

    private void declarators(int start, Qualifiers qualifiers, GlslType type, int[] outer) throws GlslException {
        boolean uniform = qualifiers.has("uniform");
        boolean input = qualifiers.has("attribute") || qualifiers.has("in") || qualifiers.has("varying") && stage == FRAGMENT;
        boolean output = qualifiers.has("out") || qualifiers.has("varying") && stage == VERTEX;
        boolean plain = !uniform && !input && !output;
        while (true) {
            Token name = peek();
            if (!name.ident()) throw unexpected(name);
            at++;
            int sizeStart = at;
            int[] dimensions = {};
            if (!plain) {
                dimensions = join(dimensions(null), outer);
            } else {
                while (next(0, "[")) at = close(tokens, at) + 1;
            }
            double[] initial = null;
            if (next(0, "=")) {
                int from = ++at;
                while (!peek().is(",") && !peek().is(";")) at = peek().is("(") || peek().is("[") || peek().is("{") ? close(tokens, at) + 1 : at + 1;
                if (uniform || qualifiers.has("const")) initial = new ConstantExpression(tokens.subList(from, at), constants::get).evaluate();
                if (qualifiers.has("const") && initial != null && sizeStart == from - 1 && outer.length == 0) constants.put(name.text(), initial);
            }
            GlslType full = new GlslType(scalar(type.name()), dimensions, type.struct());
            if (!plain && !name.text().startsWith("gl_")) {
                String emit = rename(name.text(), false);
                if (uniform) uniforms.putIfAbsent(name.text(), new Uniform(name.text(), emit, full, initial, qualifiers.layout));
                else(input ? inputs : outputs).putIfAbsent(name.text(), new Variable(name.text(), emit, full, qualifiers.layout, qualifiers.interpolation()));
            }
            if (next(0, ",")) {
                at++;
                continue;
            }
            expect(";");
            break;
        }
        if (!plain) return;
        List<Token> kept = new ArrayList<>(tokens.subList(start, at));
        if (tokens.get(start).is("struct")) {
            // The struct itself is printed with the others; only the variables remain.
            int open = 1;
            while (!kept.get(open).is("{")) open++;
            kept.subList(0, close(kept, open) + 1).clear();
            kept.addFirst(new Token(type.name(), tokens.get(start).line(), Token.Kind.IDENT));
        }
        body.add(kept);
    }
}
