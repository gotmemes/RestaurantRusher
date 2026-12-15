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
    assertEquals(Urgency.GREEN.cardRgb, c.fillColour());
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
    assertEquals(Urgency.YELLOW.cardRgb, eight.fillColour());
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

  /**
   * A Boardwalk Pizza card built from its glyphs (the 30 Nov 2026 pack): 3 dishes, a 106 px track,
   * gelato and pizza glyphs. Plain text, so track and fill are told apart by structure.
   */
  @Test
  void threeDishPizzaCard() {
    String text =
        CodePoints.of(
            0xE013, // card with 3 dishes
            0xE01D, 0xF080, 0xE01C, 0xF080, 0xE01A, 0xF080, 0xE018, // track 64 + 32 + 8 + 2
            ' ', 0xE01C, 0xF080, 0xE018, // fill 32 + 2
            0xE021, 0xE027, 0xE024, // #52
            0xE0F3, 0xE09D, 0xE09B); // vanilla gelato, pepperoni+mushroom+onion, pepperoni+onion
    List<OrderCard> cards = OrderBarParser.parse(text);
    assertEquals(1, cards.size());
    OrderCard c = cards.get(0);
    assertEquals(52, c.number());
    assertEquals(
        List.of(
            Dish.VANILLA_GELATO, Dish.PIZZA_PEPPERONI_MUSHROOM_ONION, Dish.PIZZA_PEPPERONI_ONION),
        c.dishes());
    assertEquals(106, c.trackPx());
    assertEquals(34, c.fillPx());
    assertEquals(80 + 128 + 115, c.defaultFullSeconds(), 1e-9);
  }

  @Test
  void everyPizzaAndGelatoGlyphIsADish() {
    for (int cp = 0xE097; cp <= 0xE09D; cp++) {
      assertTrue(Dish.fromGlyph(cp).name().startsWith("PIZZA_"), Integer.toHexString(cp));
    }
    for (int cp = 0xE0F3; cp <= 0xE0F5; cp++) {
      assertTrue(Dish.fromGlyph(cp).name().endsWith("_GELATO"), Integer.toHexString(cp));
    }
    // Pizza ingredient icons are not dishes.
    assertEquals(null, Dish.fromGlyph(0xE09E));
  }

  /** The card-start glyph's dish count: {@code E011}–{@code E013} = 1–3. */
  private static void assertDishCount(int expected, OrderCard c) {
    assertEquals(expected, c.dishes().size(), "#" + c.number() + " " + c.dishes());
    assertEquals(expected, (c.trackPx() + 1) / 35, "#" + c.number() + " track " + c.trackPx());
  }

  @Test
  void decemberExpandedCardHasOneDish() throws Exception {
    // 153635 at 34.74: #1 christmas pudding, expanded with its four ingredient slots.
    List<OrderCard> cards = parse("dec-153635-34.74.json");
    assertEquals(1, cards.size());
    OrderCard c = cards.get(0);
    assertEquals(1, c.number());
    assertEquals(List.of(Dish.CHRISTMAS_PUDDING), c.dishes());
    assertEquals(36, c.trackPx());
    assertEquals(35, c.fillPx());
    assertEquals(Urgency.GREEN.cardRgb, c.fillColour());
  }

  @Test
  void decemberTwoDishCardSkipsIngredients() throws Exception {
    // 153635 at 457.58: #21 pudding (4 slots) then roast potatoes (1 slot, its potato).
    List<OrderCard> cards = parse("dec-153635-457.58.json");
    assertEquals(1, cards.size());
    OrderCard c = cards.get(0);
    assertEquals(21, c.number());
    assertEquals(List.of(Dish.CHRISTMAS_PUDDING, Dish.ROAST_POTATOES), c.dishes());
    assertEquals(71, c.trackPx());
    assertEquals(69, c.fillPx());
    assertDishCount(2, c);
  }

  @Test
  void decemberCardsWithEmptySlots() throws Exception {
    // 161741 at 0.41: #21 pudding, #22 gingerbread man (a slot with only a status glyph), #23
    // hot chocolate.
    List<OrderCard> cards = parse("dec-161741-0.41.json");
    assertEquals(List.of(21, 22, 23), cards.stream().map(OrderCard::number).toList());
    assertEquals(List.of(Dish.CHRISTMAS_PUDDING), cards.get(0).dishes());
    assertEquals(List.of(Dish.GINGERBREAD_MAN), cards.get(1).dishes());
    assertEquals(List.of(Dish.HOT_CHOCOLATE), cards.get(2).dishes());
    for (OrderCard c : cards) {
      assertDishCount(1, c);
    }
  }

  /** An ingredient glyph that is another map's dish never counts, in a slot or past the count. */
  @Test
  void ingredientThatLooksLikeADishIsIgnored() {
    int slot = 0xE01E;
    int highlighted = 0xE1F7;
    int fries = Dish.FRIES.glyph;
    // One dish card: pudding, then slots holding "fries" glyphs, then a stray "fries".
    String bar =
        CodePoints.of(
            0xE011,
            0xE021,
            0xE023,
            Dish.CHRISTMAS_PUDDING.glyph,
            slot,
            fries,
            0xE1FA,
            highlighted,
            fries,
            0xF082,
            0xE1FB,
            fries);
    List<OrderCard> cards = OrderBarParser.parse(bar);
    assertEquals(List.of(Dish.CHRISTMAS_PUDDING), cards.get(0).dishes());
  }
}
