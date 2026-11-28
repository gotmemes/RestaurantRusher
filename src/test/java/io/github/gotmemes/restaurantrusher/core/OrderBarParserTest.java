package io.github.gotmemes.restaurantrusher.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gotmemes.restaurantrusher.CodePoints;
import io.github.gotmemes.restaurantrusher.JsonComponents;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Raw order-bar names from the recordings ({@code rr-data/bossbar-examples.txt}, the three that
 * were not cut at 1,500 characters), parsed as the live client sees them: with colours.
 */
class OrderBarParserTest {

  private static List<OrderCard> parse(String resource) throws Exception {
    JsonComponents.Flat flat = JsonComponents.resource("/bossbar/" + resource);
    assertTrue(flat.hudLeft(), "the order bar uses font rr:hud_left");
    return OrderBarParser.parse(flat.codePoints(), flat.colours());
  }

  @Test
  void oneCard() throws Exception {
    // 215709 at 28.23: #1 onion rings, track 36, fill 34, green.
    List<OrderCard> cards = parse("one-card-215709-28.23.json");
    assertEquals(1, cards.size());
    OrderCard c = cards.get(0);
    assertEquals(1, c.number());
    assertEquals(List.of(Dish.ONION_RINGS), c.dishes());
    assertEquals(36, c.trackPx());
    assertEquals(34, c.fillPx());
    assertEquals(Urgency.GREEN.rgb, c.fillColour());
    assertEquals(Urgency.GREEN, Urgency.fromCardColour(c.fillColour()));
  }

  @Test
  void cardAboutToExpireHasNoFill() throws Exception {
    // 221005 at 165.58: #7 fries with only the grey track, then #8 onion rings, yellow.
    List<OrderCard> cards = parse("before-expiry-221005-165.58.json");
    assertEquals(2, cards.size());
    OrderCard seven = cards.get(0);
    assertEquals(7, seven.number());
    assertEquals(List.of(Dish.FRIES), seven.dishes());
    assertEquals(36, seven.trackPx());
    assertEquals(0, seven.fillPx());
    assertEquals(-1, seven.fillColour());
    OrderCard eight = cards.get(1);
    assertEquals(8, eight.number());
    assertEquals(List.of(Dish.ONION_RINGS), eight.dishes());
    assertEquals(36, eight.trackPx());
    assertEquals(16, eight.fillPx());
    assertEquals(Urgency.YELLOW.rgb, eight.fillColour());
  }

  @Test
  void afterExpiryOnlyTheOtherCardIsLeft() throws Exception {
    List<OrderCard> cards = parse("after-expiry-221005-165.99.json");
    assertEquals(1, cards.size());
    assertEquals(8, cards.get(0).number());
    assertEquals(16, cards.get(0).fillPx());
  }

  @Test
  void plainTextWithoutColoursGivesTheSameWidths() throws Exception {
    // The recordings' plain text has no colours; runs are split by structure alone.
    JsonComponents.Flat flat = JsonComponents.resource("/bossbar/before-expiry-221005-165.58.json");
    String plain = new String(flat.codePoints(), 0, flat.codePoints().length);
    List<OrderCard> cards = OrderBarParser.parse(plain);
    assertEquals(2, cards.size());
    assertEquals(7, cards.get(0).number());
    assertEquals(0, cards.get(0).fillPx());
    assertEquals(8, cards.get(1).number());
    assertEquals(36, cards.get(1).trackPx());
    assertEquals(16, cards.get(1).fillPx());
    assertEquals(-1, cards.get(1).fillColour());
  }

  @Test
  void twoDishCardAndThreeDigitNumber() {
    // E012 = 2-dish card; track 64+4+2+1 = 71; fill 32+8 = 40; #123; burger+lettuce and fries.
    String card =
        CodePoints.of(
            0xF003, 0xE012, 0xF085, 0xE01D, 0xF080, 0xE019, 0xF080, 0xE018, 0xF080, 0xE017, 0xF086,
            0xE01C, 0xF080, 0xE01A, 0xF085, 0xE021, 0xE023, 0xE024, 0xE025, 0xF083, 0xE041, 0xF084,
            0xE048, 0xF003, 0xF002);
    List<OrderCard> cards = OrderBarParser.parse(card);
    assertEquals(1, cards.size());
    OrderCard c = cards.get(0);
    assertEquals(123, c.number());
    assertEquals(71, c.trackPx());
    assertEquals(40, c.fillPx());
    assertEquals(List.of(Dish.BURGER_LETTUCE, Dish.FRIES), c.dishes());
    assertEquals(84 + 55, c.defaultFullSeconds(), 1e-9);
  }

  @Test
  void textWithoutCardsGivesNothing() {
    assertEquals(List.of(), OrderBarParser.parse("RESTAURANT RUSH - OUT NOW!"));
  }
}
