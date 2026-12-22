package io.github.gotmemes.restaurantrusher.render;

import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import io.github.gotmemes.restaurantrusher.config.TextEffect;
import io.github.gotmemes.restaurantrusher.util.PlayerFonts;
import org.polyfrost.compose.render.FontManager;

/**
 * How {@link MarkerPainter} draws the arrow labels: the mod's "Label Style" options.
 *
 * @param face the font's name in OneConfig's {@link FontManager}, or {@code null} for the Minecraft
 *     font
 * @param effect what is drawn behind the text: nothing, a shadow or an outline
 * @param effectArgb colour of the shadow or outline, or {@code null} for the shadow colour the game
 *     gives its own text
 * @param bold draw the Minecraft font bold; other fonts have a bold {@code face}
 * @param scale text scale (1 = the Minecraft font's own size)
 * @param background fill a box behind the text
 * @param backgroundArgb colour of that box
 * @param radius corner radius of that box in label pixels
 * @param padding space between the text and the edges of that box
 */
public record LabelStyle(
    String face,
    TextEffect effect,
    Integer effectArgb,
    boolean bold,
    float scale,
    boolean background,
    int backgroundArgb,
    float radius,
    Padding padding) {

  /** In label pixels. */
  public record Padding(int left, int right, int top, int bottom) {}

  /** This style with its text scale multiplied by {@code factor}. */
  public LabelStyle withScale(float factor) {
    return scaledTo(scale * factor);
  }

  /**
   * This style with a Minecraft-font scale rounded to a whole number of framebuffer pixels per font
   * pixel: the font is a bitmap, so any other size draws strokes of uneven thickness. Other fonts
   * are smooth at every size and keep their scale.
   */
  public LabelStyle crisp(float guiScale) {
    return face == null ? scaledTo(Math.max(1, Math.round(scale * guiScale)) / guiScale) : this;
  }

  private LabelStyle scaledTo(float newScale) {
    return newScale == scale
        ? this
        : new LabelStyle(
            face, effect, effectArgb, bold, newScale, background, backgroundArgb, radius, padding);
  }

  /** The arrow labels' style, from the mod's "Label Style" options. */
  public static LabelStyle fromConfig() {
    TextEffect effect =
        RestaurantRusherConfig.labelEffect != null
            ? RestaurantRusherConfig.labelEffect
            : TextEffect.SHADOW;
    Integer effectArgb =
        RestaurantRusherConfig.labelEffectColor != null
            ? RestaurantRusherConfig.labelEffectColor.getArgb()
            : 0xFF000000;
    if (effect == TextEffect.SHADOW && !RestaurantRusherConfig.labelOverrideShadow) {
      effectArgb = null;
    }
    return new LabelStyle(
        configuredFace(),
        effect,
        effectArgb,
        RestaurantRusherConfig.labelBold,
        RestaurantRusherConfig.labelScale,
        RestaurantRusherConfig.labelBackground,
        RestaurantRusherConfig.labelBackgroundColor != null
            ? RestaurantRusherConfig.labelBackgroundColor.getArgb()
            : 0x80000000,
        RestaurantRusherConfig.labelRadius,
        new Padding(
            RestaurantRusherConfig.labelPadLeft,
            RestaurantRusherConfig.labelPadRight,
            RestaurantRusherConfig.labelPadTop,
            RestaurantRusherConfig.labelPadBottom));
  }

  /** The picked font, or {@code null} (Minecraft) while OneConfig has no such font loaded. */
  private static String configuredFace() {
    if (RestaurantRusherConfig.labelFontName.equals(RestaurantRusherConfig.MINECRAFT)) {
      return null;
    }
    boolean bold = RestaurantRusherConfig.labelBold;
    if (RestaurantRusherConfig.labelFontName.equals(RestaurantRusherConfig.POPPINS)) {
      String name = bold ? "poppins-bold" : "poppins";
      return FontManager.INSTANCE.fontData(name) != null ? name : null;
    }
    return PlayerFonts.resolve(RestaurantRusherConfig.labelFontName, bold);
  }
}
