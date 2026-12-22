package io.github.gotmemes.restaurantrusher.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.StringDecomposer;
import org.joml.Matrix4f;
import org.polyfrost.compose.mc.McGlyph;
import org.polyfrost.compose.mc.McGlyphs;
import org.polyfrost.compose.render.FilterQuality;
import org.polyfrost.compose.render.FontManager;
import org.polyfrost.compose.render.PolyBitmap;
import org.polyfrost.compose.render.PolyRenderer;

/**
 * Minecraft-font text laid out by the game's own {@link Font}, on OneConfig's canvas. The game
 * decides which glyphs, shadows and underlines go where and in what colour, so mods that change its
 * text or shadows change this too; OneConfig's own Minecraft text computes its shadow itself.
 *
 * <p>Text can have any size and position. Each glyph is enlarged to the next whole number of pixels
 * per font pixel, then drawn slightly shrunk with filtering, which leaves at most a pixel of
 * softness on its edges. Sampling the font directly makes growing text jump and its strokes change
 * thickness.
 */
public final class VanillaText {

  /** Clear font pixels around a glyph: room for its outline, and for the filter to fade out. */
  static final int PAD = 2;

  private static final Matrix4f IDENTITY = new Matrix4f();

  private record Key(int codePoint, List<Offset> copies, boolean outline, int pixels) {}

  /** Where a copy of a glyph sits, in font pixels from its pen position. */
  record Offset(float x, float y) {}

  /** Where the game's italics cross the upright glyph, in font pixels below the text's top. */
  private static final float SLANT_AXIS = 4;

  private record Glyph(int codePoint, McGlyph image, boolean bold) {

    float advance() {
      return image.getAdvance() + (bold ? image.getBoldAdvance() : 0);
    }
  }

  /** One rectangle the game would draw, in font pixels from the text's top-left. */
  private record Quad(float x, float y, float width, float height, float slant, int argb) {}

  /**
   * One thing to draw. A glyph has its pen position, how far it moves right per pixel down
   * (italics) and its copies in this colour, such as the second one that makes it bold. They are
   * drawn as one image: drawn apart, their soft edges let the background through where they meet.
   * Without a glyph it is a plain bar (an underline), which has a size instead.
   */
  private record Shape(
      Glyph glyph,
      float x,
      float y,
      float width,
      float height,
      float slant,
      int argb,
      List<Offset> copies) {}

  private static final Map<Key, PolyBitmap> BITMAPS = new HashMap<>();
  private static int fontRevision;

  private VanillaText() {}

  /**
   * Draws {@code text}, which may hold § codes, with its top-left at (x, y).
   *
   * @param shadowArgb the shadow's colour, or {@code null} for the game's
   * @return false, with nothing drawn, while OneConfig has not loaded the font's glyphs yet
   */
  public static boolean draw(
      PolyRenderer r,
      String text,
      float x,
      float y,
      int argb,
      boolean shadow,
      Integer shadowArgb,
      float scale) {
    Style style =
        shadow && shadowArgb != null ? Style.EMPTY.withShadowColor(shadowArgb) : Style.EMPTY;
    List<Shape> shapes = layOut(text, argb, shadow, style);
    if (shapes == null) {
      return false;
    }
    draw(r, shapes, x, y, scale, null);
    return true;
  }

  /** As {@link #draw}, with an outline in {@code outlineArgb} instead of a shadow. */
  static boolean drawOutlined(
      PolyRenderer r, String text, float x, float y, int argb, int outlineArgb, float scale) {
    // shortcut: neighbouring outlines overlap, so a translucent outline is darker between letters;
    // rasterise whole words if anyone uses one.
    List<Shape> shapes = layOut(text, argb, false, Style.EMPTY.withoutShadow());
    if (shapes == null) {
      return false;
    }
    draw(r, shapes, x, y, scale, outlineArgb);
    draw(r, shapes, x, y, scale, null);
    return true;
  }

  /** The colour of the game's shadow behind text in {@code argb}; 0 if it draws none. */
  static int shadowColour(int argb) {
    List<Shape> shapes = layOut("0", argb, true, Style.EMPTY);
    return shapes != null && shapes.size() > 1 ? shapes.getFirst().argb() : 0;
  }

