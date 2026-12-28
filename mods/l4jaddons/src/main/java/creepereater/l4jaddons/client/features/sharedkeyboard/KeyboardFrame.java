package creepereater.l4jaddons.client.features.sharedkeyboard;

public final class KeyboardFrame {
   public final int left;
   public final int top;
   public final int width;
   public final int height;
   public final double scale;

   public KeyboardFrame(int left, int top, int width, int height, double scale) {
      this.left = left;
      this.top = top;
      this.width = width;
      this.height = height;
      this.scale = scale;
   }
}
