package io.github.gotmemes.restaurantrusher.core;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The round's stage, announced by a {@code Game>} chat line. Each stage starts with its line and
 * lasts until the next one or the round's end.
 *
 * <p>{@link #patience} is the card timer as a share of the normal stage's. It is only the starting
 * guess for a new card: {@link DrainEstimator} measures the real rate. Heating Up, Full House and
 * Rush Hour are 1.0, although their lines say patience drops: in the recordings (Diner 19 Nov,
 * Pizza 30 Nov, Bakery 30 Nov and 14 Dec 2026) neither new nor open cards changed speed in those
 * stages. Food Fight is 0.4, read from its line ("Customers are at 40% patience"; recorded 14 Dec
 * on Bakery): orders whose speech bubble came after the line got a 48 s chocolate cake (normally
 * ~119 s), while cards already open, and one ordered just before the line whose card showed after
 * it, kept their speed. The 30 s to take an order is the same in every stage.
 */
public enum Stage {
  NORMAL(null, 1.0),
  /** {@code Game> ★ Heating Up! Customers are losing patience faster. …} */
  HEATING_UP("heating up!", 1.0),
  /** {@code Game> ★★ Full House! The restaurant is packed! Customer patience is decreasing, …} */
  FULL_HOUSE("full house!", 1.0),
  /**
   * {@code Game> ★★★ Rush Hour has begun! Peak chaos has begun. …}, formerly {@code Game> Rush Hour
   * has begun! Serves now give 70% time, …}
   */
  RUSH_HOUR("rush hour has begun", 1.0),
  /** {@code Game> ★★★★ FOOD FIGHT! Customers are at 40% patience, …} */
  FOOD_FIGHT("food fight!", 0.4);

  private static final String GAME_PREFIX = "Game>";
  private static final Pattern PATIENCE = Pattern.compile("at (\\d{1,3})% patience");

  /** Lower-case text that names the stage in its chat line; null for {@link #NORMAL}. */
  private final String marker;

  public final double patience;

  Stage(String marker, double patience) {
    this.marker = marker;
    this.patience = patience;
  }

  /**
   * The stage a chat line announces, or {@code null} if it announces none. Only {@code Game>} lines
   * count, so player chat can't change the stage. The old lines ({@code Game> Heating Up! Serves
   * now give 90% time, …}) match too.
   */
  public static Stage fromChat(String plain) {
    if (plain == null) {
      return null;
    }
    String line = plain.strip();
    if (!line.startsWith(GAME_PREFIX)) {
      return null;
    }
    String lower = line.toLowerCase(Locale.ROOT);
    for (Stage s : values()) {
      if (s.marker != null && lower.contains(s.marker)) {
        return s;
      }
    }
    return null;
  }

  /**
   * The patience a stage line states ({@code at 40% patience}), else this stage's {@link
   * #patience}.
   */
  public double patienceFrom(String plain) {
    Matcher m = PATIENCE.matcher(plain.toLowerCase(Locale.ROOT));
    if (m.find()) {
      int pct = Integer.parseInt(m.group(1));
      if (pct > 0 && pct <= 100) {
        return pct / 100.0;
      }
    }
    return patience;
  }
}
