package io.github.gotmemes.restaurantrusher.render;

import io.github.gotmemes.restaurantrusher.config.TextEffect;
import java.util.HashMap;
import java.util.Map;
import org.polyfrost.compose.mc.McGlyph;
import org.polyfrost.compose.mc.McGlyphs;
import org.polyfrost.compose.render.FilterQuality;
import org.polyfrost.compose.render.FontManager;
import org.polyfrost.compose.render.PolyBitmap;
import org.polyfrost.compose.render.PolyColor;
import org.polyfrost.compose.render.RenderContext;

/**
 * Minecraft-font text at any size and position. {@link RenderContext#mcText} samples the font
 * without filtering and starts on whole pixels, so text that grows gradually jumps and its strokes
 * change thickness. Here each glyph is enlarged to the next whole number of pixels per font pixel,
 * then drawn slightly shrunk with filtering, which leaves at most a pixel of softness on its edges.
 */
final class SmoothPixelText {

  /** Clear font pixels around a glyph: room for its outline, and for the filter to fade out. */
  static final int PAD = 2;

  private record Key(int codePoint, boolean bold, boolean outline, int pixels) {}

  private static final Map<Key, PolyBitmap> BITMAPS = new HashMap<>();
  private static int fontRevision;

  private SmoothPixelText() {}

  /**
   * Draws {@code text} with its top-left at (x, y) in the style's effect.
   *
   * @return false, with nothing drawn, while the font's glyphs are not loaded yet
   */
  static boolean draw(
      RenderContext ctx, String text, float x, float y, int argb, LabelStyle st, float guiScale) {
    var source = McGlyphs.getSource();
    if (source == null) {
      return false;
    }
    int[] codePoints = text.codePoints().toArray();
    McGlyph[] glyphs = new McGlyph[codePoints.length];
    for (int i = 0; i < glyphs.length; i++) {
      glyphs[i] = source.invoke(codePoints[i]);
      if (glyphs[i] == null) {
        return false;
      }
    }
    int revision = FontManager.INSTANCE.getRevision();
    if (revision != fontRevision) {
      BITMAPS.clear();
      fontRevision = revision;
    }
    // shortcut: neighbouring outlines overlap, so a translucent outline is darker between letters;
    // rasterise whole words if anyone uses one.
    if (st.effect() == TextEffect.OUTLINE) {
      run(ctx, codePoints, glyphs, x, y, st.effectArgb(), st, true, guiScale);
    } else if (st.effect() == TextEffect.SHADOW) {
      float dx = st.shadowDx() * st.scale();
      float dy = st.shadowDy() * st.scale();
      run(ctx, codePoints, glyphs, x + dx, y + dy, st.effectArgb(), st, false, guiScale);
    }
    run(ctx, codePoints, glyphs, x, y, argb, st, false, guiScale);
    return true;
  }

  private static void run(
      RenderContext ctx,
      int[] codePoints,
      McGlyph[] glyphs,
      float x,
      float y,
      int argb,
      LabelStyle st,
      boolean outline,
      float guiScale) {
    float scale = st.scale();
    int pixels = Math.max(1, (int) Math.ceil(scale * guiScale));
    PolyColor tint = new PolyColor(argb);
    float pen = x;
    for (int i = 0; i < glyphs.length; i++) {
      McGlyph g = glyphs[i];
      if (g.getBitmap() != null) {
        PolyBitmap b =
            BITMAPS.computeIfAbsent(
                new Key(codePoints[i], st.bold(), outline, pixels),
                k -> rasterise(g, k.bold(), k.outline(), k.pixels()));
        ctx.image(
            b,
            pen - PAD * scale,
            y + (g.getTop() - PAD) * scale,
            b.getWidth() * scale / pixels,
            b.getHeight() * scale / pixels,
            0,
            0,
            1,
            1,
            tint,
            FilterQuality.Low);
      }
      pen += (g.getAdvance() + (st.bold() ? g.getOffset() : 0)) * scale;
    }
  }

  /**
   * {@code g} in white at {@code pixels} bitmap pixels per font pixel, with {@link #PAD} around it;
   * for {@code outline}, grown by one font pixel all round.
   */
  static PolyBitmap rasterise(McGlyph g, boolean bold, boolean outline, int pixels) {
    float boldShift = bold ? g.getOffset() : 0;
    int w = ((int) Math.ceil(g.getWidth() + boldShift) + 2 * PAD) * pixels;
    int h = ((int) Math.ceil(g.getHeight()) + 2 * PAD) * pixels;
    byte[] out = new byte[w * h * 4];
    for (int py = 0; py < h; py++) {
      for (int px = 0; px < w; px++) {
        float fx = (px + 0.5f) / pixels - PAD;
        float fy = (py + 0.5f) / pixels - PAD;
        int o = (py * w + px) * 4;
        // White even where clear, so filtering does not darken the edges.
        out[o] = out[o + 1] = out[o + 2] = (byte) 0xFF;
        out[o + 3] = (byte) alphaAt(g, fx, fy, bold, outline);
      }
    }
    return new PolyBitmap(w, h, out);
  }

  /**
   * Opacity (0-255) at (x, y), in font pixels from the glyph's top-left: the glyph's own, or for
   * {@code outline} the strongest within one font pixel.
   */
  private static int alphaAt(McGlyph g, float x, float y, boolean bold, boolean outline) {
    PolyBitmap src = g.getBitmap();
    int left = Math.round(g.getU0() * src.getWidth());
    int top = Math.round(g.getV0() * src.getHeight());
    int srcW = Math.round(g.getU1() * src.getWidth()) - left;
    int srcH = Math.round(g.getV1() * src.getHeight()) - top;
    int grow = outline ? 1 : 0;
    int alpha = 0;
    for (int dy = -grow; dy <= grow; dy++) {
      for (int dx = -grow; dx <= grow; dx++) {
        for (int pass = 0; pass <= (bold ? 1 : 0); pass++) {
          int sx = (int) Math.floor((x + dx - pass * g.getOffset()) / g.getWidth() * srcW);
          int sy = (int) Math.floor((y + dy) / g.getHeight() * srcH);
          if (sx >= 0 && sx < srcW && sy >= 0 && sy < srcH) {
            int at = ((top + sy) * src.getWidth() + left + sx) * 4 + 3;
            alpha = Math.max(alpha, src.getPixels()[at] & 0xFF);
          }
        }
      }
    }
    return alpha;
  }
}
