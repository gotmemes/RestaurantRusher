package io.github.gotmemes.restaurantrusher.game;

import io.github.gotmemes.restaurantrusher.core.Indicator;
import io.github.gotmemes.restaurantrusher.core.IndicatorKind;
import io.github.gotmemes.restaurantrusher.mixin.DisplayAccessor;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.joml.Vector3fc;

/**
 * Collects the seat indicators: {@code text_display} entities holding one indicator glyph (the
 * alert, bubble and mood since Mineplex's December 2026 update), an order tag ({@code #N} in the
 * pack's tag glyphs) or {@code +Ns}, and {@code item_display} entities whose {@code item_model} is
 * one of the older {@code rr:} indicator models. Every game object is a {@code minecraft:paper}
 * stack with an {@code rr:} model, so the model id is what identifies it, never the item type.
 */
public final class IndicatorScanner {

  private IndicatorScanner() {}

  /** Every seat indicator loaded in {@code level}, shown or hidden. */
  public static List<Indicator> scan(ClientLevel level) {
    List<Indicator> out = new ArrayList<>();
    EntityDataAccessor<Vector3fc> scaleId = DisplayAccessor.restaurantrusher$scaleId();
    for (Entity e : level.entitiesForRendering()) {
      IndicatorKind kind = kindOf(e);
      if (kind == null) {
        continue;
      }
      float scale = e.getEntityData().get(scaleId).x();
      boolean glyph = e instanceof Display.TextDisplay;
      int number = e instanceof Display.TextDisplay t ? IndicatorKind.orderTagNumber(text(t)) : -1;
      out.add(
          new Indicator(
              e.getId(), kind, e.getX(), e.getY(), e.getZ(), shown(scale), number, glyph, scale));
    }
    return out;
  }

  /** The indicator {@code e} is, or {@code null} if it isn't one. */
  static IndicatorKind kindOf(Entity e) {
    if (e instanceof Display.ItemDisplay d) {
      Identifier model = d.getItemStack().get(DataComponents.ITEM_MODEL);
      return model != null ? IndicatorKind.fromModel(model.getNamespace(), model.getPath()) : null;
    }
    return e instanceof Display.TextDisplay t ? IndicatorKind.fromText(text(t)) : null;
  }

  static String text(Display.TextDisplay t) {
    return t.getText().getString();
  }

  private static boolean shown(float scale) {
    return scale > 0.01f;
  }
}
