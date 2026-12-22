package io.github.gotmemes.restaurantrusher.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.gotmemes.restaurantrusher.core.CustomerTracker;
import io.github.gotmemes.restaurantrusher.core.CustomerView;
import io.github.gotmemes.restaurantrusher.core.Dish;
import io.github.gotmemes.restaurantrusher.core.Phase;
import io.github.gotmemes.restaurantrusher.core.TrackerEvent;
import io.github.gotmemes.restaurantrusher.core.UrgencyAlarm;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Replays the RR Recorder rounds from 12 Dec 2026, after Mineplex's December update: Peppermint
 * Parlor, with the seat indicators as {@code text_display} glyphs instead of {@code rr:} item
 * models. {@code rec-20261212-153635} is one game, first person until 358.7 s and third person
 * after; {@code -161741} is the last 45 s of a third-person game; {@code -163024} switches first
 * person on and off four times mid-round. The recordings hold no camera, so the tracker can't tell
 * the modes apart: it must simply never lose a customer across a switch.
 */
class DecemberUpdateReplayTest {

  private static final double TIME_TOLERANCE = 0.06;
  private static final double SEAT_TOLERANCE = 0.06;

  private static final Pattern ORDER_CHAT =
      Pattern.compile("chat\\[[^]]*]: Game> Order #(\\d+) (completed|expired)");
  private static final Pattern STAMP = Pattern.compile("^\\s*(\\d+\\.\\d+)\\s");

  /** Each order's dishes in {@code 153635}, from the item served at its seat (or its card). */
  private static final Map<Integer, List<Dish>> DISHES_153635 = new TreeMap<>();

  static {
    Dish pudding = Dish.CHRISTMAS_PUDDING;
    Dish turkey = Dish.ROAST_TURKEY;
    Dish cocoa = Dish.HOT_CHOCOLATE;
    Dish ginger = Dish.GINGERBREAD_MAN;
    Dish potatoes = Dish.ROAST_POTATOES;
    Object[][] table = {
      {1, pudding},
      {2, turkey},
      {3, cocoa},
      {4, ginger},
      {5, ginger},
      {6, potatoes},
      {7, cocoa},
      {8, turkey},
      {9, pudding},
      {10, turkey},
      {11, pudding},
      {12, ginger},
      {13, pudding},
      {14, turkey},
      {15, ginger},
      {16, turkey},
      {17, turkey},
      {18, pudding},
      {19, potatoes},
      {20, turkey},
      {21, pudding, potatoes},
      {22, pudding},
      {23, pudding, ginger},
      {24, turkey},
      {25, pudding, potatoes},
      {26, turkey},
      {27, ginger, ginger}
    };
    for (Object[] row : table) {
      List<Dish> dishes = new ArrayList<>();
      for (int i = 1; i < row.length; i++) {
        dishes.add((Dish) row[i]);
      }
      DISHES_153635.put((Integer) row[0], dishes);
    }
  }

  private static Path recording(String name) {
    String dir = System.getProperty("rr.data");
    Path file = dir == null ? null : Path.of(dir, "recordings", name);
    assumeTrue(
        file != null && Files.isRegularFile(file),
        "rr-data not found (" + file + "): copy the 12 Dec recordings into its recordings folder");
    return file;
  }

  private static boolean near(double a, double b, double tol) {
    return Math.abs(a - b) <= tol;
  }

  /** One replay's events plus what the tracker showed. */
  private record Run(
      List<TrackerEvent> events, Map<Integer, List<Dish>> dishes, List<Double> droppedTicks) {}

  /**
   * Replays {@code log}, recording each order's dishes as shown and every tick between {@code from}
   * and {@code until} at which the snapshot was inactive while an alert, bubble or mood was shown
   * (an empty restaurant going inactive hides nothing).
   */
  private static Run replay(Path log, double from, double until) throws IOException {
    CustomerTracker tracker = new CustomerTracker();
    List<TrackerEvent> events = new ArrayList<>();
    tracker.setListener(events::add);
    Map<Integer, List<Dish>> dishes = new HashMap<>();
    List<Double> dropped = new ArrayList<>();
    LogReplay[] self = {null};
    LogReplay replay =
        new LogReplay(tracker)
            .afterTick(t -> {
              if (t >= from
                  && t <= until
                  && !tracker.snapshot().active()
                  && self[0].anySeatIndicatorShown()) {
                dropped.add(t);
              }
              for (CustomerView c : tracker.snapshot().customers()) {
                if (c.phase() == Phase.ORDERED && c.number() > 0 && !c.dishes().isEmpty()) {
                  dishes.putIfAbsent(c.number(), c.dishes());
                }
              }
            });
    self[0] = replay;
    replay.run(log, Double.MAX_VALUE);
    assertTrue(
        replay.entityLines() > 0 && replay.barLines() > 0 && replay.chatLines() > 0,
        "the log format was not understood: " + replay.stats());
    return new Run(events, dishes, dropped);
  }

