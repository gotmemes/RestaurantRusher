package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Synthetic life cycles; the real ones are replayed in {@code ReplayTest}. */
class CustomerTrackerTest {

  private CustomerTracker tracker;
  private final List<TrackerEvent> events = new ArrayList<>();

  /**
   * One seat's indicator entities: alert, speech, mood (model swapped), served text, and the order
   * tag, which exists once {@code tagNumber} is set and shows with the mood.
   */
  private static final class SeatEntities {
    final int alert;
    final int speech;
    final int mood;
    final int served;
    final int tag;
    final double x;
    final double z;
    boolean alertShown;
    boolean speechShown;
    boolean moodShown;
    boolean servedExists;
    int tagNumber = -1;
    boolean present = true;

    /**
     * Since Mineplex's December 2026 update the alert, bubble and mood are text-display glyphs,
     * shown at fixed scales; before it they were item models.
     */
    boolean glyph;

    /** The alert's scale when shown, as a glyph (the game's is 0.55). */
    double alertScale = 0.55;

    SeatEntities(int base, double x, double z) {
      this.alert = base;
      this.speech = base + 1;
      this.mood = base + 2;
      this.served = base + 3;
      this.tag = base + 4;
      this.x = x;
      this.z = z;
    }

    void addTo(List<Indicator> out) {
      if (!present) {
        return;
      }
      out.add(indicator(alert, IndicatorKind.ALERT, -57.43, alertShown, alertScale));
      out.add(indicator(speech, IndicatorKind.SPEECH, -57.43, speechShown, 0.75));
      out.add(indicator(mood, IndicatorKind.MOOD_HAPPY, -57.38, moodShown, 0.26));
      if (servedExists) {
        out.add(new Indicator(served, IndicatorKind.SERVED_TEXT, x, -57.38, z, true, -1, glyph, 1));
      }
      if (tagNumber >= 0) {
        out.add(
            new Indicator(
                tag,
                IndicatorKind.ORDER_TAG,
                x,
                -57.38,
                z,
                moodShown,
                tagNumber,
                glyph,
                moodShown ? 1.7 : 0));
      }
    }

    private Indicator indicator(
        int id, IndicatorKind kind, double y, boolean shown, double glyphScale) {
      return glyph
          ? new Indicator(id, kind, x, y, z, shown, -1, true, shown ? glyphScale : 0)
          : new Indicator(id, kind, x, y, z, shown);
    }

    /** The customer orders: the bubble hides, the mood and (if set) the tag show. */
    void order(int tagNumber) {
      alertShown = false;
      speechShown = false;
      moodShown = true;
      this.tagNumber = tagNumber;
    }
  }

  private final List<SeatEntities> world = new ArrayList<>();
  private final List<OrderCard> bar = new ArrayList<>();

  @BeforeEach
  void setUp() {
    tracker = new CustomerTracker();
    tracker.setListener(events::add);
    tracker.onChat("  Take orders, cook food, and serve customers", 0);
    tick(0.0); // warm: nothing seated yet
  }

  private void tick(double t) {
    List<Indicator> inds = new ArrayList<>();
    for (SeatEntities s : world) {
      s.addTo(inds);
    }
    tracker.update(t, inds, List.copyOf(bar), !bar.isEmpty());
  }

  private static OrderCard card(int n, int fill) {
    return new OrderCard(
        n, List.of(Dish.FRIES), 36, fill, Urgency.fromFraction(fill / 36.0).cardRgb);
  }

  private CustomerView only() {
    List<CustomerView> cs = tracker.snapshot().customers();
    assertEquals(1, cs.size(), "customers: " + cs);
    return cs.get(0);
  }

  private CustomerView at(SeatEntities s) {
    return tracker.snapshot().customers().stream()
        .filter(c -> c.x() == s.x && c.z() == s.z)
        .findFirst()
        .orElseThrow(() -> new AssertionError("no customer at " + s.x + ", " + s.z));
  }

  private List<TrackerEvent> eventsOf(TrackerEvent.Type type) {
    return events.stream().filter(e -> e.type() == type).toList();
  }

