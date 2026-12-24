package io.github.gotmemes.restaurantrusher.util;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import java.util.List;
import org.polyfrost.oneconfig.api.hud.v1.HudFonts;
import org.polyfrost.oneconfig.internal.ui.themes.UiFonts;

/**
 * The fonts players add to OneConfig. Nothing public lists or resolves them, so this uses OneConfig
 * internals; if a later version drops those, there are simply no added fonts.
 */
public final class PlayerFonts {

  private PlayerFonts() {}

  /** Reads the fonts folder in the background; {@link #families} is empty until it is done. */
  public static void rescan() {
    try {
      UiFonts.INSTANCE.rescan();
    } catch (LinkageError e) {
      RestaurantRusherClient.LOGGER.warn("This OneConfig version hides its added fonts", e);
    }
  }

  public static List<String> families() {
    try {
      return UiFonts.INSTANCE.getFamilies();
    } catch (LinkageError e) {
      return List.of();
    }
  }

  /** The family's name in OneConfig's FontManager, or {@code null} if it has none loaded. */
  public static String resolve(String family, boolean bold) {
    try {
      return HudFonts.INSTANCE.resolve(family, bold ? 700 : 400, false);
    } catch (LinkageError e) {
      return null;
    }
  }
}
