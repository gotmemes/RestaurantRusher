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
      if (e instanceof Display.ItemDisplay d) {
        Identifier model = d.getItemStack().get(DataComponents.ITEM_MODEL);
        if (model == null) {
          continue;
        }
        IndicatorKind kind = IndicatorKind.fromModel(model.getNamespace(), model.getPath());
        if (kind != null) {
          float scale = scale(d, scaleId);
          out.add(
              new Indicator(
                  d.getId(), kind, d.getX(), d.getY(), d.getZ(), shown(scale), -1, false, scale));
        }
      } else if (e instanceof Display.TextDisplay t) {
        String text = t.getText().getString();
        IndicatorKind kind = IndicatorKind.fromText(text);
        if (kind != null) {
          float scale = scale(t, scaleId);
          out.add(
              new Indicator(
                  t.getId(),
                  kind,
                  t.getX(),
                  t.getY(),
                  t.getZ(),
                  shown(scale),
                  IndicatorKind.orderTagNumber(text),
                  true,
                  scale));
        }
      }
    }
    return out;
  }

  private static float scale(Display d, EntityDataAccessor<Vector3fc> scaleId) {
    return d.getEntityData().get(scaleId).x();
  }

  private static boolean shown(float scale) {
    return scale > 0.01f;
  }
}
