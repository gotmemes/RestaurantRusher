package io.github.gotmemes.restaurantrusher.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.gotmemes.restaurantrusher.core.CustomerTracker;
import io.github.gotmemes.restaurantrusher.core.CustomerView;
import io.github.gotmemes.restaurantrusher.core.Phase;
import io.github.gotmemes.restaurantrusher.core.TrackerEvent;
import io.github.gotmemes.restaurantrusher.core.TrackerSnapshot;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Replays real rounds from {@code rr-data/recordings} and checks the tracker against what happened.
 * The folder comes from the {@code rr.data} system property, which the Gradle build sets (see
 * {@code rr_data_dir} in build.gradle.kts). Skipped when the property is unset or the folder is
 * missing.
 *
 * <p>The expected values for round 1 of {@code rec-20261119-215709} come from that recording's
 * truth table ({@code orders-20261119-215709.csv}), in which each serve was checked by hand.
 */
class ReplayTest {

  // Times are recording seconds at 0.01 s; a client tick can land one or two steps later.
  private static final double TIME_TOLERANCE = 0.06;
  private static final double SEAT_TOLERANCE = 0.06;

  private record Expected(int number, double x, double z, double moodAt, double servedAt) {}

  private static final double OPEN = Double.NaN;

  /** "Service is over!" */
  private static final double ROUND1_OVER = 320.63;

  /** "The chefs cashed out early!": the first end-of-round message. */
  private static final double ROUND1_CASHED_OUT = 320.55;

  private static final List<Expected> ROUND1 =
      List.of(
          new Expected(1, -19.5, -15.66, 28.24, 63.56),
          new Expected(2, -20.5, -18.34, 42.49, 70.36),
          new Expected(3, -26.34, -21.66, 50.09, 62.41),
          new Expected(4, -26.34, -15.5, 75.59, 87.40),
          new Expected(5, -13.5, -21.38, 79.99, 114.29),
          new Expected(6, -20.5, -24.34, 83.24, 105.55),
          new Expected(7, -26.34, -27.5, 100.24, 126.05),
          new Expected(8, -7.5, -21.38, 118.75, 135.05),
          new Expected(9, -15.5, -30.34, 123.84, 163.15),
          new Expected(10, -12.5, -30.38, 141.50, 164.80),
          new Expected(11, -26.34, -15.5, 150.99, 172.29),
          new Expected(12, -26.34, -31.5, 175.74, 215.96),
          new Expected(13, -15.5, -27.66, 178.34, 230.56),
          new Expected(14, -13.63, -24.5, 182.39, 247.69),
          new Expected(15, -26.34, -22.5, 203.74, 210.05),
          new Expected(16, -11.5, -27.63, 221.60, 256.81),
          new Expected(17, -26.34, -30.5, 228.09, 278.91),
          new Expected(18, -3.5, -21.38, 260.45, 283.24),
          new Expected(19, -26.34, -27.5, 268.10, 286.89),
          new Expected(20, 2.5, -32.34, 290.75, 312.57),
          new Expected(21, -19.5, -30.34, 292.35, 315.16),
          new Expected(22, -5.63, -24.5, 293.60, OPEN),
          new Expected(23, -19.5, -18.34, 301.20, OPEN));

  private static Path recording(String name) {
    String dir = System.getProperty("rr.data");
    Path file = dir == null ? null : Path.of(dir, "recordings", name);
    assumeTrue(
        file != null && Files.isRegularFile(file),
        "rr-data not found ("
            + file
            + "): copy the recordings folder next to this project or set RR_DATA_DIR");
    return file;
  }

  private static boolean near(double a, double b, double tol) {
    return Math.abs(a - b) <= tol;
  }

  /** Every order was numbered by its tag, and no number had to be fixed later. */
  private static void expectTagNumbers(List<TrackerEvent> events, List<String> problems) {
    for (TrackerEvent e : events) {
      if (e.type() == TrackerEvent.Type.NUMBER_FIXED) {
        problems.add("number fixed: " + e);
      } else if (e.type() == TrackerEvent.Type.ORDER_ASSIGNED && !e.detail().equals("tag")) {
        problems.add("#" + e.number() + " numbered by " + e.detail() + ", not its tag");
      }
    }
  }

  private static List<Integer> numbers(List<TrackerEvent> events, TrackerEvent.Type type) {
    return events.stream().filter(e -> e.type() == type).map(TrackerEvent::number).toList();
  }

