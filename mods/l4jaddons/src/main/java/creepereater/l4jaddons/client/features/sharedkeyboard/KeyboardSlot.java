package creepereater.l4jaddons.client.features.sharedkeyboard;

public final class KeyboardSlot<T> {
   public final double x;
   public final double y;
   public final double width;
   public final double height;
   public final T kind;
   public final int row;
   public final int col;

   public KeyboardSlot(double x, double y, double width, double height, T kind, int row, int col) {
      this.x = x;
      this.y = y;
      this.width = width;
      this.height = height;
      this.kind = kind;
      this.row = row;
      this.col = col;
   }
}
