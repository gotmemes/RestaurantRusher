package io.github.gotmemes.restaurantrusher.core;

import java.util.regex.Pattern;

/**
 * The displays over a seat that carry a customer's state. Each spawns as its stage begins, is shown
 * and hidden by scale (0 = hidden), is never respawned, and is removed shortly after it last hides.
 *
 * <p>Until Mineplex's December 2026 update the alert, bubble and mood were {@code item_display}s
 * with {@code rr:} item models. Since then they are {@code text_display}s holding one glyph each
 * ({@link #fromText}): {@code U+E000} alert, {@code U+E001} bubble, {@code U+E003}–{@code E005}
 * mood. Both forms are read.
 */
public enum IndicatorKind {
  /**
   * {@code rr:alert} or glyph {@code U+E000} (scale 0.55): seated, waiting for a chef to take the
   * order.
   */
  ALERT,
  /**
   * {@code rr:speech} or glyph {@code U+E001} (scale 0.75): the order is being taken (2.6 s for 1
   * dish, 3.2 s for 2).
   */
  SPEECH,
  /**
   * {@code rr:happy} or glyph {@code U+E003} (scale 0.26): order placed, waiting for food. One
   * entity whose model (or text) is swapped.
   */
  MOOD_HAPPY,
  /** {@code rr:neutral} or glyph {@code U+E004}: about half the order's time left. */
  MOOD_NEUTRAL,
  /** {@code rr:angry} or glyph {@code U+E005}: about 15 % left. */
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

  /** The alert glyph; the bubble is the next code point. */
  private static final int GLYPH_ALERT = 0xE000;

  private static final int GLYPH_SPEECH = 0xE001;

  /** Happy; neutral and angry follow. */
  private static final int GLYPH_HAPPY = 0xE003;

  /**
   * True for the alert, bubble and mood, which define a seat; the tag and the served text only
   * attach to one.
   */
  public boolean definesSeat() {
    return this != SERVED_TEXT && this != ORDER_TAG;
  }

  /** The scale the game shows this kind's glyph at, or NaN if it has no fixed one. */
  public double glyphScale() {
    return switch (this) {
      case ALERT -> 0.55;
      case SPEECH -> 0.75;
      case MOOD_HAPPY, MOOD_NEUTRAL, MOOD_ANGRY -> 0.26;
      default -> Double.NaN;
    };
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
   * From a {@code text_display}'s plain text, or {@code null} if it is not an indicator: an order
   * tag, a served marker, or exactly one alert, bubble or mood glyph. The bubble's dish glyph, the
   * stations' progress bars and the cooking guide's pointer ({@code U+E002}) are not indicators.
   */
  public static IndicatorKind fromText(String plain) {
    if (plain == null) {
      return null;
    }
    if (orderTagNumber(plain) >= 0) {
      return ORDER_TAG;
    }
    String s = plain.trim();
    if (s.length() == 1) {
      int cp = s.charAt(0);
      if (cp == GLYPH_ALERT) {
        return ALERT;
      }
      if (cp == GLYPH_SPEECH) {
        return SPEECH;
      }
      if (cp >= GLYPH_HAPPY && cp <= GLYPH_HAPPY + 2) {
        return values()[MOOD_HAPPY.ordinal() + cp - GLYPH_HAPPY];
      }
      return null;
    }
    return SERVED.matcher(s).matches() ? SERVED_TEXT : null;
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
