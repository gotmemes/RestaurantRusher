package io.github.gotmemes.restaurantrusher.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Reads the order cards out of the order boss bar's name.
 *
 * <p>The name is one string of {@code rr:hud_left} glyphs (font table in the server pack, verified
 * against the recordings):
 *
 * <ul>
 *   <li>{@code U+E011}–{@code E013} start a card with 1–3 dishes ({@code E014}–{@code E016} are
 *       short versions).
 *   <li>{@code U+E017}–{@code E01D} are timer-bar pieces 1, 2, 4, 8, 16, 32 and 64 px wide, joined
 *       into one run by the -1 px spacer {@code U+F080}. Any other character ends the run. The
 *       first run of a card is the grey track ({@code #CEC6B4}); the second is the coloured fill
 *       (time left). A card with one run has fill 0.
 *   <li>{@code U+E021} ({@code #}) followed by {@code U+E022}–{@code E02B} (digits 0–9) is the
 *       order number.
 *   <li>Dish glyphs are listed in {@link Dish}; everything else (spacers, ingredient slots, the 1–5
 *       expanded card's text) is ignored.
 *   <li>Since Mineplex's December 2026 update every card is expanded: after each dish come its
 *       ingredient slots, each opened by a slot glyph ({@code U+E01E}–{@code E020}, or the
 *       highlighted frame {@code U+E1F7}) and holding an ingredient glyph plus status glyphs
 *       ({@code U+E1F2}–{@code E1FC}), or only status glyphs. A glyph right after a slot glyph is
 *       an ingredient and never counts as a dish, even when it is another map's dish glyph; and a
 *       card never takes more dishes than its start glyph says.
 * </ul>
 *
 * <p>Input is the name flattened to code points with each one's colour (-1 when unknown), so the
 * same parser runs on a live {@code Component} and on the recordings' plain text.
 */
public final class OrderBarParser {

  /** RGB of a card's grey timer track (its first run). */
  public static final int TRACK_COLOUR = 0xCEC6B4;

  private static final int CARD_FIRST = 0xE011;
  private static final int CARD_LAST = 0xE016;
  private static final int BAR_FIRST = 0xE017;
  private static final int BAR_LAST = 0xE01D;
  private static final int JOIN = 0xF080;
  private static final int HASH = 0xE021;
  private static final int DIGIT_0 = 0xE022;
  private static final int DIGIT_9 = 0xE02B;
  private static final int SLOT_FIRST = 0xE01E;
  private static final int SLOT_LAST = 0xE020;
  private static final int SLOT_HIGHLIGHTED = 0xE1F7;
  private static final int SPACER_FIRST = 0xF000;
  private static final int SPACER_LAST = 0xF0FF;

  private OrderBarParser() {}

  /** True if the text holds at least one card-start glyph. */
  public static boolean hasCards(int[] codePoints) {
    for (int cp : codePoints) {
      if (cp >= CARD_FIRST && cp <= CARD_LAST) {
        return true;
      }
    }
    return false;
  }

  /** Convenience for plain text with no colours. */
  public static List<OrderCard> parse(String plain) {
    int[] cps = plain.codePoints().toArray();
    int[] colours = new int[cps.length];
    Arrays.fill(colours, -1);
    return parse(cps, colours);
  }

  /**
   * The cards in the bar, in order. {@code colours[i]} is the RGB of {@code codePoints[i]}, or -1
   * when unknown; with unknown colours, track and fill are told apart by structure alone.
   */
  public static List<OrderCard> parse(int[] codePoints, int[] colours) {
    List<OrderCard> cards = new ArrayList<>();
    CardBuilder card = null;
    for (int i = 0; i < codePoints.length; i++) {
      int cp = codePoints[i];
      int colour = i < colours.length ? colours[i] : -1;
      if (cp >= CARD_FIRST && cp <= CARD_LAST) {
        if (card != null) {
          cards.add(card.build());
        }
        card = new CardBuilder(1 + (cp - CARD_FIRST) % 3);
        continue;
      }
      if (card == null) {
        continue;
      }
      if (cp >= BAR_FIRST && cp <= BAR_LAST) {
        card.barPiece(1 << (cp - BAR_FIRST), colour);
      } else if (cp == JOIN) {
        // Keeps an open run open; outside a run it is just a spacer.
      } else {
        card.endRun();
        if (cp >= SPACER_FIRST && cp <= SPACER_LAST) {
          // Spacers move the pen: they end a number, but don't separate a slot from its ingredient.
          card.readingNumber = false;
          continue;
        }
        boolean inSlot =
            (card.previous >= SLOT_FIRST && card.previous <= SLOT_LAST)
                || card.previous == SLOT_HIGHLIGHTED;
        card.previous = cp;
        if (cp == HASH) {
          card.number = 0;
          card.readingNumber = true;
          continue;
        }
        if (card.readingNumber && cp >= DIGIT_0 && cp <= DIGIT_9) {
          card.number = card.number * 10 + (cp - DIGIT_0);
          card.digits++;
          continue;
        }
        card.readingNumber = false;
        Dish dish = inSlot ? null : Dish.fromGlyph(cp);
        if (dish != null && card.dishes.size() < card.maxDishes) {
          card.dishes.add(dish);
        }
      }
    }
    if (card != null) {
      cards.add(card.build());
    }
    return cards;
  }

  private static final class CardBuilder {
    final List<Dish> dishes = new ArrayList<>();

    /** How many dishes the card's start glyph says it has: {@code E011}–{@code E013} = 1–3. */
    final int maxDishes;

    final List<int[]> runs = new ArrayList<>(); // {px, colour}
    int[] open;
    int number = -1;
    int digits;
    boolean readingNumber;

    /** The last glyph read that is not a bar piece or a spacer, or -1. */
    int previous = -1;

    CardBuilder(int maxDishes) {
      this.maxDishes = maxDishes;
    }

    void barPiece(int px, int colour) {
      // A colour change also starts a new run (track grey → fill colour), when colours are known.
      if (open != null && colour != -1 && open[1] != -1 && colour != open[1]) {
        endRun();
      }
      if (open == null) {
        open = new int[] {0, colour};
        runs.add(open);
      }
      open[0] += px;
    }

    void endRun() {
      open = null;
    }

    OrderCard build() {
      int track = runs.isEmpty() ? 0 : runs.get(0)[0];
      int fill = runs.size() > 1 ? runs.get(1)[0] : 0;
      int fillColour = runs.size() > 1 ? runs.get(1)[1] : -1;
      return new OrderCard(digits > 0 ? number : -1, dishes, track, fill, fillColour);
    }
  }
}
