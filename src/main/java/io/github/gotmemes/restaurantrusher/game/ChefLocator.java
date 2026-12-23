package io.github.gotmemes.restaurantrusher.game;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;

/**
 * Your own chef. During a round the server puts the camera on an overhead rig ({@code
 * item_display}, via {@code set_camera}); your chef's body is a stack of 8 displays whose root has
 * the rig's entity id + 1, with 7 passengers, plus whatever you carry. Your real player entity
 * floats at camera height and is not where the chef is drawn.
 */
public final class ChefLocator {

  private static final int BODY_PASSENGERS = 7;

  private ChefLocator() {}

  /** Your chef's root display, or {@code null} outside a round (the camera is your player). */
  public static Entity ownChef(Minecraft mc) {
    Entity camera = mc.getCameraEntity();
    if (!(camera instanceof Display.ItemDisplay) || mc.level == null) {
      return null;
    }
    Entity chef = mc.level.getEntity(camera.getId() + 1);
    return chef instanceof Display.ItemDisplay && chef.getPassengers().size() >= BODY_PASSENGERS
        ? chef
        : null;
  }
}
