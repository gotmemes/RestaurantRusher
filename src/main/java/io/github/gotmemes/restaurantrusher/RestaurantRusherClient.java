package io.github.gotmemes.restaurantrusher;

import io.github.gotmemes.restaurantrusher.command.RestaurantRusherCommand;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import io.github.gotmemes.restaurantrusher.core.CustomerTracker;
import io.github.gotmemes.restaurantrusher.core.Dish;
import io.github.gotmemes.restaurantrusher.core.PlateMatch;
import io.github.gotmemes.restaurantrusher.core.TrackerEvent;
import io.github.gotmemes.restaurantrusher.core.TrackerSnapshot;
import io.github.gotmemes.restaurantrusher.core.UrgencyAlarm;
import io.github.gotmemes.restaurantrusher.game.IndicatorScanner;
import io.github.gotmemes.restaurantrusher.game.OrderBarReader;
import io.github.gotmemes.restaurantrusher.game.PlateReader;
import io.github.gotmemes.restaurantrusher.hud.CustomerListHud;
import io.github.gotmemes.restaurantrusher.render.ArrowHud;
import io.github.gotmemes.restaurantrusher.util.AlertSounds;
import io.github.gotmemes.restaurantrusher.util.PlayerFonts;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.polyfrost.oneconfig.api.hud.v1.HudManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The client entry point: tracks Mineplex Restaurant Rush customers from their seat indicators, the
 * order boss bar and chat ({@link CustomerTracker}), and points at them with edge arrows ({@link
 * ArrowHud}) and a customer list ({@link CustomerListHud}). Client-side only: it reads what the
 * server already sends and sends nothing.
 */
public final class RestaurantRusherClient implements ClientModInitializer {
  /** {@code mod_id} in gradle.properties. */
  public static final String MOD_ID = ModInfo.ID;

  /** {@code mod_name} in gradle.properties. */
  public static final String MOD_NAME = ModInfo.NAME;

  public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);

  private static final CustomerTracker TRACKER = new CustomerTracker();

  /** When to play the urgency sound; ticked with the tracker. */
  private static final UrgencyAlarm ALARM = new UrgencyAlarm();

  /** The finished dishes on the plate you carried at the last tick. */
  private static volatile List<Dish> heldDishes = List.of();

  /** The customers in {@code snap} the plate you carry can be served to. */
  public static PlateMatch plateMatch(TrackerSnapshot snap, double now) {
    return PlateMatch.of(snap.customers(), now, heldDishes);
  }

  public static CustomerTracker tracker() {
    return TRACKER;
  }

  /** The tracker's clock, in seconds. Monotonic, shared by ticks, chat and frames. */
  public static double now() {
    return Util.getNanos() / 1e9;
  }

  @Override
  public void onInitializeClient() {
    RestaurantRusherConfig.INSTANCE.preload();
    TRACKER.setListener(RestaurantRusherClient::log);
    loadDishTimers();
    TRACKER.setOnLearned(RestaurantRusherClient::saveDishTimers);

    ClientCommandRegistrationCallback.EVENT.register(
        (dispatcher, context) -> RestaurantRusherCommand.register(dispatcher));
    ClientTickEvents.END_CLIENT_TICK.register(RestaurantRusherClient::tick);
    // overlay == true is the action bar; order chat is ordinary system chat.
    ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
      if (!overlay) {
        TRACKER.onChat(message.getString(), now());
      }
    });
    ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> TRACKER.leaveWorld());
    ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> TRACKER.leaveWorld());

    // OneConfig lists added fonts only once its HUD editor opens; our font dropdown needs them too.
    ClientLifecycleEvents.CLIENT_STARTED.register(client -> PlayerFonts.rescan());

    HudElementRegistry.attachElementAfter(
        VanillaHudElements.MISC_OVERLAYS,
        Identifier.fromNamespaceAndPath(MOD_ID, "customer_arrows"),
        ArrowHud.INSTANCE);
    HudManager.register(new CustomerListHud(), RestaurantRusherConfig.INSTANCE.id);

    LOGGER.info("{} initialised", MOD_NAME);
  }

  private static void tick(Minecraft mc) {
    if (mc.level == null) {
      ALARM.reset();
      return;
    }
    heldDishes = PlateReader.read(mc);
    double now = now();
    OrderBarReader.Result bar = OrderBarReader.read(mc);
    TRACKER.update(now, IndicatorScanner.scan(mc.level), bar.cards(), bar.present());

    // Reset while off or between rounds, so switching it on mid-round is silent for customers who
    // are already red. One sound a tick, however many turned red in it.
    TrackerSnapshot snap = TRACKER.snapshot();
    if (!RestaurantRusherConfig.modEnabled
        || !RestaurantRusherConfig.playUrgencySound
        || !snap.active()) {
      ALARM.reset();
    } else if (!ALARM.update(snap.customers(), now).isEmpty()) {
      AlertSounds.play(false);
    }
  }

  /** Learned card timers, kept between sessions next to the mod's config. */
  private static Path dishTimersFile() {
    return FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + "-dish-timers.properties");
  }

  private static void loadDishTimers() {
    try {
      TRACKER.dishTimers().load(dishTimersFile());
    } catch (IOException | RuntimeException e) {
      LOGGER.warn("Couldn't read learned dish timers; using the defaults", e);
    }
  }

  private static void saveDishTimers() {
    try {
      TRACKER.dishTimers().save(dishTimersFile());
    } catch (IOException e) {
      LOGGER.warn("Couldn't save learned dish timers", e);
    }
  }

  private static void log(TrackerEvent e) {
    if (e.type() == TrackerEvent.Type.STAGE) {
      LOGGER.info("Stage: {}", e.detail());
    } else if (e.type() == TrackerEvent.Type.NUMBER_FIXED) {
      LOGGER.info(
          "Order number corrected to #{} at ({}, {}): {}", e.number(), e.x(), e.z(), e.detail());
    } else {
      LOGGER.debug("{} #{} at ({}, {}) {}", e.type(), e.number(), e.x(), e.z(), e.detail());
    }
  }
}
