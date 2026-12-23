package io.github.gotmemes.restaurantrusher.game;

import io.github.gotmemes.restaurantrusher.core.Dish;
import io.github.gotmemes.restaurantrusher.core.PlateParser;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;

/**
 * Reads the plate you carry. The game doesn't put it in your inventory: the plate and each item on
 * it are {@code item_display}s riding your chef, or your player in first person, spawned bottom to
 * top. The chef's body parts ride it too, but have no {@code rr:} model.
 */
public final class PlateReader {

  private PlateReader() {}

  /** The finished dishes on the plate you carry; empty if there is none to serve. */
  public static List<Dish> read(Minecraft mc) {
    Entity chef = ChefLocator.ownChef(mc);
    Entity carrier = chef != null ? chef : mc.player;
    if (carrier == null) {
      return List.of();
    }
    return PlateParser.dishes(
        carrier.getPassengers().stream()
            .sorted(Comparator.comparingInt(Entity::getId))
            .map(PlateReader::model)
            .filter(Objects::nonNull)
            .toList());
  }

  /** The {@code rr:} model name of an item display, or {@code null} for anything else. */
  private static String model(Entity e) {
    if (!(e instanceof Display.ItemDisplay d)) {
      return null;
    }
    Identifier model = d.getItemStack().get(DataComponents.ITEM_MODEL);
    return model != null && model.getNamespace().equals("rr") ? model.getPath() : null;
  }
}
