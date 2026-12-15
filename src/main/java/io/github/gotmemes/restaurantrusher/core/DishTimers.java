package io.github.gotmemes.restaurantrusher.core;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Each dish's full card timer at normal patience, learned from the cards seen in play.
 *
 * <p>A dish starts at its {@link Dish#defaultSeconds}. A dish fitted from the recordings ({@link
 * Dish#timed}) counts that as {@link #PRIOR_WEIGHT} cards. Cards of one dish vary by about ±4%
 * (77–83 s for gelato), so one card should not overrule the table. An untimed dish (Bakery) takes
 * its first measured card as is. Each estimate is a running mean that stops growing its weight at
 * {@link #MAX_WEIGHT} cards, so it keeps following the game if a timer is rebalanced.
 *
 * <p>A 1-dish card teaches its dish. A card with several dishes teaches only when exactly one of
 * them has never been measured: it gets what is left of the card's timer after the others. Cards of
 * the same dishes add up (all 64 Pizza cards were within 3.7 s of the sum).
 */
public final class DishTimers {

  /** How many cards a recorded table value counts as. */
  static final int PRIOR_WEIGHT = 3;

  /** The most cards an estimate's weight grows to. */
  static final int MAX_WEIGHT = 20;

  // Sanity bounds on one dish's learned timer, in seconds.
  static final double MIN_SECONDS = 10;
  static final double MAX_SECONDS = 600;

  private final Map<Dish, double[]> estimates = new EnumMap<>(Dish.class); // {seconds, weight}

  public DishTimers() {
    for (Dish d : Dish.values()) {
      estimates.put(d, new double[] {d.defaultSeconds, d.timed ? PRIOR_WEIGHT : 0});
    }
  }

  /** The dish's full timer at normal patience: learned, else the table's. */
  public double seconds(Dish dish) {
    return estimates.get(dish)[0];
  }

  /** Whether a card has taught this dish, or the table holds a recorded value for it. */
  public boolean known(Dish dish) {
    return estimates.get(dish)[1] > 0;
  }

  /** A card's full timer at normal patience: the sum over its dishes. */
  public double fullSeconds(List<Dish> dishes) {
    if (dishes.isEmpty()) {
      return Dish.UNKNOWN_SECONDS;
    }
    double sum = 0;
    for (Dish d : dishes) {
      sum += seconds(d);
    }
    return sum;
  }

  /**
   * Learns from a card that drained at normal patience for {@code fullSeconds} (its measured rate
   * times its track).
   *
   * @return whether an estimate changed
   */
  public boolean learn(List<Dish> dishes, double fullSeconds) {
    if (dishes.isEmpty() || !(fullSeconds > 0)) {
      return false;
    }
    if (dishes.size() == 1) {
      return add(dishes.get(0), fullSeconds);
    }
    Dish unknown = null;
    double others = 0;
    for (Dish d : dishes) {
      if (known(d)) {
        others += seconds(d);
      } else if (unknown == null || unknown == d) {
        unknown = d;
      } else {
        return false; // two different unmeasured dishes: can't split the card
      }
    }
    if (unknown == null) {
      return false;
    }
    int copies = 0;
    for (Dish d : dishes) {
      if (d == unknown) {
        copies++;
      }
    }
    return add(unknown, (fullSeconds - others) / copies);
  }

  private boolean add(Dish dish, double seconds) {
    if (seconds < MIN_SECONDS || seconds > MAX_SECONDS) {
      return false;
    }
    double[] e = estimates.get(dish);
    e[1] = Math.min(e[1] + 1, MAX_WEIGHT);
    e[0] += (seconds - e[0]) / e[1];
    return true;
  }

  /** Reads estimates saved by {@link #save}; a missing file leaves the defaults. */
  public void load(Path file) throws IOException {
    if (!Files.isRegularFile(file)) {
      return;
    }
    Properties p = new Properties();
    try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      p.load(r);
    }
    for (Dish d : Dish.values()) {
      String v = p.getProperty(d.name());
      if (v == null) {
        continue;
      }
      String[] parts = v.split(",");
      try {
        double seconds = Double.parseDouble(parts[0].trim());
        double weight = parts.length > 1 ? Double.parseDouble(parts[1].trim()) : 1;
        if (seconds >= MIN_SECONDS && seconds <= MAX_SECONDS && weight > 0) {
          estimates.put(d, new double[] {seconds, Math.min(weight, MAX_WEIGHT)});
        }
      } catch (NumberFormatException e) {
        // a hand-edited line: keep the default
      }
    }
  }

  /**
   * Writes the estimates that cards have taught as {@code DISH=seconds,weight}. Untaught dishes are
   * left out, so a newer table in the mod still applies to them.
   */
  public void save(Path file) throws IOException {
    Properties p = new Properties();
    for (Map.Entry<Dish, double[]> e : estimates.entrySet()) {
      if (e.getValue()[1] <= (e.getKey().timed ? PRIOR_WEIGHT : 0)) {
        continue;
      }
      p.setProperty(
          e.getKey().name(),
          String.format(java.util.Locale.ROOT, "%.2f,%.0f", e.getValue()[0], e.getValue()[1]));
    }
    Files.createDirectories(file.toAbsolutePath().getParent());
    try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
      p.store(w, "Restaurant Rusher: learned full card timers (seconds at normal patience, cards)");
    }
  }
}
