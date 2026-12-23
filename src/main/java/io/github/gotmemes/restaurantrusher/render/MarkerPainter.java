package io.github.gotmemes.restaurantrusher.render;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.config.LabelFont;
import io.github.gotmemes.restaurantrusher.config.TextEffect;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.polyfrost.compose.render.PolyColor;
import org.polyfrost.compose.render.PolyFont;
import org.polyfrost.compose.render.PolyPath;
import org.polyfrost.compose.render.RenderContext;

/**
 * Draws labels, the vector arrow and the customer-list text with OneConfig's renderer
 * (PolyCompose's {@link RenderContext}, the one its HUDs use), in a {@link LabelStyle}. Coordinates
 * are GUI pixels.
 */
public final class MarkerPainter {

  // Space between the text and the edge of its background box, in label pixels.
  private static final float PAD_X = 2;
  private static final float PAD_TOP = 2;
  private static final float PAD_BOTTOM = 1;

  /** Height of a line of Minecraft-font text without its descender gap. */
  private static final float MC_TEXT_HEIGHT = 8;

  /** Poppins size at scale 1, as OneConfig's HUDs use it (8 × text scale). */
  private static final float POPPINS_SIZE = 8;

  /**
   * Zoomed Poppins is built once at this multiple of the label size and stretched from there. It
   * sits inside the zoom range so that text is never shrunk below half, where filtering breaks up
   * thin strokes, nor enlarged enough to look blurred.
   */
  private static final float POPPINS_ZOOM_BASE = 1.2f;

  private static boolean poppinsBroken;

  /** Poppins by name and size. */
  private static final Map<String, PolyFont> FONTS = new HashMap<>();

  private MarkerPainter() {}

  /** {width, height} of {@code text} alone, in GUI pixels. */
  public static float[] textSize(String text, LabelStyle st) {
    if (st.font() == LabelFont.POPPINS && !poppinsBroken) {
      try {
        PolyFont f = poppins(st.bold(), POPPINS_SIZE);
        PolyFont.Metrics m = f.getMetrics();
        return new float[] {
          f.measureTextWidth(text) * st.scale(), (m.getDescent() - m.getAscent()) * st.scale()
        };
      } catch (Throwable t) {
        poppinsFailed(t);
      }
    }
    String s = st.bold() ? "§l" + text : text;
    return new float[] {
      Minecraft.getInstance().font.width(s) * st.scale(), MC_TEXT_HEIGHT * st.scale()
    };
  }

  /** {half width, half height} of the label box (text plus padding), in GUI pixels. */
  public static float[] labelHalfs(String text, LabelStyle st) {
    float[] t = textSize(text, st);
    return new float[] {
      t[0] / 2 + PAD_X * st.scale(), (t[1] + (PAD_TOP + PAD_BOTTOM) * st.scale()) / 2
    };
  }

  /**
   * The label centred on (cx, cy): its background box, then its text in {@code argb}.
   * Minecraft-font text is drawn on whole framebuffer pixels, so its box is moved onto them too;
   * otherwise the text shifts inside the box as the label moves.
   */
  public static void label(
      RenderContext ctx, String text, float cx, float cy, int argb, LabelStyle st, float guiScale) {
    float[] half = labelHalfs(text, st);
    float boxX = cx - half[0];
    float boxY = cy - half[1];
    if (st.font() == LabelFont.MINECRAFT) {
      boxX = Math.round(boxX * guiScale) / guiScale;
      boxY = Math.round(boxY * guiScale) / guiScale;
    }
    box(ctx, boxX, boxY, 2 * half[0], 2 * half[1], st);
    text(ctx, text, boxX + PAD_X * st.scale(), boxY + PAD_TOP * st.scale(), argb, st);
  }

  /**
   * The label centred on (cx, cy) at {@code zoom} times the style's scale, for a zoom that changes
   * from frame to frame: size and position are continuous, nothing is moved onto whole pixels.
   */
  public static void zoomedLabel(
      RenderContext ctx,
      String text,
      float cx,
      float cy,
      int argb,
      LabelStyle st,
      float zoom,
      float guiScale) {
    LabelStyle zoomed = st.withScale(zoom);
    float[] half = labelHalfs(text, zoomed);
    float boxX = cx - half[0];
    float boxY = cy - half[1];
    box(ctx, boxX, boxY, 2 * half[0], 2 * half[1], zoomed);
    float x = boxX + PAD_X * zoomed.scale();
    float y = boxY + PAD_TOP * zoomed.scale();
    if (st.font() == LabelFont.POPPINS && !poppinsBroken) {
      ctx.save();
      try {
        ctx.translate(x, y);
        float stretch = zoom / POPPINS_ZOOM_BASE;
        ctx.getRenderer().animatedScale(stretch, stretch);
        text(ctx, text, 0, 0, argb, st.withScale(POPPINS_ZOOM_BASE));
      } finally {
        ctx.restore();
      }
    } else if (!SmoothPixelText.draw(ctx, text, x, y, argb, zoomed, guiScale)) {
      text(ctx, text, x, y, argb, zoomed);
    }
  }

