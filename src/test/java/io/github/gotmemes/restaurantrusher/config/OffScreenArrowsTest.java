package io.github.gotmemes.restaurantrusher.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.gotmemes.restaurantrusher.core.Urgency;
import org.junit.jupiter.api.Test;

/** Which off-screen customers get an arrow at each level; neutral (null) only under Always. */
class OffScreenArrowsTest {

  private static String shown(OffScreenArrows level) {
    StringBuilder sb = new StringBuilder();
    for (Urgency u : new Urgency[] {null, Urgency.GREEN, Urgency.YELLOW, Urgency.RED}) {
      sb.append(level.shows(u) ? 'x' : '.');
    }
    return sb.toString();
  }

  @Test
  void eachLevelShowsItsUrgencies() {
    // Columns: neutral, green, yellow, red.
    assertEquals("xxxx", shown(OffScreenArrows.ALWAYS));
    assertEquals("..xx", shown(OffScreenArrows.YELLOW_AND_RED));
    assertEquals("...x", shown(OffScreenArrows.RED_ONLY));
    assertEquals("....", shown(OffScreenArrows.NEVER));
  }
}
