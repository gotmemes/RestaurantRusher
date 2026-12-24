package io.github.gotmemes.restaurantrusher.mixin;

import io.github.gotmemes.restaurantrusher.game.IndicatorHider;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skips drawing the customer icons the player hid. The entities stay, so tracking still works. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {

  @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
  private void restaurantrusher$hideIndicators(
      Entity entity,
      Frustum frustum,
      double camX,
      double camY,
      double camZ,
      float partialTick,
      CallbackInfoReturnable<Boolean> cir) {
    if (IndicatorHider.hides(entity)) {
      cir.setReturnValue(false);
    }
  }
}
