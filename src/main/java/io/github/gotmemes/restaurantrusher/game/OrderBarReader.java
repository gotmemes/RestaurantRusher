package io.github.gotmemes.restaurantrusher.game;

import io.github.gotmemes.restaurantrusher.core.OrderBarParser;
import io.github.gotmemes.restaurantrusher.core.OrderCard;
import io.github.gotmemes.restaurantrusher.mixin.BossHealthOverlayAccessor;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;

/**
 * Finds the order bar among the boss bars and parses its cards. It is matched by content (font
 * {@code rr:hud_left} plus card glyphs), not by UUID: pressing 1–5 swaps it for a bar with a new
 * UUID that also shows each order's ingredients.
 */
public final class OrderBarReader {

  /** The font the order bar's glyphs are in. */
  public static final Identifier HUD_LEFT = Identifier.fromNamespaceAndPath("rr", "hud_left");

  /** The order bar's cards; {@code present} is false when no order bar is up. */
  public record Result(boolean present, List<OrderCard> cards) {
    public static final Result NONE = new Result(false, List.of());
  }

  private OrderBarReader() {}

  /**
   * The order bar on screen (the one with the most cards, if several match), or {@link
   * Result#NONE}.
   */
  public static Result read(Minecraft mc) {
    Map<UUID, LerpingBossEvent> events =
        ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).restaurantrusher$events();
    Result best = Result.NONE;
    for (LerpingBossEvent event : events.values()) {
      Flat flat = flatten(event.getName());
      if (!flat.hudLeft || !OrderBarParser.hasCards(flat.codePoints)) {
        continue;
      }
      List<OrderCard> cards = OrderBarParser.parse(flat.codePoints, flat.colours);
      if (!best.present() || cards.size() > best.cards().size()) {
        best = new Result(true, cards);
      }
    }
    return best;
  }

  /**
   * The name as code points with each one's colour (-1 if none); notes whether rr:hud_left is used.
   */
  private static Flat flatten(Component name) {
    Flat flat = new Flat();
    name.visit(
        (Style style, String text) -> {
          TextColor colour = style.getColor();
          int rgb = colour != null ? colour.getValue() & 0xFFFFFF : -1;
          if (style.getFont() instanceof FontDescription.Resource(Identifier id)
              && HUD_LEFT.equals(id)) {
            flat.hudLeft = true;
          }
          text.codePoints().forEach(cp -> flat.add(cp, rgb));
          return Optional.empty();
        },
        Style.EMPTY);
    flat.trim();
    return flat;
  }

  private static final class Flat {
    int[] codePoints = new int[64];
    int[] colours = new int[64];
    int size;
    boolean hudLeft;

    void add(int cp, int rgb) {
      if (size == codePoints.length) {
        codePoints = Arrays.copyOf(codePoints, size * 2);
        colours = Arrays.copyOf(colours, size * 2);
      }
      codePoints[size] = cp;
      colours[size] = rgb;
      size++;
    }

    void trim() {
      codePoints = Arrays.copyOf(codePoints, size);
      colours = Arrays.copyOf(colours, size);
    }
  }
}
