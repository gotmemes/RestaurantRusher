package io.github.gotmemes.restaurantrusher.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.gotmemes.restaurantrusher.config.TextEffect;
import org.junit.jupiter.api.Test;

class LabelStyleTest {

  private static LabelStyle style(String face, float scale) {
    return new LabelStyle(
        face,
        TextEffect.SHADOW,
        null,
        false,
        scale,
        true,
        0,
        2,
        new LabelStyle.Padding(2, 2, 2, 1));
  }

  @Test
  void minecraftFontSnapsToWholePixels() {
    assertEquals(1f, style(null, 1.1f).crisp(2).scale());
    assertEquals(1.5f, style(null, 1.45f).crisp(2).scale());
    assertEquals(4 / 3f, style(null, 1.2f).crisp(3).scale());
    assertEquals(1f, style(null, 0.3f).crisp(1).scale(), "never below one pixel");
  }

  @Test
  void otherFontsKeepTheirScale() {
    assertEquals(1.45f, style("poppins", 1.45f).crisp(2).scale());
  }
}
