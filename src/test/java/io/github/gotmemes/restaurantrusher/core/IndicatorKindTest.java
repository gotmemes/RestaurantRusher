package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gotmemes.restaurantrusher.CodePoints;
import org.junit.jupiter.api.Test;

class IndicatorKindTest {

  private static final int HASH = 0xE02C;

  /** Digit glyph for {@code d}: {@code U+E02D} is 0. */
  private static int digit(int d) {
    return 0xE02D + d;
  }

  @Test
  void orderTagsDecodeToTheirNumber() {
    assertEquals(14, IndicatorKind.orderTagNumber(CodePoints.of(HASH, digit(1), digit(4))));
    assertEquals(0, IndicatorKind.orderTagNumber(CodePoints.of(HASH, digit(0))));
    assertEquals(9, IndicatorKind.orderTagNumber(CodePoints.of(HASH, digit(9))));
    assertEquals(23, IndicatorKind.orderTagNumber(CodePoints.of(HASH, digit(2), digit(3))));
    assertEquals(IndicatorKind.ORDER_TAG, IndicatorKind.fromText(CodePoints.of(HASH, digit(7))));
  }

  @Test
  void otherTextIsNotATag() {
    String[] others = {
      null,
      "",
      "+17s",
      CodePoints.of(0x26A0), // the burn warning over fryers and stoves
      "#14",
      CodePoints.of(HASH),
      CodePoints.of(0xE049), // onion rings, as in a speech bubble
      CodePoints.of(HASH, 0xE037),
      CodePoints.of(HASH) + CodePoints.of(digit(1)).repeat(10) // too long for an int
    };
    for (String s : others) {
      assertEquals(-1, IndicatorKind.orderTagNumber(s), String.valueOf(s));
    }
    assertEquals(IndicatorKind.SERVED_TEXT, IndicatorKind.fromText("+17s"));
    assertNull(IndicatorKind.fromText(CodePoints.of(0xE049)));
  }

  /** Mineplex's December 2026 update: the alert, bubble and mood are single glyphs. */
  @Test
  void decemberGlyphs() {
    assertEquals(IndicatorKind.ALERT, IndicatorKind.fromText(CodePoints.of(0xE000)));
    assertEquals(IndicatorKind.SPEECH, IndicatorKind.fromText(CodePoints.of(0xE001)));
    assertEquals(IndicatorKind.MOOD_HAPPY, IndicatorKind.fromText(CodePoints.of(0xE003)));
    assertEquals(IndicatorKind.MOOD_NEUTRAL, IndicatorKind.fromText(CodePoints.of(0xE004)));
    assertEquals(IndicatorKind.MOOD_ANGRY, IndicatorKind.fromText(CodePoints.of(0xE005)));
    assertTrue(IndicatorKind.ALERT.definesSeat());
    assertTrue(IndicatorKind.MOOD_ANGRY.definesSeat());
    assertFalse(IndicatorKind.ORDER_TAG.definesSeat());
    assertEquals(0.55, IndicatorKind.ALERT.glyphScale());
    assertEquals(0.26, IndicatorKind.MOOD_NEUTRAL.glyphScale());
  }

  @Test
  void otherDecemberGlyphsAreNotIndicators() {
    int[] others = {
      0xE002, // the cooking guide's pointer over stations
      0xE006,
      0xE10F, // gingerbread man in a speech bubble (and a progress-bar frame in another font)
      0xE110, 0xE100, // a station's progress bar
      0xE126
    };
    for (int cp : others) {
      assertNull(IndicatorKind.fromText(CodePoints.of(cp)), Integer.toHexString(cp));
    }
    assertNull(IndicatorKind.fromText(CodePoints.of(0xE000, 0xE000)));
    assertNull(IndicatorKind.fromText(CodePoints.of(0xE0E2) + " Wheat"));
  }
}
