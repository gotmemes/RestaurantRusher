package io.github.gotmemes.restaurantrusher.command;

import com.mojang.brigadier.CommandDispatcher;
import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import org.polyfrost.oneconfig.api.ui.v1.OneConfigUI;
import org.polyfrost.oneconfig.api.ui.v1.page.ModConfigTarget;
import org.polyfrost.oneconfig.api.ui.v1.page.OneConfigDestination;

/**
 * {@code /<mod id>} toggles the customer arrows; {@code /<mod id> config} opens the OneConfig page.
 *
 * <p>Requires {@link FabricClientCommandSource#attended()}: without it a server could send a
 * clickable chat component that runs the command without the user seeing it.
 */
public final class RestaurantRusherCommand {

  private RestaurantRusherCommand() {}

  /** Adds {@code /<mod id>} and {@code /<mod id> config} to {@code dispatcher}. */
  public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
    dispatcher.register(
        ClientCommands.literal(RestaurantRusherClient.MOD_ID)
            .requires(FabricClientCommandSource::attended)
            .executes(ctx -> {
              RestaurantRusherConfig.toggleArrows();
              return 1;
            })
            .then(
                ClientCommands.literal("config")
                    .executes(ctx -> {
                      openConfig(ctx.getSource().getClient());
                      return 1;
                    })));
  }

  /**
   * Opens the config page on the next tick; the chat screen that ran the command would replace it
   * now.
   */
  private static void openConfig(Minecraft minecraft) {
    ModConfigTarget page = new ModConfigTarget(RestaurantRusherConfig.INSTANCE.id, null);
    minecraft.schedule(() -> OneConfigUI.open(new OneConfigDestination.ModConfig(page)));
  }
}
