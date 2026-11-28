package io.github.gotmemes.restaurantrusher.mixin;

import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The boss bars on screen (a LinkedHashMap, so in on-screen order). */
@Mixin(BossHealthOverlay.class)
public interface BossHealthOverlayAccessor {

  @Accessor("events")
  Map<UUID, LerpingBossEvent> restaurantrusher$events();
}
