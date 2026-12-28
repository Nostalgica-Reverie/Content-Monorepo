package creepereater.l4jaddons.compat;

public record CharacterEvent(int codepoint) {
   public String codepointAsString() {
      return Character.toString(codepoint);
   }
}
