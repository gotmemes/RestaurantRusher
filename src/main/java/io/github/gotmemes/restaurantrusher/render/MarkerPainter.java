package io.github.gotmemes.restaurantrusher.render;

import io.github.gotmemes.restaurantrusher.config.TextEffect;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.polyfrost.compose.render.PolyColor;
import org.polyfrost.compose.render.PolyFont;
import org.polyfrost.compose.render.PolyPath;
import org.polyfrost.compose.render.PolyRenderer;
import org.polyfrost.compose.render.RenderContext;

/**
 * Draws the labels and the vector arrow with OneConfig's renderer (PolyCompose's {@link
 * RenderContext}, the one its HUDs use), in a {@link LabelStyle}. Coordinates are GUI pixels.
 */
public final class MarkerPainter {

  /** Height of a line of Minecraft-font text without its descender gap. */
  private static final float MC_TEXT_HEIGHT = 8;

  /** Size of fonts other than Minecraft's at scale 1, as in OneConfig's HUDs. */
  private static final float FACE_SIZE = 8;

  /**
   * Zoomed text in those fonts is built once at this multiple of the label size and stretched from
   * there. It sits inside the zoom range so that text is never shrunk below half, where filtering
   * breaks up thin strokes, nor enlarged enough to look blurred.
   */
  private static final float FACE_ZOOM_BASE = 1.2f;

  /** By name and size. */
  private static final Map<String, PolyFont> FONTS = new HashMap<>();

  private MarkerPainter() {}

  /** {width, height} of {@code text} alone, in GUI pixels. */
  private static float[] textSize(String text, LabelStyle st) {
    if (st.face() != null) {
      PolyFont f = font(st.face(), FACE_SIZE);
      PolyFont.Metrics m = f.getMetrics();
      return new float[] {
        f.measureTextWidth(text) * st.scale(), (m.getDescent() - m.getAscent()) * st.scale()
      };
    }
    String s = st.bold() ? "§l" + text : text;
    return new float[] {
      Minecraft.getInstance().font.width(s) * st.scale(), MC_TEXT_HEIGHT * st.scale()
    };
  }

  /** {half width, half height} of the label box (text plus padding), in GUI pixels. */
  public static float[] labelHalfs(String text, LabelStyle st) {
    float[] t = textSize(text, st);
    LabelStyle.Padding pad = st.padding();
    return new float[] {
      (t[0] + (pad.left() + pad.right()) * st.scale()) / 2,
      (t[1] + (pad.top() + pad.bottom()) * st.scale()) / 2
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
    if (st.face() == null) {
      boxX = Math.round(boxX * guiScale) / guiScale;
      boxY = Math.round(boxY * guiScale) / guiScale;
    }
    box(ctx, boxX, boxY, 2 * half[0], 2 * half[1], st);
    LabelStyle.Padding pad = st.padding();
    text(ctx, text, boxX + pad.left() * st.scale(), boxY + pad.top() * st.scale(), argb, st);
  }

  /**
   * The label centred on (cx, cy) at {@code zoom} times the style's scale, for a zoom that changes
   * from frame to frame: size and position are continuous, nothing is moved onto whole pixels.
   */
  public static void zoomedLabel(
      RenderContext ctx, String text, float cx, float cy, int argb, LabelStyle st, float zoom) {
    LabelStyle zoomed = st.withScale(zoom);
    float[] half = labelHalfs(text, zoomed);
    float boxX = cx - half[0];
    float boxY = cy - half[1];
    box(ctx, boxX, boxY, 2 * half[0], 2 * half[1], zoomed);
    float x = boxX + st.padding().left() * zoomed.scale();
    float y = boxY + st.padding().top() * zoomed.scale();
    if (st.face() != null) {
      ctx.save();
      try {
        ctx.translate(x, y);
        float stretch = zoom / FACE_ZOOM_BASE;
        ctx.getRenderer().animatedScale(stretch, stretch);
        text(ctx, text, 0, 0, argb, st.withScale(FACE_ZOOM_BASE));
      } finally {
        ctx.restore();
      }
    } else {
      text(ctx, text, x, y, argb, zoomed);
    }
  }

  private static void box(RenderContext ctx, float x, float y, float w, float h, LabelStyle st) {
    if (st.background() && (st.backgroundArgb() >>> 24) != 0) {
      ctx.rect(x, y, w, h, new PolyColor(st.backgroundArgb()), st.radius() * st.scale());
    }
  }

  /** {@code text} with its top-left at (x, y). */
  private static void text(
      RenderContext ctx, String text, float x, float y, int argb, LabelStyle st) {
    float scale = st.scale();
    if (st.face() == null) {
      String s = st.bold() ? "§l" + text : text;
      boolean shadow = st.effect() == TextEffect.SHADOW;
      PolyRenderer r = ctx.getRenderer();
      if (st.effect() == TextEffect.OUTLINE) {
        if (!VanillaText.drawOutlined(r, s, x, y, argb, st.effectArgb(), scale)) {
          ctx.mcTextOutline(s, x, y, argb, st.effectArgb(), scale);
        }
      } else if (!VanillaText.draw(r, s, x, y, argb, shadow, st.effectArgb(), scale)) {
        ctx.mcText(s, x, y, argb, shadow, scale);
      }
      return;
    }
    PolyFont f = font(st.face(), FACE_SIZE * scale);
    float baseline = y - f.getMetrics().getAscent();
    if (st.effect() == TextEffect.OUTLINE) {
      ctx.textOutline(text, x, baseline, new PolyColor(st.effectArgb()), f, scale);
    } else if (st.effect() == TextEffect.SHADOW) {
      ctx.text(text, x + scale, baseline + scale, new PolyColor(shadowArgb(argb, st)), f);
    }
    ctx.text(text, x, baseline, new PolyColor(argb), f);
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
      case SHADOW ->
          fill(ctx, ArrowShape.dart(x + px, y + px, angle, size, 0), shadowArgb(argb, st));
      default -> {}
    }
    fill(ctx, ArrowShape.dart(x, y, angle, size, 0), argb);
  }

  /** The style's shadow colour behind something drawn in {@code argb}. */
  private static int shadowArgb(int argb, LabelStyle st) {
    return st.effectArgb() != null ? st.effectArgb() : VanillaText.shadowColour(argb);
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

  private static PolyFont font(String name, float size) {
    return FONTS.computeIfAbsent(name + "@" + size, k -> new PolyFont(name, size));
  }
}
