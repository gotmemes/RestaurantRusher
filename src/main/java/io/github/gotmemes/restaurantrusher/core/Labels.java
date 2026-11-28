package io.github.gotmemes.restaurantrusher.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The text and colour shown for a customer, shared by the arrows and the customer-list HUD. */
public final class Labels {

  /** Neutral colour: ordering, or a time not known yet. */
  private static final int WHITE = 0xFFFFFF;

  private Labels() {}

  /**
   * {@code 23s} (seconds left to take the order), {@code ...} (being taken), or {@code #7 41s}
   * (order number and seconds left on its card). {@code ?} / {@code #?} when not known.
   */
  public static String label(CustomerView c, double now, boolean showOrderSeconds) {
    return switch (c.phase()) {
      case WAITING -> seconds(c.secondsLeft(now), "?");
      case ORDERING -> "...";
      case ORDERED -> {
        String n = orderNumber(c);
        double s = c.secondsLeft(now);
        yield showOrderSeconds && !Double.isNaN(s) ? n + " " + seconds(s, "") : n;
      }
      default -> "";
    };
  }

  /** RGB for the label and arrow. */
  public static int rgb(CustomerView c, double now) {
    Urgency u = c.urgency(now);
    return u != null ? u.rgb : WHITE;
  }

  /** {@code #7}, or {@code #?} while the number is not known. */
  private static String orderNumber(CustomerView c) {
    return c.number() > 0 ? "#" + c.number() : "#?";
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

  /** One line of the customer-list HUD. */
  public record Row(String who, String what, String time, int rgb) {}

  /**
   * Rows for the customer-list HUD, most urgent first: customers waiting to order count down from
   * 30 s and orders from their card, so both sort on seconds left; unknown times go last.
   */
  public static List<Row> rows(TrackerSnapshot snap, double now, boolean showOrderSeconds) {
    List<CustomerView> sorted = new ArrayList<>(snap.customers());
    sorted.sort(
        Comparator.comparingDouble(
                (CustomerView c) -> {
                  double s = c.secondsLeft(now);
                  return Double.isNaN(s) ? Double.MAX_VALUE : s;
                })
            .thenComparingInt(CustomerView::seatId));
    List<Row> rows = new ArrayList<>(sorted.size());
    for (CustomerView c : sorted) {
      int rgb = rgb(c, now);
      switch (c.phase()) {
        case WAITING ->
            rows.add(new Row("new", "waiting to order", seconds(c.secondsLeft(now), "?"), rgb));
        case ORDERING -> rows.add(new Row("new", "ordering", "...", rgb));
        case ORDERED ->
            rows.add(
                new Row(
                    orderNumber(c),
                    c.dishes().isEmpty() ? "order" : dishes(c.dishes()),
                    showOrderSeconds ? seconds(c.secondsLeft(now), "") : "",
                    rgb));
        default -> {}
      }
    }
    return rows;
  }
}
