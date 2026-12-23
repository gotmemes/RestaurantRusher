package io.github.gotmemes.restaurantrusher.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.gotmemes.restaurantrusher.core.CustomerTracker;
import io.github.gotmemes.restaurantrusher.core.CustomerView;
import io.github.gotmemes.restaurantrusher.core.Labels;
import io.github.gotmemes.restaurantrusher.core.OrderCard;
import io.github.gotmemes.restaurantrusher.core.Phase;
import io.github.gotmemes.restaurantrusher.core.UrgencyColours;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Replays recorded rounds and checks every order's countdown against when its card really ran out:
 * how soon it shows, how right its first number is, and that it never jumps after that. Also that
 * every card's dishes are read (Boardwalk Pizza included) and listed.
 */
class OrderTimingReplayTest {

  /**
   * Longest a countdown may stay hidden after its card shows. It waits a number of px, so the
   * slowest cards wait longest: 3-dish Pizza up to 13.1 s of its ~300, 3-cake Bakery (354–360 s) up
   * to 14.8 s. Was 12 until the anchor jitter was raised to a client tick (0.05 s) for live play,
   * which waits about one more drop on the biggest cards so the first number is right there too.
   */
  private static final double MAX_SETTLE_SECONDS = 15;

  /** Most the first number shown may be off (s). */
  private static final double MAX_FIRST_ERROR = 1.0;

  /** Most the deadline may move in one step once shown (s). */
  private static final double MAX_STEP = 1.3;

  private static final class Card {
    OrderCard first;
    double firstSeen = Double.NaN;
    double lastSeen;
    int fill = -1;
    final List<double[]> drops = new ArrayList<>(); // {t, newFill, px}
    final List<double[]> shown = new ArrayList<>(); // {t, predicted end}, once settled
    double settledAt = Double.NaN;
  }

  private static final class Result {
    final Map<Integer, Card> cards = new TreeMap<>();
    final List<String> problems = new ArrayList<>();
    double startedAt = Double.NaN;

    void problem(String p) {
      if (problems.size() < 20) {
        problems.add(p);
      }
    }
  }

  private static Path recording(String name) {
    String dir = System.getProperty("rr.data");
    Path file = dir == null ? null : Path.of(dir, "recordings", name);
    assumeTrue(file != null && Files.isRegularFile(file), "no " + file);
    return file;
  }

  private static Result replay(String name) throws Exception {
    CustomerTracker tracker = new CustomerTracker();
    Result res = new Result();
    LogReplay[] r = {null};
    r[0] =
        new LogReplay(tracker)
            .afterTick(t -> {
              if (Double.isNaN(res.startedAt)) {
                res.startedAt = t;
              }
              List<OrderCard> bar = r[0].lastCards();
              for (OrderCard c : bar) {
                if (c.number() < 0) {
                  continue;
                }
                Card k = res.cards.computeIfAbsent(c.number(), n -> new Card());
                if (k.first == null) {
                  k.first = c;
                  k.firstSeen = t;
                } else if (c.fillPx() < k.fill) {
                  k.drops.add(new double[] {t, c.fillPx(), k.fill - c.fillPx()});
                }
                k.fill = c.fillPx();
                k.lastSeen = t;
              }
              for (CustomerView v : tracker.snapshot().customers()) {
                if (v.phase() != Phase.ORDERED) {
                  continue;
                }
                if (v.dishes().isEmpty() && bar.stream().anyMatch(c -> c.number() == v.number())) {
                  res.problem(String.format("%.2f: #%d is listed without dishes", t, v.number()));
                }
                Card k = res.cards.get(v.number());
                if (k == null || !v.orderSettled() || Double.isNaN(v.secondsLeft(t))) {
                  continue;
                }
                if (Double.isNaN(k.settledAt)) {
                  k.settledAt = t;
                }
                k.shown.add(new double[] {t, t + v.secondsLeft(t)});
              }
              for (Labels.Row row :
                  Labels.rows(
                      tracker.snapshot(), t, true, UrgencyColours.DEFAULT, Labels.Highlight.NONE)) {
                if (row.what().equals("order")) {
                  res.problem(String.format("%.2f: %s is listed as \"order\"", t, row.who()));
                }
              }
            });
    r[0].run(recording(name), Double.MAX_VALUE);
    return res;
  }