  /** A card first seen in Food Fight starts from 40% of the dishes' default timer. */
  @Test
  void foodFightShortensNewCards() {
    tracker.onChat(
        "Game> ★★★★ FOOD FIGHT! Customers are at 40% patience, orders no longer earn time", 5.0);
    assertEquals(Stage.FOOD_FIGHT, tracker.stage());
    assertEquals(
        List.of("FOOD_FIGHT"),
        eventsOf(TrackerEvent.Type.STAGE).stream().map(TrackerEvent::detail).toList());
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    world.add(s);
    s.speechShown = true;
    tick(10.0);
    bar.add(card(1, 36));
    s.order(1);
    tick(12.0);
    CustomerView c = only();
    assertEquals(1, c.number());
    assertEquals(36 * 55.0 * 0.4 / 36, c.secondsLeft(12.0), 1e-6);

    // The next round starts in the normal stage.
    tracker.onChat("  Take orders, cook food, and serve customers", 400);
    assertEquals(Stage.NORMAL, tracker.stage());
  }

  /**
   * An order keeps the patience of its speech bubble: a card that shows 2.65 s after it, but after
   * the Food Fight line, still starts from the normal timer (14 Dec: such a card drained at the
   * normal speed).
   */
  @Test
  void cardOrderedBeforeFoodFightKeepsNormalPatience() {
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    world.add(s);
    s.speechShown = true;
    tick(10.0);
    tracker.onChat("Game> ★★★★ FOOD FIGHT! Customers are at 40% patience", 11.0);
    bar.add(card(1, 36));
    s.order(1);
    tick(12.0);
    assertEquals(55.0, only().secondsLeft(12.0), 1e-6);
  }

  /**
   * Open cards keep their speed through the Food Fight line (14 Dec), so a card ordered before it
   * still teaches its dish's timer.
   */
  @Test
  void cardOpenAcrossFoodFightStillTeaches() {
    double rate = 3.6;
    for (double t = 1; t < 40; t += 0.05) {
      if (t >= 20 && tracker.stage() != Stage.FOOD_FIGHT) {
        tracker.onChat("Game> ★★★★ FOOD FIGHT! Customers are at 40% patience", t);
      }
      int fill = (int) Math.ceil(35.3 - (t - 1) / rate - 0.5);
      bar.clear();
      bar.add(new OrderCard(1, List.of(Dish.CHOCOLATE_CAKE), 36, fill, -1));
      tick(t);
    }
    bar.clear();
    tick(40 + CustomerTracker.DRAIN_FORGET + 0.1);
    assertEquals(
        (3 * Dish.CHOCOLATE_CAKE.defaultSeconds + rate * 36) / 4,
        tracker.dishTimers().seconds(Dish.CHOCOLATE_CAKE),
        0.2);
  }

  /** Drains a 1-dish card from fill 35 at {@code rate} s/px between t0 and t1, then removes it. */
  private void drainCard(int n, Dish dish, double rate, double t0, double t1) {
    for (double t = t0; t < t1; t += 0.05) {
      int fill = (int) Math.ceil(35.3 - (t - t0) / rate - 0.5);
      bar.removeIf(c -> c.number() == n);
      bar.add(new OrderCard(n, List.of(dish), 36, fill, -1));
      tick(t);
    }
    bar.removeIf(c -> c.number() == n);
    tick(t1 + CustomerTracker.DRAIN_FORGET + 0.1);
  }

  /** A finished card moves its dish's timer a quarter of the way to what it measured. */
  @Test
  void learnsFromAFinishedCard() {
    int[] learned = {0};
    tracker.setOnLearned(() -> learned[0]++);
    drainCard(1, Dish.CHOCOLATE_CAKE, 3.6, 1, 45);
    assertEquals(1, learned[0]);
    assertEquals(
        (3 * Dish.CHOCOLATE_CAKE.defaultSeconds + 3.6 * 36) / 4,
        tracker.dishTimers().seconds(Dish.CHOCOLATE_CAKE),
        0.2);
  }

  /**
   * A card ordered in Food Fight (another patience) teaches nothing. It shows 3.5 s after the line,
   * so its bubble (2.65 s before the card) came after it.
   */
  @Test
  void foodFightCardsDontTeach() {
    tracker.onChat("Game> FOOD FIGHT! Customers are at 40% patience", 0.5);
    drainCard(1, Dish.CHOCOLATE_CAKE, 1.0, 4, 18);
    assertEquals(
        Dish.CHOCOLATE_CAKE.defaultSeconds,
        tracker.dishTimers().seconds(Dish.CHOCOLATE_CAKE),
        1e-9);
  }

