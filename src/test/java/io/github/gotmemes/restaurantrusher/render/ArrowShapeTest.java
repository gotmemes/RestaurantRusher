package io.github.gotmemes.restaurantrusher.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ArrowShapeTest {

  @Test
  void tipPointsAlongTheAngle() {
    float[] down = ArrowShape.dart(100, 50, (float) (Math.PI / 2), 16, 0);
    assertEquals(100, down[0], 1e-4, "tip x");
    assertEquals(57, down[1], 1e-4, "tip 7 px below the centre");
  }

  @Test
  void grownDartEnclosesTheArrowByAboutAPixel() {
    float[] base = ArrowShape.dart(0, 0, 0, 16, 0);
    float[] grown = ArrowShape.dart(0, 0, 0, 16, 1);
    assertTrue(area(grown) > area(base) + 1, "bigger: " + area(base) + " -> " + area(grown));
    assertTrue(
        grown[0] > base[0] + 1 && grown[0] < base[0] + 3,
        "tip pushed out within the miter limit: " + grown[0]);
    assertTrue(grown[4] < base[4], "notch pushed backwards (outwards)");
  }

  private static float area(float[] xy) {
    float a = 0;
    int n = xy.length / 2;
    for (int i = 0; i < n; i++) {
      int j = (i + 1) % n;
      a += xy[2 * i] * xy[2 * j + 1] - xy[2 * j] * xy[2 * i + 1];
    }
    return Math.abs(a) / 2;
  }
}