  /** When the card really runs out: half a px after the drop to its last fill, at its true rate. */
  private static double trueEnd(Card k) {
    double[] a = null;
    double[] b = null;
    for (double[] d : k.drops) {
      if (d[2] == 1) {
        a = a == null ? d : a;
        b = d;
      }
    }
    double rate = (b[0] - a[0]) / (a[1] - b[1]);
    return b[0] + (b[1] + 0.5) * rate;
  }

  private static double quantile(List<Double> xs, double q) {
    List<Double> s = new ArrayList<>(xs);
    s.sort(null);
    return s.get((int) Math.min(s.size() - 1, Math.floor(q * s.size())));
  }

  private static String summary(List<Double> xs) {
    return String.format(
        "median %+.2f, 5%% %+.2f, 95%% %+.2f, range %+.2f..%+.2f (n=%d)",
        quantile(xs, 0.5),
        quantile(xs, 0.05),
        quantile(xs, 0.95),
        quantile(xs, 0),
        quantile(xs, 1),
        xs.size());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "rec-20261119-215709.log",
        "rec-20261119-221005.log",
        "rec-20261130-154431.log",
        "rec-20261130-172531.log",
        "rec-20261212-153635.log",
        "rec-20261212-163024.log",
        // Live Bakery. 171049's #12 chocolate cake (a drop two client ticks late) was +1.53 s and
        // 201925's #47 and #99 (lag) +1.37 s and a −2.04 s step, until the anchored rate took the
        // smaller of the last two drops' rates.
        "rec-20261130-211021.log", // all expiries; #5 and #7 were +1.2 s
        "rec-20261130-231032.log", // through Rush Hour
        "rec-20261212-171049.log",
        "rec-20261214-194306.log", // Rush Hour into Food Fight, cashed out 5 s later
        "rec-20261214-201925.log" // Full House, Rush Hour, Food Fight
      })
  void countdownIsRightWhenItShowsAndDoesNotJump(String name) throws Exception {
    Result res = replay(name);
    List<String> problems = new ArrayList<>(res.problems);
    List<Double> settleAfter = new ArrayList<>();
    List<Double> firstErr = new ArrayList<>();
    List<Double> err = new ArrayList<>();
    List<Double> steps = new ArrayList<>();
    for (Map.Entry<Integer, Card> e : res.cards.entrySet()) {
      int n = e.getKey();
      Card k = e.getValue();
      int track = k.first.trackPx();
      if (k.first.dishes().size() != (track + 1) / 35) { // 36, 71, 106 px: 1, 2, 3 dishes
        problems.add("#" + n + ": dishes " + k.first.dishes() + " on a " + track + " px card");
      }
      long timed = k.drops.stream().filter(d -> d[2] == 1).count();
      if (timed < 6 || k.lastSeen - k.firstSeen > 400 || k.firstSeen < res.startedAt + 1) {
        // too short to know the truth, two rounds' cards under one number, or already on the bar
        // when the recording started (its bubble was never seen)
        continue;
      }
      if (k.shown.isEmpty()) {
        problems.add("#" + n + " never showed its seconds");
        continue;
      }
      double end = trueEnd(k);
      double after = k.settledAt - k.firstSeen;
      double first = k.shown.get(0)[1] - end;
      double step = 0;
      for (int i = 0; i < k.shown.size(); i++) {
        err.add(k.shown.get(i)[1] - end);
        if (i > 0) {
          double s = k.shown.get(i)[1] - k.shown.get(i - 1)[1];
          step = Math.abs(s) > Math.abs(step) ? s : step;
        }
      }
      settleAfter.add(after);
      firstErr.add(first);
      steps.add(step);
      if (after > MAX_SETTLE_SECONDS
          || Math.abs(first) > MAX_FIRST_ERROR
          || Math.abs(step) > MAX_STEP) {
        problems.add(
            String.format(
                "#%d %s: shown %.2f s after the card, first number %+.2f s off, biggest step %+.2f",
                n, k.first.dishes(), after, first, step));
      }
    }
    System.out.println("=== " + name);
    System.out.println("  seconds shown after the card shows (s): " + summary(settleAfter));
    System.out.println("  first number shown, error (s):          " + summary(firstErr));
    System.out.println("  every number shown, error (s):          " + summary(err));
    System.out.println("  biggest step after it shows (s):        " + summary(steps));
    assertTrue(firstErr.size() >= 9, "too few cards checked: " + firstErr.size());
    assertTrue(problems.isEmpty(), String.join("\n", problems));
    assertEquals(0, quantile(err, 0.5), 0.1, "median error");
    assertTrue(quantile(err, 0.95) - quantile(err, 0.05) < 1.0, "spread: " + summary(err));
  }
}
