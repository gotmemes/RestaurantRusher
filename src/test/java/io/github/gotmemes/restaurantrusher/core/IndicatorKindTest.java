package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
}
