package io.github.gotmemes.restaurantrusher.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gotmemes.restaurantrusher.core.Urgency;
import org.junit.jupiter.api.Test;

/** Which off-screen customers get an arrow for each combination of picked kinds. */
class ArrowFilterTest {

  /** Columns: neutral, green, yellow, red. */
  private static String shown(boolean[] picked, boolean matches) {
    StringBuilder sb = new StringBuilder();
    for (Urgency u : new Urgency[] {null, Urgency.GREEN, Urgency.YELLOW, Urgency.RED}) {
      sb.append(ArrowFilter.of(picked).shows(u, matches, false) ? 'x' : '.');
    }
    return sb.toString();
  }

  @Test
  void eachKindIsPickedOnItsOwn() {
    assertEquals(".x..", shown(new boolean[] {true, false, false, false}, true));
    assertEquals("..x.", shown(new boolean[] {false, true, false, false}, true));
    assertEquals("...x", shown(new boolean[] {false, false, true, false}, true));
    assertEquals("xxxx", shown(new boolean[] {false, false, false, true}, true));
    assertEquals("....", shown(new boolean[] {false, false, false, true}, false));
  }

  @Test
  void newCustomersAreShownAtAnyColour() {
    ArrowFilter onlyNew = ArrowFilter.of(new boolean[] {false, false, false, false, true});
    assertTrue(onlyNew.any());
    assertTrue(onlyNew.shows(Urgency.GREEN, false, true));
    assertFalse(onlyNew.shows(Urgency.GREEN, true, false));
    assertFalse(
        ArrowFilter.of(new boolean[] {false, false, true}).shows(Urgency.GREEN, false, true));
  }

  @Test
  void othersHaveNoMatchingChoice() {
    ArrowFilter onlyNew = ArrowFilter.ofOthers(new boolean[] {false, false, false, true});
    assertTrue(onlyNew.shows(Urgency.GREEN, false, true));
    assertFalse(onlyNew.shows(Urgency.GREEN, true, false));
    assertTrue(ArrowFilter.ofOthers(new boolean[] {true, true, true}).shows(null, false, false));
  }

  @Test
  void kindsCombine() {
    boolean[] redAndMatching = {false, false, true, true};
    assertEquals("...x", shown(redAndMatching, false));
    assertEquals("xxxx", shown(redAndMatching, true));
  }

  @Test
  void neutralNeedsEveryColour() {
    assertEquals("xxxx", shown(new boolean[] {true, true, true, false}, false));
    assertEquals(".xx.", shown(new boolean[] {true, true, false, false}, false));
  }

  @Test
  void missingFlagsAreNotPicked() {
    assertTrue(ArrowFilter.of(new boolean[] {true}).any());
    assertFalse(ArrowFilter.of(new boolean[0]).any());
  }

  @Test
  void olderChoicesKeepTheirMeaning() {
    assertEquals("xxxx", shown(OffScreenArrows.ALWAYS.picked(), false));
    assertEquals("..xx", shown(OffScreenArrows.YELLOW_AND_RED.picked(), true));
    assertEquals("...x", shown(OffScreenArrows.RED_ONLY.picked(), true));
    assertEquals("....", shown(OffScreenArrows.NEVER.picked(), true));
  }
}