  /** What the game would draw for {@code text}, or {@code null} if its glyphs can't be matched. */
  private static List<Shape> layOut(String text, int argb, boolean shadow, Style style) {
    var source = McGlyphs.getSource();
    if (source == null) {
      return null;
    }
    List<Glyph> visible = new ArrayList<>();
    FormattedCharSequence sequence =
        sink ->
            StringDecomposer.iterateFormatted(
                text,
                style,
                (position, charStyle, codePoint) -> {
                  McGlyph g = source.invoke(codePoint);
                  // One OneConfig doesn't have is left out, so the counts below differ.
                  if (g != null && g.getBitmap() != null) {
                    visible.add(new Glyph(codePoint, g, charStyle.isBold()));
                  }
                  return sink.accept(position, charStyle, codePoint);
                });
    Collector shapes = new Collector(visible);
    Minecraft.getInstance().font.prepareText(sequence, 0, 0, argb, shadow, false, 0).visit(shapes);
    return shapes.glyphs == visible.size() ? shapes.out : null;
  }

  /** Draws {@code shapes}, or only their outlines if {@code outlineArgb} is given. */
  private static void draw(
      PolyRenderer r, List<Shape> shapes, float x, float y, float scale, Integer outlineArgb) {
    int revision = FontManager.INSTANCE.getRevision();
    if (revision != fontRevision) {
      BITMAPS.clear();
      fontRevision = revision;
    }
    boolean outline = outlineArgb != null;
    // Rounded first: 2.0000002 pixels per font pixel must not become 3.
    int pixels = Math.max(1, (int) Math.ceil(Math.round(scale * r.deviceScale() * 1000) / 1000f));
    for (Shape q : shapes) {
      int argb = outline ? outlineArgb : q.argb();
      Glyph glyph = q.glyph();
      if (glyph == null) {
        float grow = outline ? 1 : 0;
        r.rect(
            x + (q.x() - grow) * scale,
            y + (q.y() - grow) * scale,
            (q.width() + 2 * grow) * scale,
            (q.height() + 2 * grow) * scale,
            argb,
            0);
        continue;
      }
      PolyBitmap b =
          BITMAPS.computeIfAbsent(
              new Key(glyph.codePoint(), q.copies(), outline, pixels),
              k -> rasterise(glyph.image(), k.copies(), k.outline(), k.pixels()));
      Offset origin = origin(q.copies());
      float left = x + (q.x() + origin.x()) * scale;
      float top = y + (glyph.image().getTop() + origin.y()) * scale;
      float w = b.getWidth() * scale / pixels;
      float h = b.getHeight() * scale / pixels;
      if (q.slant() == 0) {
        r.image(b, left, top, w, h, 0, 0, 1, 1, argb, FilterQuality.Low);
        continue;
      }
      float axis = y + SLANT_AXIS * scale;
      r.save();
      try {
        r.translate(left, axis);
        r.skew(q.slant(), 0);
        r.image(b, 0, top - axis, w, h, 0, 0, 1, 1, argb, FilterQuality.Low);
      } finally {
        r.restore();
      }
    }
  }

  /** Turns the vertices the game writes for each glyph and underline into {@link Quad}s. */
  private static final class Collector implements Font.GlyphVisitor, VertexConsumer {

    private final List<Glyph> visible;
    private final List<Shape> out = new ArrayList<>();

    /** The rectangles of the glyph or underline being visited, not yet moved to its pen. */
    private final List<Quad> current = new ArrayList<>();

    private final float[] xs = new float[4];
    private final float[] ys = new float[4];
    private int glyphs;
    private int vertices;

    Collector(List<Glyph> visible) {
      this.visible = visible;
    }

    @Override
    public void acceptGlyph(TextRenderable.Styled renderable) {
      if (glyphs < visible.size()) {
        Glyph glyph = visible.get(glyphs);
        collect(renderable);
        // The game draws the shadows first, then the glyph, then its bold copy. Its rectangle may
        // be wider than OneConfig's glyph, so only the distance from the glyph's own is used.
        int own = current.size() - (glyph.bold() ? 2 : 1);
        if (own >= 0) {
          Quad main = current.get(own);
          float pen = renderable.activeRight() - glyph.advance();
          List<Offset> copies = new ArrayList<>();
          for (int i = 0; i < current.size(); i++) {
            Quad q = current.get(i);
            float dx = q.x() + q.width() / 2 - main.x() - main.width() / 2;
            float dy = q.y() + q.height() / 2 - main.y() - main.height() / 2;
            // Each copy leans about its own height; the merged image leans about the main glyph's.
            copies.add(new Offset(round(dx - q.slant() * dy), round(dy)));
            if (i + 1 == current.size() || current.get(i + 1).argb() != q.argb()) {
              out.add(new Shape(glyph, pen, 0, 0, 0, q.slant(), q.argb(), List.copyOf(copies)));
              copies.clear();
            }
          }
        }
      }
      glyphs++;
    }

    @Override
    public void acceptEffect(TextRenderable effect) {
      collect(effect);
      for (Quad q : current) {
        out.add(new Shape(null, q.x(), q.y(), q.width(), q.height(), 0, q.argb(), List.of()));
      }
    }

