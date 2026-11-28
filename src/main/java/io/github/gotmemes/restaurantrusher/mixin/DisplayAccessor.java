package io.github.gotmemes.restaurantrusher.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Display;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Display entities have no scale getter. The synced value is the server's target scale, set as soon
 * as the packet is handled (the render state only interpolates towards it), which is what tells a
 * shown indicator (scale &gt; 0) from a hidden one.
 */
@Mixin(Display.class)
public interface DisplayAccessor {

  @Accessor("DATA_SCALE_ID")
  static EntityDataAccessor<Vector3fc> restaurantrusher$scaleId() {
    throw new AssertionError();
  }
}