  @Test
  void mainRoundMatchesTheTruthTable() throws Exception {
    Path log = recording("rec-20261119-215709.log");
    CustomerTracker tracker = new CustomerTracker();
    List<TrackerEvent> events = new ArrayList<>();
    tracker.setListener(events::add);
    TrackerSnapshot[] lastBeforeOver = {null};
    LogReplay replay =
        new LogReplay(tracker)
            .afterTick(t -> {
              if (t < ROUND1_CASHED_OUT) {
                lastBeforeOver[0] = tracker.snapshot();
              }
            });
    replay.run(log, ROUND1_OVER);
    assertTrue(
        replay.entityLines() > 0 && replay.barLines() > 0 && replay.chatLines() > 0,
        "the log format was not understood: " + replay.stats());

    List<String> problems = new ArrayList<>();
    expectTagNumbers(events, problems);
    Map<Integer, TrackerEvent> assigned = new HashMap<>();
    Map<Integer, TrackerEvent> served = new HashMap<>();
    for (TrackerEvent e : events) {
      switch (e.type()) {
        case ORDER_ASSIGNED -> {
          if (assigned.put(e.number(), e) != null) {
            problems.add("#" + e.number() + " assigned twice");
          }
        }
        case SERVED -> served.put(e.number(), e);
        case EXPIRED -> problems.add("unexpected expiry: " + e);
        default -> {}
      }
    }
    for (Expected x : ROUND1) {
      TrackerEvent a = assigned.get(x.number());
      if (a == null) {
        problems.add("#" + x.number() + " never assigned");
        continue;
      }
      if (!near(a.x(), x.x(), SEAT_TOLERANCE) || !near(a.z(), x.z(), SEAT_TOLERANCE)) {
        problems.add(
            "#"
                + x.number()
                + " at seat ("
                + a.x()
                + ", "
                + a.z()
                + "), expected ("
                + x.x()
                + ", "
                + x.z()
                + ")");
      }
      if (!near(a.time(), x.moodAt(), TIME_TOLERANCE)) {
        problems.add(
            "#" + x.number() + " assigned at " + a.time() + ", mood showed at " + x.moodAt());
      }
      if (!Double.isNaN(x.servedAt())) {
        TrackerEvent s = served.get(x.number());
        if (s == null) {
          problems.add("#" + x.number() + " never served");
        } else if (!near(s.time(), x.servedAt(), TIME_TOLERANCE)) {
          problems.add("#" + x.number() + " served at " + s.time() + ", expected " + x.servedAt());
        }
      }
    }
    if (assigned.size() != ROUND1.size()) {
      problems.add("assigned " + assigned.keySet() + ", expected #1–#23");
    }
    List<TrackerEvent> left =
        events.stream().filter(e -> e.type() == TrackerEvent.Type.LEFT_UNTAKEN).toList();
    if (left.size() != 1
        || !near(left.get(0).x(), 3.5, SEAT_TOLERANCE)
        || !near(left.get(0).z(), -32.34, SEAT_TOLERANCE)
        || !near(left.get(0).time(), 270.24, TIME_TOLERANCE)) {
      problems.add(
          "untaken customers: " + left + ", expected one at (3.5, -32.34) leaving at 270.24");
    }
    // The recorded stage lines (the old wording) are both recognised, at their chat times.
    List<TrackerEvent> stages =
        events.stream().filter(e -> e.type() == TrackerEvent.Type.STAGE).toList();
    if (stages.size() != 2
        || !stages.get(0).detail().equals("HEATING_UP")
        || !near(stages.get(0).time(), 172.29, TIME_TOLERANCE)
        || !stages.get(1).detail().equals("FULL_HOUSE")
        || !near(stages.get(1).time(), 315.16, TIME_TOLERANCE)) {
      problems.add("stages: " + stages + ", expected HEATING_UP at 172.29, FULL_HOUSE at 315.16");
    }
    assertTrue(problems.isEmpty(), String.join("\n", problems));

    // Just before the cash-out: #22 and #23 open, one customer still waiting to order.
    TrackerSnapshot end = lastBeforeOver[0];
    assertNotNull(end);
    List<Integer> open =
        end.customers().stream()
            .filter(c -> c.phase() == Phase.ORDERED)
            .map(CustomerView::number)
            .toList();
    assertEquals(List.of(22, 23), open.stream().sorted().toList());
    List<CustomerView> waiting =
        end.customers().stream().filter(c -> c.phase() == Phase.WAITING).toList();
    assertEquals(1, waiting.size());
    assertTrue(
        near(waiting.get(0).x(), -26.34, SEAT_TOLERANCE)
            && near(waiting.get(0).z(), -16.34, SEAT_TOLERANCE));
    // Waiting since 316.95: a fresh countdown, not "?".
    assertEquals(
        316.95 + CustomerTracker.TAKE_LIMIT_SECONDS - end.time(),
        waiting.get(0).secondsLeft(end.time()),
        0.1);
  }