  /** {number → chat time} of the log's own {@code Order #N completed/expired} lines. */
  private static Map<Integer, Double> chatOrders(Path log, String what) throws IOException {
    Map<Integer, Double> out = new TreeMap<>();
    for (String line : Files.readAllLines(log, StandardCharsets.UTF_8)) {
      Matcher m = ORDER_CHAT.matcher(line);
      Matcher s = STAMP.matcher(line);
      if (m.find() && m.group(2).equals(what) && s.find()) {
        out.put(Integer.parseInt(m.group(1)), Double.parseDouble(s.group(1)));
      }
    }
    return out;
  }

  /**
   * Every order was numbered by its tag, every completion and expiry in chat ended the seat with
   * that number at that time, and the tracker ended no order chat didn't mention.
   */
  private static void expectChatOutcomes(Path log, Run run, List<String> problems)
      throws IOException {
    for (TrackerEvent e : run.events()) {
      if (e.type() == TrackerEvent.Type.NUMBER_FIXED) {
        problems.add("number fixed: " + e);
      } else if (e.type() == TrackerEvent.Type.ORDER_ASSIGNED && !e.detail().equals("tag")) {
        problems.add("#" + e.number() + " numbered by " + e.detail() + ", not its tag");
      }
    }
    for (String what : List.of("completed", "expired")) {
      TrackerEvent.Type type =
          what.equals("completed") ? TrackerEvent.Type.SERVED : TrackerEvent.Type.EXPIRED;
      Map<Integer, Double> chat = chatOrders(log, what);
      Map<Integer, Double> seen = new TreeMap<>();
      for (TrackerEvent e : run.events()) {
        if (e.type() == type) {
          seen.put(e.number(), e.time());
        }
      }
      if (!seen.keySet().equals(chat.keySet())) {
        problems.add(type + " " + seen.keySet() + ", chat says " + what + " " + chat.keySet());
        continue;
      }
      for (Map.Entry<Integer, Double> c : chat.entrySet()) {
        // A serve is seen on the +Ns text, which can land a tick either side of the chat line.
        double tol = type == TrackerEvent.Type.SERVED ? 0.3 : TIME_TOLERANCE;
        if (!near(seen.get(c.getKey()), c.getValue(), tol)) {
          problems.add(
              "#"
                  + c.getKey()
                  + " "
                  + type
                  + " at "
                  + seen.get(c.getKey())
                  + ", chat at "
                  + c.getValue());
        }
      }
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "rec-20261212-153635.log",
        "rec-20261212-161741.log",
        "rec-20261212-163024.log",
        "rec-20261212-171049.log",
        "rec-20261214-194306.log", // Bakery, into Food Fight
        "rec-20261214-201925.log" // Bakery, Full House to Food Fight
      })
  void chatOutcomesMatchAndTrackingNeverDrops(String name) throws Exception {
    Path log = recording(name);
    // Customers may never vanish before the end-of-round lines.
    Run run = replay(log, 0, endOfRound(log) - 0.01);
    List<String> problems = new ArrayList<>();
    expectChatOutcomes(log, run, problems);
    if (!run.droppedTicks().isEmpty()) {
      problems.add("customers vanished mid-round at " + run.droppedTicks() + " s");
    }
    assertTrue(problems.isEmpty(), name + ":\n" + String.join("\n", problems));
  }

  /** The first end-of-round line's time, or the last stamp if the recording stops before it. */
  private static double endOfRound(Path log) throws IOException {
    double last = 0;
    for (String line : Files.readAllLines(log, StandardCharsets.UTF_8)) {
      Matcher s = STAMP.matcher(line);
      if (!s.find()) {
        continue;
      }
      last = Double.parseDouble(s.group(1));
      if (line.contains("The chefs cashed out early!") || line.contains("Service is over!")) {
        return last;
      }
    }
    return last;
  }