  /** Too few px drained (served fast): no lesson. */
  @Test
  void shortCardsDontTeach() {
    drainCard(1, Dish.CHOCOLATE_CAKE, 3.6, 1, 15); // about 4 px
    assertEquals(
        Dish.CHOCOLATE_CAKE.defaultSeconds,
        tracker.dishTimers().seconds(Dish.CHOCOLATE_CAKE),
        1e-9);
  }

  /** A repeated stage line is not a new stage. */
  @Test
  void repeatedStageLineIsIgnored() {
    tracker.onChat("Game> Heating Up! Serves now give 90% time, failed orders cost 5s.", 5.0);
    tracker.onChat("Game> ★ Heating Up! Customers are losing patience faster.", 6.0);
    assertEquals(Stage.HEATING_UP, tracker.stage());
    assertEquals(1, eventsOf(TrackerEvent.Type.STAGE).size());
  }

  @Test
  void fullLifeCycle() {
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    world.add(s);
    s.alertShown = true;
    tick(10.0);
    CustomerView c = only();
    assertEquals(Phase.WAITING, c.phase());
    assertEquals("30s", Labels.label(c, 10.0, true));
    assertEquals("21s", Labels.label(c, 19.5, true));
    assertEquals(Urgency.GREEN, c.urgency(19.5));
    assertEquals(Urgency.YELLOW, c.urgency(26.0));
    assertEquals(Urgency.RED, c.urgency(36.0));

    s.alertShown = false;
    s.speechShown = true;
    tick(14.0);
    assertEquals("...", Labels.label(only(), 14.0, true));

    // The card arrives ~10 ms before the mood, in its own client tick.
    bar.add(card(1, 34));
    tick(16.60);
    s.speechShown = false;
    s.moodShown = true;
    tick(16.65);
    c = only();
    assertEquals(Phase.ORDERED, c.phase());
    assertEquals(1, c.number());
    assertEquals(List.of(Dish.FRIES), c.dishes());
    assertTrue(Labels.label(c, 16.65, true).startsWith("#1 "), Labels.label(c, 16.65, true));
    assertEquals("#1", Labels.label(c, 16.65, false));
    assertEquals(Urgency.GREEN, c.urgency(16.65));

    s.moodShown = false;
    s.servedExists = true;
    tracker.onChat("Game> Order #1 completed. +17 seconds", 40.0);
    tick(40.0);
    assertTrue(tracker.snapshot().customers().isEmpty());
    s.present = false;
    bar.clear();
    tick(40.3);

    assertEquals(
        List.of(TrackerEvent.Type.ORDER_ASSIGNED, TrackerEvent.Type.SERVED),
        events.stream().map(TrackerEvent::type).toList());
    assertEquals(1, events.get(0).number());
    assertEquals(16.65, events.get(0).time(), 1e-9);
    assertEquals(1, events.get(1).number());
  }

  @Test
  void ordersAreNumberedInTheOrderTheyArePlaced() {
    SeatEntities a = new SeatEntities(100, -26.34, -15.5);
    SeatEntities b = new SeatEntities(200, -13.5, -21.38);
    world.add(a);
    world.add(b);
    a.alertShown = true;
    b.alertShown = true;
    tick(1);
    // b orders first, so b is #1 even though a sat first.
    b.alertShown = false;
    b.moodShown = true;
    bar.add(card(1, 34));
    tick(5);
    a.alertShown = false;
    a.moodShown = true;
    bar.add(card(2, 34));
    tick(8);
    List<CustomerView> cs = tracker.snapshot().customers();
    assertEquals(2, cs.get(0).number(), "seat a");
    assertEquals(1, cs.get(1).number(), "seat b");
  }

  @Test
  void untakenCustomerLeavesAfterThirtySeconds() {
    SeatEntities s = new SeatEntities(100, 3.5, -32.34);
    world.add(s);
    s.alertShown = true;
    tick(240.24);
    assertEquals("1s", Labels.label(only(), 269.5, true));
    s.alertShown = false;
    tick(270.24);
    assertTrue(tracker.snapshot().customers().isEmpty(), "hidden alert is not drawn");
    s.present = false;
    tick(270.50);
    assertEquals(1, events.size());
    TrackerEvent e = events.get(0);
    assertEquals(TrackerEvent.Type.LEFT_UNTAKEN, e.type());
    assertEquals(270.24, e.time(), 1e-9);
    assertEquals(3.5, e.x(), 1e-9);
  }