  /**
   * {@code rec-20261119-213241} starts mid-round with order #3 already placed, and has no boss bar
   * lines. Without tags, #3 would have no number and the counter would number #4–#8 as 1–5.
   */
  @Test
  void midRoundRecordingHasNumbers() throws Exception {
    Path log = recording("rec-20261119-213241.log");
    CustomerTracker tracker = new CustomerTracker();
    List<TrackerEvent> events = new ArrayList<>();
    tracker.setListener(events::add);
    LogReplay replay = new LogReplay(tracker);
    replay.run(log, Double.MAX_VALUE);
    assertTrue(replay.entityLines() > 0, "the log format was not understood: " + replay.stats());

    List<String> problems = new ArrayList<>();
    expectTagNumbers(events, problems);
    assertTrue(problems.isEmpty(), String.join("\n", problems));
    assertEquals(List.of(4, 5, 6, 7, 8), numbers(events, TrackerEvent.Type.ORDER_ASSIGNED));
    // The chat completes #3–#6; #3 is the order placed before the recording.
    assertEquals(List.of(3, 4, 5, 6), numbers(events, TrackerEvent.Type.SERVED));
  }

  @Test
  void expiriesAndAnUntakenCustomer() throws Exception {
    Path log = recording("rec-20261119-221005.log");
    CustomerTracker tracker = new CustomerTracker();
    List<TrackerEvent> events = new ArrayList<>();
    tracker.setListener(events::add);
    // Per order number: (time, predicted seconds left) every tick while it is open.
    Map<Integer, List<double[]>> predictions = new HashMap<>();
    LogReplay replay =
        new LogReplay(tracker)
            .afterTick(t -> {
              for (CustomerView c : tracker.snapshot().customers()) {
                if (c.phase() == Phase.ORDERED
                    && c.number() > 0
                    && !Double.isNaN(c.secondsLeft(t))) {
                  predictions
                      .computeIfAbsent(c.number(), n -> new ArrayList<>())
                      .add(new double[] {t, c.secondsLeft(t)});
                }
              }
            });
    replay.run(log, Double.MAX_VALUE);
    assertTrue(
        replay.entityLines() > 0 && replay.barLines() > 0,
        "the log format was not understood: " + replay.stats());

    List<String> problems = new ArrayList<>();
    expectTagNumbers(events, problems);
    Map<Integer, TrackerEvent> expired = new HashMap<>();
    events.stream()
        .filter(e -> e.type() == TrackerEvent.Type.EXPIRED)
        .forEach(e -> expired.put(e.number(), e));
    if (!expired.keySet().containsAll(List.of(7, 8))) {
      problems.add("expired " + expired.keySet() + ", expected #7 and #8");
    } else if (!near(expired.get(7).time(), 165.99, TIME_TOLERANCE)) {
      problems.add("#7 expired at " + expired.get(7).time() + ", expected 165.99");
    }
    boolean untaken =
        events.stream()
            .anyMatch(e ->
                e.type() == TrackerEvent.Type.LEFT_UNTAKEN
                    && near(e.x(), -20.5, SEAT_TOLERANCE)
                    && near(e.z(), -30.34, SEAT_TOLERANCE)
                    && near(e.time(), 199.94, TIME_TOLERANCE));
    if (!untaken) {
      problems.add(
          "no untaken customer at (-20.5, -30.34) leaving at 199.94: "
              + events.stream().filter(e -> e.type() == TrackerEvent.Type.LEFT_UNTAKEN).toList());
    }

    // Halfway through each expired order's life, its countdown predicts the expiry within 3 s.
    for (TrackerEvent e : expired.values()) {
      List<double[]> p = predictions.get(e.number());
      if (p == null || p.isEmpty()) {
        problems.add("#" + e.number() + " never had a countdown");
        continue;
      }
      double mid = (p.get(0)[0] + e.time()) / 2;
      double[] at =
          p.stream()
              .min((a, b) -> Double.compare(Math.abs(a[0] - mid), Math.abs(b[0] - mid)))
              .orElseThrow();
      double predicted = at[0] + at[1];
      System.out.printf(
          "#%d: at %.2f predicted expiry %.2f, expired at %.2f (off by %+.2f s)%n",
          e.number(), at[0], predicted, e.time(), predicted - e.time());
      if (!near(predicted, e.time(), 3.0)) {
        problems.add(
            "#"
                + e.number()
                + " at "
                + at[0]
                + " predicted expiry "
                + predicted
                + ", it expired at "
                + e.time());
      }
    }
    assertTrue(problems.isEmpty(), String.join("\n", problems));
  }
}
