package io.github.gotmemes.restaurantrusher.core;

import java.util.ArrayList;
import java.util.List;

/** The text and colour shown for a customer, shared by the arrows and the customer-list HUD. */
public final class Labels {

  /** Neutral colour (opaque white, ARGB): a time not known yet. */
  private static final int WHITE = 0xFFFFFFFF;

  private Labels() {}

  /** One customer drawn in their own colour, whatever their urgency. */
  public record Highlight(int seatId, int argb) {
    public static final Highlight NONE = new Highlight(-1, 0);
  }

  /**
   * {@code 23s} (seconds left to take the order), {@code ...} (being taken), or {@code #7 41s}
   * (order number and seconds left on its card; {@code #7 ...} until the card's first drop has
   * measured its timer). {@code ?} / {@code #?} when not known.
   */
  public static String label(CustomerView c, double now, boolean showOrderSeconds) {
    return switch (c.phase()) {
      case WAITING -> seconds(c.secondsLeft(now), "?");
      case ORDERING -> "...";
      case ORDERED -> {
        String n = orderNumber(c);
        String s = orderSeconds(c, now);
        yield showOrderSeconds && !s.isEmpty() ? n + " " + s : n;
      }
      default -> "";
    };
  }

  /**
   * ARGB for the label, arrow and list row: {@code highlight}'s if it is on this customer, else the
   * ordering or urgency colour from {@code colours}, else white.
   */
  public static int argb(CustomerView c, double now, UrgencyColours colours, Highlight highlight) {
    if (c.seatId() == highlight.seatId()) {
      return highlight.argb();
    }
    if (c.phase() == Phase.ORDERING) {
      return colours.ordering();
    }
    Urgency u = c.urgency(now);
    return u != null ? colours.of(u) : WHITE;
  }

  /** {@code #7}, or {@code #?} while the number is not known. */
  private static String orderNumber(CustomerView c) {
    return c.number() > 0 ? "#" + c.number() : "#?";
  }

  /** The card's seconds left, {@code ...} while its timer is still being measured, or empty. */
  private static String orderSeconds(CustomerView c, double now) {
    double s = c.secondsLeft(now);
    if (Double.isNaN(s)) {
      return "";
    }
    return c.orderSettled() ? seconds(s, "") : "...";
  }

  /** Whole seconds, rounded up so "0s" only shows at the very end. */
  private static String seconds(double s, String unknown) {
    if (Double.isNaN(s)) {
      return unknown;
    }
    return (int) Math.ceil(Math.max(0, s) - 1e-9) + "s";
  }

  /** Dishes as {@code burger+lettuce, fries}. */
  private static String dishes(List<Dish> dishes) {
    StringBuilder sb = new StringBuilder();
    for (Dish d : dishes) {
      if (!sb.isEmpty()) {
        sb.append(", ");
      }
      sb.append(d.label);
    }
    return sb.toString();
  }

  /** One line of the customer-list HUD; {@code argb} is its colour. */
  public record Row(String who, String what, String time, int argb) {}

  /**
   * Rows for the customer-list HUD, most urgent first: customers waiting to order count down from
   * 30 s and orders from their card, so both sort on seconds left (a card still being measured on
   * its guess); unknown times go last.
   */
  public static List<Row> rows(
      TrackerSnapshot snap,
      double now,
      boolean showOrderSeconds,
      UrgencyColours colours,
      Highlight highlight) {
    List<CustomerView> sorted = new ArrayList<>(snap.customers());
    sorted.sort(CustomerView.mostUrgentFirst(now));
    List<Row> rows = new ArrayList<>(sorted.size());
    for (CustomerView c : sorted) {
      int rgb = argb(c, now, colours, highlight);
      switch (c.phase()) {
        case WAITING ->
            rows.add(new Row("new", "waiting to order", seconds(c.secondsLeft(now), "?"), rgb));
        case ORDERING -> rows.add(new Row("new", "ordering", "...", rgb));
        case ORDERED ->
            rows.add(
                new Row(
                    orderNumber(c),
                    c.dishes().isEmpty() ? "order" : dishes(c.dishes()),
                    showOrderSeconds ? orderSeconds(c, now) : "",
                    rgb));
        default -> {}
      }
    }
    return rows;
  }
}