  @Test
  void customersAlreadyWaitingWhenWeJoinHaveUnknownTimes() {
    tracker.leaveWorld();
    SeatEntities waiting = new SeatEntities(100, -19.5, -15.66);
    SeatEntities ordered = new SeatEntities(200, -20.5, -18.34);
    waiting.alertShown = true;
    ordered.moodShown = true;
    world.add(waiting);
    world.add(ordered);
    bar.add(card(5, 20));
    tick(100);
    List<CustomerView> cs = tracker.snapshot().customers();
    assertEquals(2, cs.size());
    assertEquals("?", Labels.label(cs.get(0), 100, true));
    assertEquals("#?", Labels.label(cs.get(1), 100, true));
    // A later order still gets its card's number.
    SeatEntities late = new SeatEntities(300, -7.5, -21.38);
    world.add(late);
    late.alertShown = true;
    tick(101);
    assertEquals("30s", Labels.label(tracker.snapshot().customers().get(2), 101, true));
    late.alertShown = false;
    late.moodShown = true;
    bar.add(card(6, 34));
    tick(105);
    assertEquals(6, tracker.snapshot().customers().get(2).number());
  }

  @Test
  void completionChatCorrectsAWrongNumber() {
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    world.add(s);
    s.alertShown = true;
    tick(1);
    s.alertShown = false;
    s.moodShown = true;
    tick(5); // no card: falls back to the counter after the match window
    tick(6.5);
    assertEquals(1, only().number());
    s.moodShown = false;
    s.servedExists = true;
    tick(30);
    tracker.onChat("Game> Order #4 completed. +20 seconds", 30.04);
    tick(30.05);
    TrackerEvent fix =
        events.stream()
            .filter(e -> e.type() == TrackerEvent.Type.NUMBER_FIXED)
            .findFirst()
            .orElseThrow();
    assertEquals(4, fix.number());
    assertEquals("was #1", fix.detail());
  }

  @Test
  void expiryChatRemovesTheCustomer() {
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    world.add(s);
    s.alertShown = true;
    tick(1);
    s.alertShown = false;
    s.moodShown = true;
    bar.add(card(7, 34));
    tick(4);
    assertEquals(7, only().number());
    tracker.onChat("Game> Order #7 expired, customer has left.", 60);
    bar.clear();
    tick(60);
    assertTrue(tracker.snapshot().customers().isEmpty());
    assertEquals(TrackerEvent.Type.EXPIRED, events.get(events.size() - 1).type());
  }

  /**
   * Seats a (seen first, so it wins a timing tie) and b order in the same tick, but the tags say b
   * ordered first.
   */
  private SeatEntities[] orderTwoInOneTick() {
    SeatEntities a = new SeatEntities(100, -26.34, -15.5);
    SeatEntities b = new SeatEntities(200, -13.5, -21.38);
    world.add(a);
    world.add(b);
    a.alertShown = true;
    b.alertShown = true;
    tick(1);
    bar.add(card(1, 34));
    bar.add(card(2, 34));
    a.order(2);
    b.order(1);
    tick(5);
    return new SeatEntities[] {a, b};
  }

  @Test
  void sameTickOrdersTakeTheirTags() {
    SeatEntities[] ab = orderTwoInOneTick();
    tick(7); // past the match window
    assertEquals(2, at(ab[0]).number());
    assertEquals(1, at(ab[1]).number());
    List<TrackerEvent> assigned = eventsOf(TrackerEvent.Type.ORDER_ASSIGNED);
    assertEquals(2, assigned.size());
    assertTrue(assigned.stream().allMatch(e -> e.detail().equals("tag")), assigned.toString());
    assertTrue(eventsOf(TrackerEvent.Type.NUMBER_FIXED).isEmpty());
  }

