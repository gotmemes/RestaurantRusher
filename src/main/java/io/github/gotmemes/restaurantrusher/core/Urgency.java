package io.github.gotmemes.restaurantrusher.core;

/**
 * Green / yellow / red: how urgent a customer is. {@link #cardRgb} is the order card's own fill
 * colour, used to recognise the card; what the mod draws comes from {@link UrgencyColours} (the
 * colour pickers, defaulting to these).
 *
 * <p>The card turns yellow at about 50 % of its time left and red at about 15 %; the mood icon
 * changes (happy → neutral → angry) 0–1 s before the card does. The 30 s "take the order" countdown
 * uses the same fractions: yellow from 15 s, red from 4.5 s.
 */
public enum Urgency {
  GREEN(0x5AC846),
  YELLOW(0xF0C828),
  RED(0xE63C28);

  private static final double YELLOW_FRACTION = 0.50;
  private static final double RED_FRACTION = 0.15;

  /** The card's fill colour at this urgency (RGB, verified unchanged after the December update). */
  public final int cardRgb;

  Urgency(int cardRgb) {
    this.cardRgb = cardRgb;
  }

  /** The urgency whose card colour this is, or {@code null} for any other colour. */
  public static Urgency fromCardColour(int rgb) {
    for (Urgency u : values()) {
      if (u.cardRgb == rgb) {
        return u;
      }
    }
    return null;
  }

  /** From the mood icon, or {@code null} if {@code kind} is not a mood. */
  public static Urgency fromMood(IndicatorKind kind) {
    if (kind == null) {
      return null;
    }
    return switch (kind) {
      case MOOD_HAPPY -> GREEN;
      case MOOD_NEUTRAL -> YELLOW;
      case MOOD_ANGRY -> RED;
      default -> null;
    };
  }

  /** From the fraction of time left, 0..1. */
  public static Urgency fromFraction(double fraction) {
    if (fraction <= RED_FRACTION) {
      return RED;
    }
    return fraction <= YELLOW_FRACTION ? YELLOW : GREEN;
  }

  /** For the countdown to take an order ({@link CustomerTracker#TAKE_LIMIT_SECONDS}). */
  public static Urgency forTakeCountdown(double secondsLeft) {
    return fromFraction(secondsLeft / CustomerTracker.TAKE_LIMIT_SECONDS);
  }
}
