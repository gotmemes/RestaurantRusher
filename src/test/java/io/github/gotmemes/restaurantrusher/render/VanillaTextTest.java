package io.github.gotmemes.restaurantrusher.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.polyfrost.compose.mc.McGlyph;
import org.polyfrost.compose.render.PolyBitmap;

class VanillaTextTest {

  private static final int PIXELS = 3;
  private static final List<VanillaText.Offset> ONE = List.of(new VanillaText.Offset(0, 0));

  /** A one-pixel glyph in the right half of a 2x1 sheet. */
  private static McGlyph dot() {
    byte[] sheet = {0, 0, 0, 0, -1, -1, -1, -1};
    return new McGlyph(new PolyBitmap(2, 1, sheet), 0.5f, 0, 1, 1, 0, 1, 1, 2, 1);
  }

  /** Checks that exactly the font pixels in [x0, x1) x [y0, y1) are filled. */
  private static void assertFilled(PolyBitmap b, int x0, int y0, int x1, int y1) {
    for (int y = 0; y < b.getHeight(); y++) {
      for (int x = 0; x < b.getWidth(); x++) {
        int fx = x / PIXELS - VanillaText.PAD;
        int fy = y / PIXELS - VanillaText.PAD;
        boolean filled = fx >= x0 && fx < x1 && fy >= y0 && fy < y1;
        assertEquals(
            filled ? 0xFF : 0, b.getPixels()[(y * b.getWidth() + x) * 4 + 3] & 0xFF, x + "," + y);
      }
    }
  }

  @Test
  void enlargesEachFontPixelToAWholeBlock() {
    assertFilled(VanillaText.rasterise(dot(), ONE, false, PIXELS), 0, 0, 1, 1);
  }

  @Test
  void copiesShareOneImageWithoutAGap() {
    List<VanillaText.Offset> bold =
        List.of(new VanillaText.Offset(0, 0), new VanillaText.Offset(1, 0));
    assertFilled(VanillaText.rasterise(dot(), bold, false, PIXELS), 0, 0, 2, 1);
  }

  @Test
  void outlineGrowsByOneFontPixel() {
    assertFilled(VanillaText.rasterise(dot(), ONE, true, PIXELS), -1, -1, 2, 2);
  }
}
