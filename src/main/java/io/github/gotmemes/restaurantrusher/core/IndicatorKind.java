package io.github.gotmemes.restaurantrusher.core;

import java.util.regex.Pattern;

/**
 * The displays over a seat that carry a customer's state. Each spawns as its stage begins, is shown
 * and hidden by scale (0 = hidden), is never respawned, and is removed shortly after it last hides.
 */
public enum IndicatorKind {
  /** {@code rr:alert} (scale 0.55): seated, waiting for a chef to take the order. */
  ALERT,
  /** {@code rr:speech} (scale 0.75): the order is being taken (2.6 s for 1 dish, 3.2 s for 2). */
  SPEECH,
  /** {@code rr:happy}: order placed, waiting for food. One entity whose model is swapped. */
  MOOD_HAPPY,
  /** {@code rr:neutral}: about half the order's time left. */
  MOOD_NEUTRAL,
  /** {@code rr:angry}: about 15 % left. */
  MOOD_ANGRY,
  /** A {@code text_display} reading {@code +17s}: served, the time added to the clock. */
  SERVED_TEXT,
  /**
   * The {@code text_display} under the mood icon that shows the order number ({@code #14}). It
   * spawns with the mood, shows in the same tick, and keeps its text while hidden until it is
   * removed. See {@link #orderTagNumber}.
   */
  ORDER_TAG;

  private static final Pattern SERVED = Pattern.compile("\\+\\d+s");

  /** {@code rr:hud/tag/hash.png} in the pack's fonts. */
  private static final int TAG_HASH = 0xE02C;

  /** {@code rr:hud/tag/0.png}; {@code 1}–{@code 9} follow in order up to {@code U+E036}. */
  private static final int TAG_ZERO = 0xE02D;

  /** Longest tag number read, so that it fits in an {@code int}. */
  private static final int TAG_MAX_DIGITS = 9;

  /** True for the item-display kinds, which define a seat; text displays only attach to one. */
  public boolean isItem() {
    return this != SERVED_TEXT && this != ORDER_TAG;
  }

  /**
   * From an {@code item_display}'s {@code item_model}, or {@code null} if it isn't an indicator.
   */
  public static IndicatorKind fromModel(String namespace, String path) {
    if (!"rr".equals(namespace)) {
      return null;
    }
    return switch (path) {
      case "alert" -> ALERT;
      case "speech" -> SPEECH;
      case "happy" -> MOOD_HAPPY;
      case "neutral" -> MOOD_NEUTRAL;
      case "angry" -> MOOD_ANGRY;
      default -> null;
    };
  }

  /**
   * From a {@code text_display}'s plain text, or {@code null} if it is neither a served marker nor
   * an order tag.
   */
  public static IndicatorKind fromText(String plain) {
    if (orderTagNumber(plain) >= 0) {
      return ORDER_TAG;
    }
    return plain != null && SERVED.matcher(plain.trim()).matches() ? SERVED_TEXT : null;
  }

  /**
   * The number on an order tag: the hash glyph {@code U+E02C}, then one digit glyph per digit
   * ({@code U+E02D}–{@code U+E036} = 0–9). -1 for any other text.
   */
  public static int orderTagNumber(String plain) {
    if (plain == null) {
      return -1;
    }
    String s = plain.trim();
    if (s.length() < 2 || s.length() > 1 + TAG_MAX_DIGITS || s.charAt(0) != TAG_HASH) {
      return -1;
    }
    int n = 0;
    for (int i = 1; i < s.length(); i++) {
      int d = s.charAt(i) - TAG_ZERO;
      if (d < 0 || d > 9) {
        return -1;
      }
      n = n * 10 + d;
    }
    return n;
  }
}
