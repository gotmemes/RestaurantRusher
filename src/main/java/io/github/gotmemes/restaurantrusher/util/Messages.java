package io.github.gotmemes.restaurantrusher.util;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Client-side messages. Components and {@link ChatFormatting}, never {@code §} strings. */
public final class Messages {

  private Messages() {}

  private static MutableComponent prefixed(Component message) {
    return Component.literal("[" + RestaurantRusherClient.MOD_NAME + "] ")
        .withStyle(ChatFormatting.GRAY)
        .append(message);
  }

  /** {@code [<mod name>] Customer arrows: ON/OFF} on the action bar. */
  public static void toggled(boolean on) {
    overlay(
        prefixed(
            Component.literal("Customer arrows: ")
                .withStyle(ChatFormatting.GRAY)
                .append(
                    on
                        ? Component.literal("ON").withStyle(ChatFormatting.GREEN)
                        : Component.literal("OFF").withStyle(ChatFormatting.RED))));
  }

  /** Action-bar message, or a log line when there is no world yet. */
  private static void overlay(Component message) {
    Minecraft minecraft = Minecraft.getInstance();
    if (minecraft.player == null) {
      RestaurantRusherClient.LOGGER.info(message.getString());
      return;
    }
    minecraft.gui.hud.setOverlayMessage(message, false);
  }
}
