package io.github.gotmemes.restaurantrusher.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Follows every Restaurant Rush customer through the order life cycle, from the seat indicators,
 * the order boss bar and chat. Pure Java: the game layer feeds it once per client tick, and the
 * replay tests feed it from packet recordings.
 *
 * <p>How the game shows a customer (verified on 14 recordings). The indicators were {@code rr:}
 * item models until Mineplex's December 2026 update and are {@code text_display} glyphs since
 * ({@link IndicatorKind}); the life cycle is the same:
 *
 * <ol>
 *   <li>The customer sits; indicator entities appear over the seat. The alert shows: the order must
 *       be taken within exactly 30.00 s, or the customer leaves (a failed order, with no chat
 *       message).
 *   <li>A chef takes the order: the alert hides and the bubble shows in the same tick. The order's
 *       card timer starts then (172 of 173 cards, ±0.05 s), so this time anchors the card's {@link
 *       DrainEstimator}.
 *   <li>2.6–3.2 s later the bubble hides and the mood icon shows (one entity, its model or glyph
 *       swapped as the order ages), and with it the order tag under it ({@link
 *       IndicatorKind#ORDER_TAG}, {@code #N} in tag glyphs). The tag is the seat's number. At the
 *       same moment a new card {@code #N} appears on the order bar; when no tag is read, the seat
 *       whose mood just showed takes the new card's number (order numbers count orders placed), or
 *       else the next number.
 *   <li>Served: a {@code +Ns} text shows and chat says {@code Order #N completed}; or the card runs
 *       out and chat says {@code Order #N expired}. The indicators are removed shortly after.
 * </ol>
 */
public final class CustomerTracker {

  /** Time to take an order before the customer leaves (4 of 4 cases, exactly 30.00 s). */
  public static final double TAKE_LIMIT_SECONDS = 30.0;

  /** Indicators of one seat share x, z; the closest two seats on Diner are 0.84 blocks apart. */
  static final double SEAT_RADIUS = 0.3;

  /** How long a new card and a new mood icon wait for each other (they arrive ~10 ms apart). */
  static final double MATCH_WINDOW = 1.0;

  /** How long a completion chat waits for its {@code +Ns} text before trusting the number. */
  static final double CHAT_GRACE = 0.5;

  /** A card unseen this long is forgotten (the bar briefly disappears when 1–5 is pressed). */
  static final double DRAIN_FORGET = 3.0;

  /** Timed px a card must have drained before it teaches {@link DishTimers} its timer. */
  static final int LEARN_MIN_PX = 6;

  private static final Pattern COMPLETED = Pattern.compile("Order #(\\d+) completed");
  private static final Pattern EXPIRED = Pattern.compile("Order #(\\d+) expired");

  /**
   * Only in the round-start banner. Not "Game - Restaurant Rush": the end-of-round summary repeats
   * that line.
   */
  private static final String ROUND_START = "Take orders, cook food, and serve customers";

  private static final String[] ROUND_END = {"Service is over!", "cashed out early"};

  private final DishTimers timers;
  private Runnable onLearned = () -> {};

  private final List<Seat> seats = new ArrayList<>();

  /** Ended seats kept briefly so a late completion chat can still correct their number. */
  private final List<Seat> recent = new ArrayList<>();

  private final Map<Integer, Seat> byEntity = new HashMap<>();
  private final Map<Integer, CardDrain> drains = new HashMap<>();
  private final Map<Integer, OrderCard> cardsByNumber = new HashMap<>();
  private final Set<Integer> seenCards = new HashSet<>();
  private final Map<Integer, Double> unclaimedCards = new LinkedHashMap<>();
  private final List<PendingChat> pendingCompleted = new ArrayList<>();
  private Consumer<TrackerEvent> listener = e -> {};
  private int maxNumber;
  private int nextSeatId = 1;

  /**
   * The round's stage, from its chat line; a new card's default timer is scaled by its patience.
   */
  private Stage stage = Stage.NORMAL;

  private double patience = Stage.NORMAL.patience;

  /**
   * When the patience last changed, and what it was before. An order keeps the patience it had at
   * its speech bubble: the 14 Dec Food Fight cards whose bubble came before the line drained at the
   * old speed, even when the card showed after it, and those after it at 40%.
   */
  private double patienceChangedAt = Double.NEGATIVE_INFINITY;

  private double patienceBefore = Stage.NORMAL.patience;

  /** False until the first update after a reset: what is seen then was already under way. */
  private boolean warm;

  private boolean roundStarted;

  /** Set by the end-of-round chat; a new banner, a new order bar or a world change clears it. */
  private boolean roundOver;

  private boolean barWasPresent;
  private volatile TrackerSnapshot snapshot = TrackerSnapshot.EMPTY;

  public CustomerTracker() {
    this(new DishTimers());
  }

  /** A tracker whose cards start from, and teach, {@code timers}. */
  public CustomerTracker(DishTimers timers) {
    this.timers = timers;
  }

  public DishTimers dishTimers() {
    return timers;
  }

  /** Called after a finished card has taught {@link #dishTimers()} (e.g. to save them). */
  public void setOnLearned(Runnable onLearned) {
    this.onLearned = onLearned != null ? onLearned : () -> {};
  }

  public void setListener(Consumer<TrackerEvent> listener) {
    this.listener = listener != null ? listener : e -> {};
  }

  public TrackerSnapshot snapshot() {
    return snapshot;
  }

  /** The current stage; {@link Stage#NORMAL} until a stage line arrives in this round. */
  public Stage stage() {
    return stage;
  }

  /** Forgets everything (new round, round over, world change). */
  public void reset() {
    seats.clear();
    recent.clear();
    byEntity.clear();
    drains.values().forEach(this::learnFrom);
    drains.clear();
    cardsByNumber.clear();
    seenCards.clear();
    unclaimedCards.clear();
    pendingCompleted.clear();
    maxNumber = 0;
    warm = false;
    stage = Stage.NORMAL;
    patience = Stage.NORMAL.patience;
    patienceChangedAt = Double.NEGATIVE_INFINITY;
    patienceBefore = Stage.NORMAL.patience;
    snapshot = new TrackerSnapshot(snapshot.time(), false, List.of());
  }

  /** Call on leaving the world: also forgets that a round was running. */
  public void leaveWorld() {
    reset();
    roundStarted = false;
    roundOver = false;
    barWasPresent = false;
  }

  /**
   * A round is running, or has ended and its world is still loaded: customers stay seated for a
   * while after the round.
   */
  public boolean inRestaurantRush() {
    return snapshot.active() || roundOver;
  }

  /** A chat line (plain text), in arrival order, between or during ticks. */
  public void onChat(String plain, double now) {
    if (plain == null) {
      return;
    }
    if (plain.contains(ROUND_START)) {
      reset();
      roundStarted = true;
      roundOver = false;
      return;
    }
    for (String end : ROUND_END) {
      if (plain.contains(end)) {
        reset();
        roundStarted = false;
        roundOver = true;
        return;
      }
    }
    Stage announced = Stage.fromChat(plain);
    if (announced != null) {
      if (announced != stage) {
        stage = announced;
        double was = patience;
        patience = announced.patienceFrom(plain);
        // Open cards keep their speed at every stage change, Food Fight included (14 Dec: every
        // open card's next drops came on time), so their anchors and rates stay. Only new orders
        // get the new patience.
        if (patience != was) {
          patienceChangedAt = now;
          patienceBefore = was;
        }
        listener.accept(
            new TrackerEvent(
                TrackerEvent.Type.STAGE, now, -1, Double.NaN, Double.NaN, stage.name()));
      }
      return;
    }
    Matcher m = COMPLETED.matcher(plain);
    if (m.find()) {
      pendingCompleted.add(new PendingChat(Integer.parseInt(m.group(1)), now));
      return;
    }
    m = EXPIRED.matcher(plain);
    if (m.find()) {
      int n = Integer.parseInt(m.group(1));
      for (Seat s : seats) {
        if (!s.ended && s.number == n) {
          s.end(Phase.EXPIRED, now);
          emit(TrackerEvent.Type.EXPIRED, now, n, s, "");
        }
      }
    }
  }

  /**
   * Advances every seat by one client tick and publishes a new {@link #snapshot()}.
   *
   * @param now the tracker's clock, in seconds
   * @param indicators every seat-indicator entity currently loaded (shown or hidden)
   * @param cards the order bar's cards, empty if there is no bar
   * @param barPresent whether an order bar is up
   */
  public void update(
      double now, List<Indicator> indicators, List<OrderCard> cards, boolean barPresent) {
    attach(now, indicators);
    for (Seat s : seats) {
      if (!s.ended) {
        step(s, now);
        applyTag(s, now);
      }
    }
    readCards(now, cards);
    assignNumbers(now);
    anchorCards();
    resolveCompletions(now);
    recent.removeIf(s -> now - s.endedAt > 2 * MATCH_WINDOW);
    warm = true;
    if (barPresent && !barWasPresent) {
      roundOver = false;
    }
    barWasPresent = barPresent;
    // Seats count too: Mineplex may change worlds after the round banner, which clears
    // roundStarted, and the first customers sit a few seconds before the first card. But only seats
    // that are clearly Restaurant Rush's: a lone glyph could be any game's.
    boolean active = !roundOver && (roundStarted || barPresent || anyRestaurantRushSeat());
    snapshot = buildSnapshot(now, active);
  }

  // --- seats ---------------------------------------------------------------------------------

  private void attach(double now, List<Indicator> indicators) {
    Set<Integer> present = new HashSet<>();
    for (Seat s : seats) {
      s.clearTick();
    }
    // Item indicators first: they define seats, and the served text only joins an existing one.
    for (int pass = 0; pass < 2; pass++) {
      for (Indicator ind : indicators) {
        if (ind.kind().definesSeat() != (pass == 0)) {
          continue;
        }
        Seat s = byEntity.get(ind.entityId());
        if (s == null) {
          s = nearestOpenSeat(ind.x(), ind.z());
          if (s == null) {
            if (!ind.kind().definesSeat()) {
              continue;
            }
            s = new Seat(nextSeatId++, ind, now, !warm);
            seats.add(s);
          }
          byEntity.put(ind.entityId(), s);
          s.ids.add(ind.entityId());
        }
        present.add(ind.entityId());
        s.see(ind);
      }
    }
    for (Iterator<Seat> it = seats.iterator(); it.hasNext(); ) {
      Seat s = it.next();
      s.ids.removeIf(id -> {
        if (present.contains(id)) {
          return false;
        }
        byEntity.remove(id);
        return true;
      });
      if (s.ids.isEmpty()) {
        it.remove();
        removed(s, now);
      }
    }
  }

  private boolean anyRestaurantRushSeat() {
    for (Seat s : seats) {
      if (!s.ended && s.restaurantRush) {
        return true;
      }
    }
    return false;
  }

  private Seat nearestOpenSeat(double x, double z) {
    Seat best = null;
    double bestD = SEAT_RADIUS * SEAT_RADIUS;
    for (Seat s : seats) {
      if (s.ended) {
        continue;
      }
      double dx = s.x - x;
      double dz = s.z - z;
      double d = dx * dx + dz * dz;
      if (d <= bestD) {
        bestD = d;
        best = s;
      }
    }
    return best;
  }

  /** The seat's indicators are gone: the customer has left the seat. */
  private void removed(Seat s, double now) {
    if (!s.ended) {
      if (s.phase == Phase.WAITING) {
        double t = Double.isNaN(s.alertHiddenAt) ? now : s.alertHiddenAt;
        s.end(Phase.LEFT, t);
        emit(TrackerEvent.Type.LEFT_UNTAKEN, t, -1, s, "");
      } else {
        s.end(s.phase, now);
      }
    }
    recent.add(s);
  }

  private void step(Seat s, double now) {
    if (s.servedShown) {
      served(s, now);
    } else if (s.moodShown != null) {
      s.mood = s.moodShown;
      if (s.phase != Phase.ORDERED) {
        s.phase = Phase.ORDERED;
        s.orderedAt = now;
        // Ordered before we were watching: its card is not new, so card timing can't number it.
        // Its tag can (applyTag).
        s.awaitingNumber = !(s.coldStart && s.createdAt == now);
      }
    } else if (s.speechShown) {
      if (s.phase == Phase.SEATED || s.phase == Phase.WAITING) {
        s.phase = Phase.ORDERING;
        // A bubble already up when the seat was first seen started earlier.
        s.speechAt = s.createdAt == now ? Double.NaN : now;
      }
    } else if (s.alertShown) {
      if (s.phase == Phase.SEATED) {
        s.phase = Phase.WAITING;
        s.alertAt = s.coldStart && s.createdAt == now ? Double.NaN : now;
      }
      s.alertHiddenAt = Double.NaN;
    } else if (s.phase == Phase.WAITING && Double.isNaN(s.alertHiddenAt)) {
      s.alertHiddenAt = now;
    }
  }

  /**
   * An ordered seat whose tag has been read takes the tag's number, which overrides one it got from
   * card timing (or the counter) before the tag was read. Cold-started seats get theirs this way.
   */
  private void applyTag(Seat s, double now) {
    if (s.phase != Phase.ORDERED || s.tagNumber < 0) {
      return;
    }
    s.awaitingNumber = false;
    if (s.number == s.tagNumber) {
      return;
    }
    if (s.number < 0) {
      if (s.coldStart && s.orderedAt == s.createdAt) {
        // Ordered before we were watching: no ORDER_ASSIGNED, since the mood didn't show now.
        s.number = s.tagNumber;
        maxNumber = Math.max(maxNumber, s.number);
      } else {
        give(s, s.tagNumber, "tag");
      }
      return;
    }
    emit(TrackerEvent.Type.NUMBER_FIXED, now, s.tagNumber, s, "tag, was #" + s.number);
    s.number = s.tagNumber;
    maxNumber = Math.max(maxNumber, s.number);
  }

  private void served(Seat s, double now) {
    if (s.ended) {
      return;
    }
    s.servedByText = s.servedShown;
    s.end(Phase.SERVED, now);
    emit(TrackerEvent.Type.SERVED, now, s.number, s, s.servedByText ? "text" : "chat");
  }

  // --- order bar -----------------------------------------------------------------------------

  private void readCards(double now, List<OrderCard> cards) {
    cardsByNumber.clear();
    for (OrderCard c : cards) {
      if (c.number() < 0) {
        continue;
      }
      cardsByNumber.put(c.number(), c);
      drains
          .computeIfAbsent(c.number(), n -> new CardDrain(c, patienceFor(c, now), timers))
          .estimator
          .observe(now, c.fillPx());
      if (seenCards.add(c.number())) {
        if (warm) {
          unclaimedCards.put(c.number(), now);
        } else {
          maxNumber = Math.max(maxNumber, c.number());
        }
      }
    }
    drains
        .values()
        .removeIf(d -> {
          if (now - d.estimator.lastSeenAt() <= DRAIN_FORGET) {
            return false;
          }
          learnFrom(d);
          return true;
        });
  }

  /**
   * The patience a card's timer was set with: the one at its speech bubble, which came a fixed
   * delay before the card shows. A card that shows just after a patience change was ordered before
   * it.
   */
  private double patienceFor(OrderCard card, double now) {
    double bubbleAt = now - DrainEstimator.cardShowDelay(DrainEstimator.trackOf(card));
    return bubbleAt < patienceChangedAt ? patienceBefore : patience;
  }

  /**
   * Tells each numbered seat's card when its timer started. The estimator drops the anchor if the
   * card's drops don't fit it (a seat matched to the wrong card).
   */
  private void anchorCards() {
    for (Seat s : seats) {
      if (s.ended || s.number < 0) {
        continue;
      }
      CardDrain d = drains.get(s.number);
      if (d != null) {
        d.estimator.setStart(s.speechAt);
      }
    }
  }

  /**
   * A card has left the bar (served, expired, or the round ended): if it drained long enough at
   * normal patience, its rate teaches its dishes' timers: the anchored rate (exact from the first
   * drop), else the whole-life rate if it spans {@link #LEARN_MIN_PX}.
   */
  private void learnFrom(CardDrain d) {
    if (d.patience != Stage.NORMAL.patience) {
      return;
    }
    double rate = d.estimator.anchoredRate();
    if (Double.isNaN(rate)) {
      if (d.estimator.measuredPx() < LEARN_MIN_PX) {
        return;
      }
      rate = d.estimator.measuredRate();
    }
    if (timers.learn(d.dishes, rate * d.track)) {
      onLearned.run();
    }
  }

  /** Pairs seats whose mood just showed with cards that just appeared, lowest number first. */
  private void assignNumbers(double now) {
    List<Seat> awaiting = new ArrayList<>();
    for (Seat s : seats) {
      if (s.awaitingNumber) {
        awaiting.add(s);
      } else if (!s.ended && s.number >= 0) {
        unclaimedCards.remove(s.number); // a seat already holds it
      }
    }
    awaiting.sort(Comparator.comparingDouble((Seat s) -> s.orderedAt).thenComparingInt(s -> s.id));
    List<Integer> fresh = new ArrayList<>(unclaimedCards.keySet());
    fresh.sort(null);
    int pairs = Math.min(awaiting.size(), fresh.size());
    for (int i = 0; i < pairs; i++) {
      Seat s = awaiting.get(i);
      int n = fresh.get(i);
      unclaimedCards.remove(n);
      give(s, n, "card");
    }
    for (int i = pairs; i < awaiting.size(); i++) {
      Seat s = awaiting.get(i);
      if (now - s.orderedAt > MATCH_WINDOW) {
        give(s, maxNumber + 1, "counter");
      }
    }
    unclaimedCards
        .entrySet()
        .removeIf(e -> {
          if (now - e.getValue() > MATCH_WINDOW) {
            maxNumber = Math.max(maxNumber, e.getKey());
            return true;
          }
          return false;
        });
  }

  private void give(Seat s, int n, String how) {
    s.number = n;
    s.awaitingNumber = false;
    maxNumber = Math.max(maxNumber, n);
    emit(TrackerEvent.Type.ORDER_ASSIGNED, s.orderedAt, n, s, how);
  }

  // --- chat ----------------------------------------------------------------------------------

  /**
   * {@code Order #N completed} names the seat whose tag reads N. Without such a seat, it names the
   * seat whose {@code +Ns} text showed with it (the chat and the text arrive in the same server
   * tick, but possibly different client ticks). Either way, if no text turns up within {@link
   * #CHAT_GRACE}, the seat that holds number N is served.
   */
  private void resolveCompletions(double now) {
    for (Iterator<PendingChat> it = pendingCompleted.iterator(); it.hasNext(); ) {
      PendingChat chat = it.next();
      Seat tagged = taggedSeat(chat.number);
      if (tagged != null) {
        if (tagged.ended) {
          tagged.chatMatched = tagged.phase == Phase.SERVED;
          it.remove();
        } else if (now - chat.time >= CHAT_GRACE) {
          served(tagged, chat.time);
          tagged.chatMatched = true;
          it.remove();
        }
        continue;
      }
      Seat best = null;
      double bestDt = MATCH_WINDOW;
      for (List<Seat> list : List.of(seats, recent)) {
        for (Seat s : list) {
          // A tagged seat's number is known; only its own chat (above) may match it.
          if (s.phase == Phase.SERVED && s.servedByText && !s.chatMatched && s.tagNumber < 0) {
            double dt = Math.abs(s.endedAt - chat.time);
            if (dt <= bestDt) {
              bestDt = dt;
              best = s;
            }
          }
        }
      }
      if (best != null) {
        if (best.number != chat.number) {
          emit(TrackerEvent.Type.NUMBER_FIXED, chat.time, chat.number, best, "was #" + best.number);
          best.number = chat.number;
        }
        best.chatMatched = true;
        it.remove();
      } else if (now - chat.time >= CHAT_GRACE) {
        for (Seat s : seats) {
          if (!s.ended && s.number == chat.number) {
            served(s, chat.time);
            s.chatMatched = true;
          }
        }
        it.remove();
      }
    }
  }

  /** The seat (seated or just ended) whose order tag reads {@code n}, or {@code null}. */
  private Seat taggedSeat(int n) {
    for (List<Seat> list : List.of(seats, recent)) {
      for (Seat s : list) {
        if (s.tagNumber == n) {
          return s;
        }
      }
    }
    return null;
  }

  // --- output --------------------------------------------------------------------------------

  private TrackerSnapshot buildSnapshot(double now, boolean active) {
    List<CustomerView> views = new ArrayList<>();
    if (active) {
      for (Seat s : seats) {
        if (s.ended) {
          continue;
        }
        Phase shown = s.shownPhase();
        if (shown == null) {
          continue;
        }
        OrderCard card = s.number >= 0 ? cardsByNumber.get(s.number) : null;
        CardDrain cd = s.number >= 0 ? drains.get(s.number) : null;
        DrainEstimator drain = cd != null ? cd.estimator : null;
        boolean ordered = shown == Phase.ORDERED;
        views.add(
            new CustomerView(
                s.id,
                s.x,
                s.y,
                s.z,
                shown,
                ordered ? s.number : -1,
                card != null ? card.dishes() : List.of(),
                s.alertAt,
                now,
                ordered && drain != null ? drain.secondsLeft(now) : Double.NaN,
                ordered && drain != null ? drain.lowerBound() : 0,
                ordered && drain != null && drain.settled(),
                card != null ? Urgency.fromCardColour(card.fillColour()) : null,
                s.mood,
                card != null ? card.fraction() : Double.NaN));
      }
    }
    return new TrackerSnapshot(now, active, views);
  }

  private void emit(TrackerEvent.Type type, double time, int number, Seat s, String detail) {
    listener.accept(new TrackerEvent(type, time, number, s.x, s.z, detail));
  }

  private record PendingChat(int number, double time) {}

  /** One card's drain, with what it needs to teach {@link DishTimers} when it leaves the bar. */
  private static final class CardDrain {
    final DrainEstimator estimator;
    final List<Dish> dishes;
    final int track;

    /** The patience at the card's speech bubble, which its timer keeps. */
    final double patience;

    CardDrain(OrderCard card, double patience, DishTimers timers) {
      this.dishes = card.dishes();
      this.track = DrainEstimator.trackOf(card);
      this.patience = patience;
      this.estimator = DrainEstimator.forCard(card, timers.fullSeconds(dishes) * patience);
    }
  }

  /** One seated customer; indicators are grouped by seat position. */
  private static final class Seat {
    final int id;
    final double x;
    final double y;
    final double z;
    final double createdAt;
    final boolean coldStart;
    final Set<Integer> ids = new HashSet<>();

    Phase phase = Phase.SEATED;
    double alertAt = Double.NaN;
    double alertHiddenAt = Double.NaN;
    double orderedAt = Double.NaN;

    /** When the speech bubble showed (the order was taken); NaN if not seen. */
    double speechAt = Double.NaN;

    double endedAt = Double.NaN;
    int number = -1;

    /** What the order tag reads, once its text has been seen (shown or not); -1 before. */
    int tagNumber = -1;

    boolean awaitingNumber;
    boolean ended;
    boolean servedByText;
    boolean chatMatched;

    /**
     * One of its indicators was unmistakably Restaurant Rush's ({@link Indicator#restaurantRush}).
     */
    boolean restaurantRush;

    IndicatorKind mood;

    // This tick's shown flags.
    boolean alertShown;
    boolean speechShown;
    IndicatorKind moodShown;
    boolean servedShown;

    Seat(int id, Indicator first, double now, boolean coldStart) {
      this.id = id;
      this.x = first.x();
      this.y = first.y();
      this.z = first.z();
      this.createdAt = now;
      this.coldStart = coldStart;
    }

    void clearTick() {
      alertShown = false;
      speechShown = false;
      moodShown = null;
      servedShown = false;
    }

    void see(Indicator ind) {
      if (ind.restaurantRush()) {
        restaurantRush = true;
      }
      // The tag's text is set while it is still hidden, and kept after it hides on a serve.
      if (ind.kind() == IndicatorKind.ORDER_TAG && ind.number() >= 0) {
        tagNumber = ind.number();
      }
      if (!ind.shown()) {
        return;
      }
      switch (ind.kind()) {
        case ALERT -> alertShown = true;
        case SPEECH -> speechShown = true;
        case MOOD_HAPPY, MOOD_NEUTRAL, MOOD_ANGRY -> moodShown = ind.kind();
        case SERVED_TEXT -> servedShown = true;
        case ORDER_TAG -> {}
      }
    }

    void end(Phase how, double time) {
      phase = how;
      ended = true;
      endedAt = time;
      awaitingNumber = false;
    }

    /**
     * The phase to draw, or {@code null} while nothing is shown (e.g. between alert and bubble).
     */
    Phase shownPhase() {
      if (moodShown != null && phase == Phase.ORDERED) {
        return Phase.ORDERED;
      }
      if (speechShown && phase == Phase.ORDERING) {
        return Phase.ORDERING;
      }
      if (alertShown && phase == Phase.WAITING) {
        return Phase.WAITING;
      }
      return null;
    }
  }
}
