package creepereater.l4jaddons.client.features.ps3keyboard;

enum Ps3KeyboardKey {
   CHAR(-1, -1),
   SYMBOLS(0, -1),
   ACCENTS(2, -1),
   CAPS(3, -1),
   BACKSPACE(5, -1),
   SPACE(7, -1),
   NAV_UP(-1, 0),
   NAV_DOWN(-1, 1),
   NAV_LEFT(-1, 2),
   NAV_RIGHT(-1, 3),
   MODE(-1, 6),
   ENTER(-1, 8);

   private final int utilityColumn;
   private final int navigationColumn;

   Ps3KeyboardKey(int utilityColumn, int navigationColumn) {
      this.utilityColumn = utilityColumn;
      this.navigationColumn = navigationColumn;
   }

   int utilityColumn() { return this.utilityColumn; }

   int navigationColumn() { return this.navigationColumn; }

   boolean isUtility() { return this.utilityColumn >= 0; }
}
