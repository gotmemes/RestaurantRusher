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
 * <p>A dish starts at its {@link Dish#defaultSeconds}, fitted from the recordings, which counts as
 * {@link #PRIOR_WEIGHT} cards. Cards of one dish vary by about ±4% (77–83 s for gelato), so one
 * card should not overrule the table. Each estimate is a running mean that stops growing its weight
 * at {@link #MAX_WEIGHT} cards, so it keeps following the game if a timer is rebalanced.
 *
 * <p>Only 1-dish cards teach. A card with several dishes gets about their sum (all 64 Pizza cards
 * within 3.7 s, all 184 Bakery cards within 3 s), and what is left over can't be split between
 * them.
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
      estimates.put(d, new double[] {d.defaultSeconds, PRIOR_WEIGHT});
    }
  }

  /** The dish's full timer at normal patience: learned, else the table's. */
  public double seconds(Dish dish) {
    return estimates.get(dish)[0];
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
   * Learns from a 1-dish card that drained at normal patience for {@code fullSeconds} (its measured
   * rate times its track).
   *
   * @return whether an estimate changed
   */
  public boolean learn(List<Dish> dishes, double fullSeconds) {
    if (dishes.size() != 1 || !(fullSeconds > 0)) {
      return false;
    }
    return add(dishes.get(0), fullSeconds);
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
      if (e.getValue()[1] <= PRIOR_WEIGHT) {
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