  @Test
  void peppermintParlorRound() throws Exception {
    Path log = recording("rec-20261212-153635.log");
    Run run = replay(log, 0, Double.MAX_VALUE);
    List<String> problems = new ArrayList<>();

    List<Integer> assigned =
        run.events().stream()
            .filter(e -> e.type() == TrackerEvent.Type.ORDER_ASSIGNED)
            .map(TrackerEvent::number)
            .sorted()
            .toList();
    if (!assigned.equals(List.copyOf(DISHES_153635.keySet()))) {
      problems.add("assigned " + assigned + ", expected #1–#27");
    }
    for (Map.Entry<Integer, List<Dish>> x : DISHES_153635.entrySet()) {
      List<Dish> shown = run.dishes().get(x.getKey());
      if (!x.getValue().equals(shown)) {
        problems.add("#" + x.getKey() + " showed " + shown + ", expected " + x.getValue());
      }
    }
    // The one customer nobody took left after exactly 30 s.
    List<TrackerEvent> left =
        run.events().stream().filter(e -> e.type() == TrackerEvent.Type.LEFT_UNTAKEN).toList();
    if (left.size() != 1
        || !near(left.get(0).x(), -24.38, SEAT_TOLERANCE)
        || !near(left.get(0).z(), 13.0, SEAT_TOLERANCE)
        || !near(left.get(0).time(), 359.03, TIME_TOLERANCE)) {
      problems.add("untaken: " + left + ", expected one at (-24.38, 13) leaving at 359.03");
    }
    List<TrackerEvent> stages =
        run.events().stream().filter(e -> e.type() == TrackerEvent.Type.STAGE).toList();
    assertEquals(1, stages.size(), "stages: " + stages);
    assertEquals("HEATING_UP", stages.get(0).detail());
    assertTrue(problems.isEmpty(), String.join("\n", problems));
  }

  /**
   * {@code 161741} starts mid-round in third person, with no round banner: the three open orders
   * take their numbers from their tags, and the two placed later are numbered as they show.
   */
  @Test
  void midRoundColdStart() throws Exception {
    Path log = recording("rec-20261212-161741.log");
    CustomerTracker tracker = new CustomerTracker();
    List<TrackerEvent> events = new ArrayList<>();
    tracker.setListener(events::add);
    List<List<Integer>> early = new ArrayList<>();
    LogReplay replay =
        new LogReplay(tracker)
            .afterTick(t -> {
              if (early.isEmpty() && t >= 1.0) {
                early.add(
                    tracker.snapshot().customers().stream()
                        .filter(c -> c.phase() == Phase.ORDERED)
                        .map(CustomerView::number)
                        .sorted()
                        .toList());
              }
            });
    replay.run(log, Double.MAX_VALUE);
    assertEquals(List.of(List.of(21, 22, 23)), early, "open orders 1 s in");
    assertEquals(
        List.of(24, 25),
        events.stream()
            .filter(e -> e.type() == TrackerEvent.Type.ORDER_ASSIGNED)
            .map(TrackerEvent::number)
            .toList());
  }

  /**
   * The urgency sound in {@code 171049}, a Bakery round where every order expired: each order's
   * card turns red once, before it expires, and only once.
   */
  @Test
  void urgencySoundOncePerExpiringOrder() throws Exception {
    Path log = recording("rec-20261212-171049.log");
    CustomerTracker tracker = new CustomerTracker();
    List<TrackerEvent> events = new ArrayList<>();
    tracker.setListener(events::add);
    UrgencyAlarm alarm = new UrgencyAlarm();
    Map<Integer, List<Double>> fired = new TreeMap<>();
    new LogReplay(tracker)
        .afterTick(t -> {
          for (CustomerView c : alarm.update(tracker.snapshot().customers(), t)) {
            if (c.phase() == Phase.ORDERED) {
              fired.computeIfAbsent(c.number(), n -> new ArrayList<>()).add(t);
            }
          }
        })
        .run(log, Double.MAX_VALUE);
    Map<Integer, Double> expired = new TreeMap<>();
    for (TrackerEvent e : events) {
      if (e.type() == TrackerEvent.Type.EXPIRED) {
        expired.put(e.number(), e.time());
      }
    }
    assertTrue(!expired.isEmpty(), "no expiries in " + log);
    assertEquals(expired.keySet(), fired.keySet(), "orders whose card turned red: " + fired);
    List<String> problems = new ArrayList<>();
    for (Map.Entry<Integer, List<Double>> f : fired.entrySet()) {
      double at = expired.get(f.getKey());
      if (f.getValue().size() != 1 || f.getValue().get(0) >= at) {
        problems.add("#" + f.getKey() + " fired at " + f.getValue() + ", expired at " + at);
      }
    }
    assertTrue(problems.isEmpty(), String.join("\n", problems));
  }
}