  @Test
  void expiryEndsTheTaggedSeat() {
    SeatEntities[] ab = orderTwoInOneTick();
    SeatEntities a = ab[0];
    SeatEntities b = ab[1];
    tracker.onChat("Game> Order #1 expired, customer has left.", 60);
    bar.remove(0);
    tick(60);
    b.present = false;
    tick(60.3);
    assertEquals(2, only().number(), "seat a is still waiting for #2");
    assertEquals(a.x, only().x());

    a.moodShown = false;
    a.servedExists = true;
    tracker.onChat("Game> Order #2 completed. +20 seconds", 70);
    tick(70);
    List<TrackerEvent> served = eventsOf(TrackerEvent.Type.SERVED);
    assertEquals(1, served.size());
    assertEquals(2, served.get(0).number());
    assertEquals(a.x, served.get(0).x());
    assertEquals(1, eventsOf(TrackerEvent.Type.EXPIRED).get(0).number());
    assertEquals(b.x, eventsOf(TrackerEvent.Type.EXPIRED).get(0).x());
    assertTrue(eventsOf(TrackerEvent.Type.NUMBER_FIXED).isEmpty());
  }

  /** The December 2026 glyph indicators go through the same life cycle as the item ones. */
  @Test
  void glyphSeatIsNumberedAndServed() {
    SeatEntities s = new SeatEntities(100, -29.63, -17.5);
    s.glyph = true;
    world.add(s);
    s.alertShown = true;
    tick(31.89);
    assertEquals(Phase.WAITING, only().phase());
    assertEquals("30s", Labels.label(only(), 31.89, true));
    s.alertShown = false;
    s.speechShown = true;
    tick(32.08);
    assertEquals(Phase.ORDERING, only().phase());
    bar.add(card(1, 35));
    s.order(1);
    tick(34.74);
    CustomerView c = only();
    assertEquals(Phase.ORDERED, c.phase());
    assertEquals(1, c.number());
    s.servedExists = true;
    tick(103.04);
    assertTrue(tracker.snapshot().customers().isEmpty());
    assertTrue(
        events.stream().anyMatch(e -> e.type() == TrackerEvent.Type.SERVED && e.number() == 1));
  }

  /**
   * A lone glyph could be any Mineplex game's: without a round banner or an order bar, only one
   * shown at its Restaurant Rush scale makes the snapshot active.
   */
  @Test
  void glyphsAloneNeedTheirScale() {
    tracker.leaveWorld();
    SeatEntities s = new SeatEntities(100, -29.63, -17.5);
    s.glyph = true;
    s.alertScale = 1.0; // another game's hologram using the same code point
    world.add(s);
    s.alertShown = true;
    tick(10);
    assertFalse(tracker.snapshot().active(), "a glyph at another scale");
    s.alertScale = 0.55;
    tick(10.05);
    assertTrue(tracker.snapshot().active(), "the alert at its own scale");
    assertEquals(Phase.WAITING, only().phase());
  }

  @Test
  void coldStartReadsTheTag() {
    tracker.leaveWorld();
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    s.order(5);
    world.add(s);
    bar.add(card(5, 20));
    tick(100);
    assertEquals(5, only().number());
    assertEquals("#5", Labels.label(only(), 100, false));
  }

  @Test
  void aLateTagOverridesCardPairing() {
    SeatEntities a = new SeatEntities(100, -26.34, -15.5);
    SeatEntities b = new SeatEntities(200, -13.5, -21.38);
    world.add(a);
    world.add(b);
    a.alertShown = true;
    b.alertShown = true;
    tick(1);
    bar.add(card(1, 34));
    bar.add(card(2, 34));
    a.order(-1);
    b.order(-1);
    tick(5);
    assertEquals(1, at(a).number(), "a wins the timing tie");
    a.tagNumber = 2;
    b.tagNumber = 1;
    tick(5.05);
    assertEquals(2, at(a).number());
    assertEquals(1, at(b).number());
    List<TrackerEvent> fixed = eventsOf(TrackerEvent.Type.NUMBER_FIXED);
    assertEquals(2, fixed.size(), fixed.toString());
    assertEquals("tag, was #1", fixed.get(0).detail());
  }

  @Test
  void aCardTakenByATagIsNotPairedAgain() {
    SeatEntities a = new SeatEntities(100, -26.34, -15.5);
    SeatEntities b = new SeatEntities(200, -13.5, -21.38);
    world.add(a);
    world.add(b);
    a.alertShown = true;
    b.alertShown = true;
    tick(1);
    bar.add(card(1, 34));
    bar.add(card(2, 34));
    a.order(1);
    b.order(-1); // b's tag is not read
    tick(5);
    assertEquals(1, at(a).number());
    assertEquals(2, at(b).number());
    assertEquals("card", eventsOf(TrackerEvent.Type.ORDER_ASSIGNED).get(1).detail());
  }