  private static void box(RenderContext ctx, float x, float y, float w, float h, LabelStyle st) {
    if (st.background() && (st.backgroundArgb() >>> 24) != 0) {
      ctx.rect(x, y, w, h, new PolyColor(st.backgroundArgb()), st.radius() * st.scale());
    }
  }

  /** {@code text} with its top-left at (x, y), with the style's shadow or outline. */
  public static void text(
      RenderContext ctx, String text, float x, float y, int argb, LabelStyle st) {
    if (text.isEmpty()) {
      return;
    }
    if (st.font() == LabelFont.POPPINS && !poppinsBroken) {
      try {
        poppinsText(ctx, text, x, y, argb, st);
        return;
      } catch (Throwable t) {
        poppinsFailed(t);
      }
    }
    float scale = st.scale();
    String s = st.bold() ? "§l" + text : text;
    switch (st.effect()) {
      case OUTLINE -> ctx.mcTextOutline(s, x, y, argb, st.effectArgb(), scale);
      case SHADOW -> {
        if (st.vanillaShadow()) {
          ctx.mcText(s, x, y, argb, true, scale);
        } else {
          ctx.mcText(
              s,
              x + st.shadowDx() * scale,
              y + st.shadowDy() * scale,
              st.effectArgb(),
              false,
              scale);
          ctx.mcText(s, x, y, argb, false, scale);
        }
      }
      default -> ctx.mcText(s, x, y, argb, false, scale);
    }
  }

  private static void poppinsText(
      RenderContext ctx, String text, float x, float y, int argb, LabelStyle st) {
    PolyFont f = poppins(st.bold(), POPPINS_SIZE * st.scale());
    float baseline = y - f.getMetrics().getAscent();
    PolyColor colour = new PolyColor(argb);
    if (st.effect() == TextEffect.OUTLINE) {
      ctx.textOutline(text, x, baseline, new PolyColor(st.effectArgb()), f, st.scale());
    } else if (st.effect() == TextEffect.SHADOW) {
      ctx.text(
          text,
          x + st.shadowDx() * st.scale(),
          baseline + st.shadowDy() * st.scale(),
          new PolyColor(st.effectArgb()),
          f);
    }
    ctx.text(text, x, baseline, colour, f);
  }

  /**
   * The vector arrow, {@code size} px across, centred on (x, y) and pointing at {@code angle}, over
   * the style's shadow or outline.
   */
  public static void arrow(
      RenderContext ctx, float x, float y, float angle, float size, int argb, LabelStyle st) {
    float px = Math.max(0.75f, size / 16f);
    switch (st.effect()) {
      case OUTLINE -> fill(ctx, ArrowShape.dart(x, y, angle, size, px), st.effectArgb());
      case SHADOW -> fill(ctx, ArrowShape.dart(x + px, y + px, angle, size, 0), st.effectArgb());
      default -> {}
    }
    fill(ctx, ArrowShape.dart(x, y, angle, size, 0), argb);
  }

  private static void fill(RenderContext ctx, float[] xy, int argb) {
    PolyPath path = new PolyPath();
    path.moveTo(xy[0], xy[1]);
    for (int i = 2; i < xy.length; i += 2) {
      path.lineTo(xy[i], xy[i + 1]);
    }
    path.close();
    ctx.fillPath(path, new PolyColor(argb));
  }

  private static PolyFont poppins(boolean bold, float size) {
    String name = bold ? "poppins-bold" : "poppins";
    return FONTS.computeIfAbsent(name + "@" + size, k -> new PolyFont(name, size));
  }

  private static void poppinsFailed(Throwable t) {
    if (!poppinsBroken) {
      poppinsBroken = true;
      RestaurantRusherClient.LOGGER.warn(
          "Poppins is unavailable, labels fall back to the Minecraft font", t);
    }
  }
}
