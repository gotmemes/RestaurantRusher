package io.github.gotmemes.restaurantrusher.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Decides when the urgency sound plays: when a customer turns red, coming from green or yellow.
 * That is a waiting customer reaching 4.5 s left to take the order, or an order card reaching 15 %;
 * a customer can do both, once each. A seat seen for the first time never fires, so joining (or
 * switching the sound on) mid-round with customers already red stays silent.
 */
public final class UrgencyAlarm {

  /** Each seat's urgency at the last update ({@code null} = neutral). */
  private final Map<Integer, Urgency> last = new HashMap<>();

  /**
   * Records every customer's urgency at {@code now} and returns those who turned red since the last
   * call (empty: no sound); seats no longer listed are forgotten.
   */
  public List<CustomerView> update(List<CustomerView> customers, double now) {
    List<CustomerView> fire = new ArrayList<>();
    Set<Integer> seen = new HashSet<>();
    for (CustomerView c : customers) {
      Urgency u = c.urgency(now);
      boolean known = last.containsKey(c.seatId());
      Urgency before = last.put(c.seatId(), u);
      seen.add(c.seatId());
      if (known && u == Urgency.RED && (before == Urgency.GREEN || before == Urgency.YELLOW)) {
        fire.add(c);
      }
    }
    last.keySet().retainAll(seen);
    return fire;
  }

  /** Forgets every seat (the round is over, or the sound is off). */
  public void reset() {
    last.clear();
  }
}
