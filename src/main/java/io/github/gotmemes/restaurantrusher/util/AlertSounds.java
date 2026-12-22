package io.github.gotmemes.restaurantrusher.util;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.config.AlertSound;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.polyfrost.oneconfig.api.notifications.v1.Notifications;

/**
 * Plays the urgency sound picked in the config. It is played by id, so a resource pack's sounds
 * work as well as vanilla's, on the master channel (UI sounds have their own slider, which players
 * often turn down) and without distance falloff.
 */
public final class AlertSounds {

  /**
   * Ids already reported as unknown, so a bad custom id logs once instead of every red customer.
   */
  private static final Set<String> REPORTED = new HashSet<>();

  private AlertSounds() {}

  /**
   * Plays the picked sound at the picked volume and pitch. An id that is malformed or names no
   * loaded sound event is logged once; with {@code test} (the config's "Test Sound" button) it also
   * shows a OneConfig error toast.
   *
   * @return whether a sound was played
   */
  public static boolean play(boolean test) {
    AlertSound choice = RestaurantRusherConfig.urgencySound;
    String raw =
        choice == AlertSound.CUSTOM ? RestaurantRusherConfig.customSoundId.trim() : choice.id;
    Identifier id = raw.isEmpty() ? null : Identifier.tryParse(raw);
    Minecraft mc = Minecraft.getInstance();
    // getSoundEvent reads every loaded pack's sounds.json, so it knows resource-pack sounds too.
    if (id == null || mc.getSoundManager().getSoundEvent(id) == null) {
      if (REPORTED.add(raw)) {
        RestaurantRusherClient.LOGGER.warn("Unknown urgency sound \"{}\"", raw);
      }
      if (test) {
        Notifications.error(
            RestaurantRusherClient.MOD_NAME,
            raw.isEmpty() ? "No custom sound ID typed." : "Unknown sound: " + raw);
      }
      return false;
    }
    mc.getSoundManager()
        .play(
            new SimpleSoundInstance(
                id,
                SoundSource.MASTER,
                RestaurantRusherConfig.urgencySoundVolume / 100f,
                RestaurantRusherConfig.urgencySoundPitch,
                SoundInstance.createUnseededRandom(),
                false,
                0,
                SoundInstance.Attenuation.NONE,
                0,
                0,
                0,
                true));
    return true;
  }
}