  @Test
  void anUntaggedServeDoesNotRenumberATaggedSeat() {
    // b first, so the +Ns timing match meets a last and, on a tie, picks it.
    SeatEntities b = new SeatEntities(200, -13.5, -21.38);
    SeatEntities a = new SeatEntities(100, -26.34, -15.5);
    world.add(b);
    world.add(a);
    a.alertShown = true;
    b.alertShown = true;
    tick(1);
    bar.add(card(5, 34));
    bar.add(card(6, 34));
    a.order(5);
    b.order(-1); // b's tag is not read: it takes card #6
    tick(5);
    assertEquals(6, at(b).number());

    // Both served in one tick; the chat for untagged #6 comes first.
    for (SeatEntities s : List.of(a, b)) {
      s.moodShown = false;
      s.servedExists = true;
    }
    tracker.onChat("Game> Order #6 completed. +20 seconds", 30);
    tracker.onChat("Game> Order #5 completed. +20 seconds", 30);
    tick(30);
    assertTrue(
        eventsOf(TrackerEvent.Type.NUMBER_FIXED).isEmpty(),
        eventsOf(TrackerEvent.Type.NUMBER_FIXED).toString());
  }

  @Test
  void aTagAloneMakesNoSeat() {
    tracker.update(
        3,
        List.of(new Indicator(7, IndicatorKind.ORDER_TAG, 1.5, -57.38, 2.5, true, 4)),
        bar,
        false);
    assertTrue(tracker.snapshot().customers().isEmpty());
    assertTrue(events.isEmpty());
  }

  @Test
  void roundEndHidesEverything() {
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    world.add(s);
    s.alertShown = true;
    tick(1);
    assertTrue(tracker.snapshot().active());
    tracker.onChat("Service is over!", 2);
    tick(2);
    assertFalse(tracker.snapshot().active());
    assertTrue(tracker.snapshot().customers().isEmpty());
    assertTrue(tracker.inRestaurantRush(), "customers are still seated after the round");
    tracker.leaveWorld();
    assertFalse(tracker.inRestaurantRush());
  }

  @Test
  void listRowsAreMostUrgentFirst() {
    SeatEntities a = new SeatEntities(100, -26.34, -15.5);
    SeatEntities b = new SeatEntities(200, -13.5, -21.38);
    world.add(a);
    world.add(b);
    a.alertShown = true;
    tick(1);
    b.alertShown = true;
    tick(20);
    List<Labels.Row> rows =
        Labels.rows(tracker.snapshot(), 25, true, UrgencyColours.DEFAULT, Labels.Highlight.NONE);
    assertEquals(List.of("6s", "25s"), rows.stream().map(Labels.Row::time).toList());
    assertEquals(UrgencyColours.DEFAULT.yellow(), rows.get(0).argb());
  }

  /**
   * The order's timer starts at the speech bubble: the card's first drop gives its seconds, and
   * until then the label says the timer is still being measured.
   */
  @Test
  void speechBubbleAnchorsTheCountdown() {
    double r = 1.40; // this fries card runs short of the table's 55 s
    double start = 14 - DrainEstimator.ANCHOR_LEAD; // the bubble is seen at 14
    SeatEntities s = new SeatEntities(100, -19.5, -15.66);
    world.add(s);
    s.alertShown = true;
    tick(10.0);
    s.alertShown = false;
    s.speechShown = true;
    tick(14.0);
    double t = 14 + DrainEstimator.CARD_SHOW_DELAY; // the card shows 2.65 s after the bubble
    bar.add(card(1, (int) Math.round(36 - (t - start) / r)));
    tick(t);
    s.speechShown = false;
    s.moodShown = true;
    boolean settled = false;
    for (t += 0.05; t < 30; t += 0.05) {
      bar.clear();
      bar.add(card(1, (int) Math.round(36 - (t - start) / r)));
      tick(t);
      CustomerView c = only();
      String label = Labels.label(c, t, true);
      if (!c.orderSettled()) {
        assertFalse(settled, "settled, then not at " + t);
        assertEquals("#1 ...", label);
        continue;
      }
      settled = true;
      // A drop is read up to a tick late; at the first drop that is stretched over the track.
      assertEquals(start + 36 * r - t, c.secondsLeft(t), DrainEstimator.SHOW_TOLERANCE, "t " + t);
    }
    assertTrue(settled);
  }
}
