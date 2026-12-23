package io.github.gotmemes.restaurantrusher.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.gotmemes.restaurantrusher.config.LabelFont;
import io.github.gotmemes.restaurantrusher.config.TextEffect;
import org.junit.jupiter.api.Test;

class LabelStyleTest {

  private static LabelStyle style(LabelFont font, float scale) {
    return new LabelStyle(font, TextEffect.SHADOW, 0, 1, 1, false, false, scale, true, 0, 2);
  }

  @Test
  void minecraftFontSnapsToWholePixels() {
    assertEquals(1f, style(LabelFont.MINECRAFT, 1.1f).crisp(2).scale());
    assertEquals(1.5f, style(LabelFont.MINECRAFT, 1.45f).crisp(2).scale());
    assertEquals(4 / 3f, style(LabelFont.MINECRAFT, 1.2f).crisp(3).scale());
    assertEquals(1f, style(LabelFont.MINECRAFT, 0.3f).crisp(1).scale(), "never below one pixel");
  }

  @Test
  void poppinsKeepsItsScale() {
    assertEquals(1.45f, style(LabelFont.POPPINS, 1.45f).crisp(2).scale());
  }
}