    /** Drops float noise, which would otherwise make every position a new cached image. */
    private static float round(float offset) {
      return Math.round(offset * 64) / 64f;
    }

    private void collect(TextRenderable renderable) {
      current.clear();
      vertices = 0;
      renderable.render(IDENTITY, this, LightCoordsUtil.FULL_BRIGHT, true);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
      xs[vertices % 4] = x;
      ys[vertices % 4] = y;
      vertices++;
      return this;
    }

    /** Called after each vertex's position, so the fourth call completes a rectangle. */
    @Override
    public VertexConsumer setColor(int argb) {
      if (vertices % 4 == 0) {
        float minX = Math.min(Math.min(xs[0], xs[1]), Math.min(xs[2], xs[3]));
        float maxX = Math.max(Math.max(xs[0], xs[1]), Math.max(xs[2], xs[3]));
        float minY = Math.min(Math.min(ys[0], ys[1]), Math.min(ys[2], ys[3]));
        float maxY = Math.max(Math.max(ys[0], ys[1]), Math.max(ys[2], ys[3]));
        // Glyph vertices run top-left, bottom-left, bottom-right, top-right.
        float slant = ys[1] == ys[0] ? 0 : (xs[1] - xs[0]) / (ys[1] - ys[0]);
        current.add(new Quad(minX, minY, maxX - minX, maxY - minY, slant, argb));
      }
      return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
      return setColor(a << 24 | r << 16 | g << 8 | b);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
      return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
      return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
      return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
      return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
      return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
      return this;
    }
  }

  /** Top-left of the image {@link #rasterise} makes of {@code copies}, in font pixels. */
  private static Offset origin(List<Offset> copies) {
    float x = Float.MAX_VALUE;
    float y = Float.MAX_VALUE;
    for (Offset copy : copies) {
      x = Math.min(x, copy.x());
      y = Math.min(y, copy.y());
    }
    return new Offset((float) Math.floor(x) - PAD, (float) Math.floor(y) - PAD);
  }

  /**
   * {@code g} at each of {@code copies}, in white at {@code pixels} bitmap pixels per font pixel,
   * with {@link #PAD} around them; for {@code outline}, grown by one font pixel all round.
   */
  static PolyBitmap rasterise(McGlyph g, List<Offset> copies, boolean outline, int pixels) {
    Offset origin = origin(copies);
    float right = 0;
    float bottom = 0;
    for (Offset copy : copies) {
      right = Math.max(right, copy.x() - origin.x());
      bottom = Math.max(bottom, copy.y() - origin.y());
    }
    int w = ((int) Math.ceil(right + g.getWidth()) + PAD) * pixels;
    int h = ((int) Math.ceil(bottom + g.getHeight()) + PAD) * pixels;
    byte[] out = new byte[w * h * 4];
    for (int py = 0; py < h; py++) {
      for (int px = 0; px < w; px++) {
        float fx = (px + 0.5f) / pixels + origin.x();
        float fy = (py + 0.5f) / pixels + origin.y();
        int alpha = 0;
        for (Offset copy : copies) {
          alpha = Math.max(alpha, alphaAt(g, fx - copy.x(), fy - copy.y(), outline));
        }
        int o = (py * w + px) * 4;
        // White even where clear, so filtering does not darken the edges.
        out[o] = out[o + 1] = out[o + 2] = (byte) 0xFF;
        out[o + 3] = (byte) alpha;
      }
    }
    return new PolyBitmap(w, h, out);
  }

  /**
   * Opacity (0-255) at (x, y), in font pixels from the glyph's top-left: the glyph's own, or for
   * {@code outline} the strongest within one font pixel.
   */
  private static int alphaAt(McGlyph g, float x, float y, boolean outline) {
    PolyBitmap src = g.getBitmap();
    int left = Math.round(g.getU0() * src.getWidth());
    int top = Math.round(g.getV0() * src.getHeight());
    int srcW = Math.round(g.getU1() * src.getWidth()) - left;
    int srcH = Math.round(g.getV1() * src.getHeight()) - top;
    int grow = outline ? 1 : 0;
    int alpha = 0;
    for (int dy = -grow; dy <= grow; dy++) {
      for (int dx = -grow; dx <= grow; dx++) {
        int sx = (int) Math.floor((x + dx) / g.getWidth() * srcW);
        int sy = (int) Math.floor((y + dy) / g.getHeight() * srcH);
        if (sx >= 0 && sx < srcW && sy >= 0 && sy < srcH) {
          int at = ((top + sy) * src.getWidth() + left + sx) * 4 + 3;
          alpha = Math.max(alpha, src.getPixels()[at] & 0xFF);
        }
      }
    }
    return alpha;
  }
}
