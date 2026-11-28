package io.github.gotmemes.restaurantrusher.render;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.config.ArrowStyle;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import io.github.gotmemes.restaurantrusher.core.CustomerView;
import io.github.gotmemes.restaurantrusher.core.Labels;
import io.github.gotmemes.restaurantrusher.core.TrackerSnapshot;
import io.github.gotmemes.restaurantrusher.game.ChefLocator;
import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3x2fStack;
import org.polyfrost.compose.minecraft.canvas.InlinePolyCanvas;
import org.polyfrost.compose.render.RenderContext;

/**
 * Draws a marker for every waiting customer: an arrow on the screen edge pointing at customers off
 * screen (usually below it, behind your chef), with the label just inside it; customers on screen
 * get the label over their seat instead.
 *
 * <p>Labels and the smooth arrow are drawn with OneConfig's renderer through PolyCompose's {@link
 * InlinePolyCanvas} (OneConfig 1.9.5+), in the "Label Style" options. If that ever fails, the
 * element falls back to plain vanilla drawing for the rest of the session.
 *
 * <p>Registered before vanilla's chat element, so F1 hides it with the rest of the HUD.
 */
public final class ArrowHud implements HudElement {

  public static final ArrowHud INSTANCE = new ArrowHud();

  private static final Identifier ARROW =
      Identifier.fromNamespaceAndPath(RestaurantRusherClient.MOD_ID, "arrow");
  private static final int ARROW_SIZE = 16;

  /** Labels float this far above the seat indicator (blocks). */
  private static final double LABEL_LIFT = 0.6;

  /** The track's corners are rounded by this many arrow radii, so arrows glide round them. */
  private static final float CORNER_RADII = 3;

  // The fallback label's backdrop: colour, padding beside the text, and its extent above and below
  // the label's centre (GUI pixels before the label scale).
  private static final int BACKDROP = 0x90000000;
  private static final int BACKDROP_PAD_X = 2;
  private static final int BACKDROP_TOP = 6;
  private static final int BACKDROP_BOTTOM = 5;

  /** One drawn marker, kept for the game test. */
  public record Drawn(
      int seatId, boolean onScreen, float x, float y, float angle, String text, int rgb) {}

  /** What to draw for one customer this frame. */
  private record Marker(
      boolean onScreen,
      float x,
      float y,
      float angle,
      float labelX,
      float labelY,
      String text,
      int argb) {}

  private final ScreenProjector projector = new ScreenProjector();
  private final ArrowMotion motion = new ArrowMotion();
  private volatile List<Drawn> lastFrame = List.of();
  private volatile long calls;
  private long lastNanos;
  private volatile boolean canvasBroken;
  private volatile long canvasFrames;

  private ArrowHud() {}

  /** The markers drawn the last time this element ran. */
  public List<Drawn> lastFrame() {
    return lastFrame;
  }

  /** How many times this element has run; vanilla skips it entirely under F1. */
  public long calls() {
    return calls;
  }

  /** True once a frame has been drawn with OneConfig's renderer and it has never failed. */
  public boolean usedOneConfigRenderer() {
    return !canvasBroken && canvasFrames > 0;
  }

  @Override
  public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
    calls++;
    long nanos = Util.getNanos();
    float dt = lastNanos == 0 ? 0 : (nanos - lastNanos) / 1e9f;
    lastNanos = nanos;

    Minecraft mc = Minecraft.getInstance();
    TrackerSnapshot snap = RestaurantRusherClient.tracker().snapshot();
    // No F1 check: vanilla doesn't run this element at all while the HUD is hidden.
    if (!RestaurantRusherConfig.showArrows
        || mc.level == null
        || !snap.active()
        || snap.customers().isEmpty()) {
      lastFrame = List.of();
      motion.reset();
      return;
    }
    double now = RestaurantRusherClient.now();
    int width = g.guiWidth();
    int height = g.guiHeight();
    Camera camera = mc.gameRenderer.mainCamera();
    projector.begin(camera, width, height);

    // The chef where it is drawn this frame (the same partial tick as the camera), not its
    // last tick position: that one steps 20 times a second and swings every arrow with it.
    boolean originKnown = false;
    float ox = 0;
    float oy = 0;
    Entity chef = ChefLocator.ownChef(mc);
    if (chef != null) {
      Vec3 pos = chef.getPosition(camera.getCameraEntityPartialTicks(deltaTracker));
      ArrowLayout.Target c = projector.project(pos.x, pos.y + 1.0, pos.z);
      if (c.inFront()) {
        originKnown = true;
        ox = c.x();
        oy = c.y();
      }
    }
    float[] origin = motion.origin(originKnown, ox, oy, width, height);

    boolean useCanvas = !canvasBroken;
    LabelStyle style = LabelStyle.fromConfig();
    float arrowScale = RestaurantRusherConfig.arrowScale;
    float radius = ARROW_SIZE / 2f * arrowScale;
    Font font = mc.font;
    List<CustomerView> customers = snap.customers();
    int n = customers.size();
    List<ArrowLayout.Target> targets = new ArrayList<>(n);
    List<String> texts = new ArrayList<>(n);
    List<float[]> halfs = new ArrayList<>(n);
    int[] keys = new int[n];
    for (int i = 0; i < n; i++) {
      CustomerView c = customers.get(i);
      targets.add(projector.project(c.x(), c.y() + LABEL_LIFT, c.z()));
      String text = Labels.label(c, now, RestaurantRusherConfig.showOrderSeconds);
      texts.add(text);
      halfs.add(
          useCanvas
              ? MarkerPainter.labelHalfs(text, style)
              : vanillaLabelHalfs(font, text, style.scale()));
      keys[i] = c.seatId();
    }
    ArrowLayout.Track track =
        ArrowLayout.track(
            width, height, RestaurantRusherConfig.edgeMargin + radius, CORNER_RADII * radius);
    List<ArrowLayout.Placed> placed =
        motion.update(
            track,
            origin[0],
            origin[1],
            targets,
            keys,
            2 * radius + 2,
            halfs,
            dt,
            RestaurantRusherConfig.arrowSmoothing / 1000f);

    List<Marker> markers = new ArrayList<>(placed.size());
    List<Drawn> drawn = new ArrayList<>(placed.size());
    for (ArrowLayout.Placed p : placed) {
      if (p.onScreen() && !RestaurantRusherConfig.showOnScreenLabels) {
        continue;
      }
      CustomerView c = customers.get(p.index());
      String text = texts.get(p.index());
      int argb = 0xFF000000 | Labels.rgb(c, now);
      float[] half = halfs.get(p.index());
      float[] at = ArrowLayout.labelCentre(p, radius, half[0], half[1], width, height);
      markers.add(new Marker(p.onScreen(), p.x(), p.y(), p.angle(), at[0], at[1], text, argb));
      drawn.add(
          new Drawn(c.seatId(), p.onScreen(), p.x(), p.y(), p.angle(), text, argb & 0xFFFFFF));
    }

    boolean pixelArrows = RestaurantRusherConfig.arrowStyle == ArrowStyle.PIXEL;
    if (useCanvas) {
      if (pixelArrows) {
        spriteArrows(g, markers, arrowScale);
      }
      // The inline canvas works in framebuffer pixels; scale it so we can draw in GUI pixels.
      float guiScale = mc.getWindow().getGuiScale();
      try {
        InlinePolyCanvas.draw(
            g,
            canvas -> {
              RenderContext ctx = canvas.getContext();
              ctx.save();
              try {
                ctx.scale(guiScale, guiScale);
                for (Marker m : markers) {
                  if (!m.onScreen() && !pixelArrows) {
                    MarkerPainter.arrow(
                        ctx, m.x(), m.y(), m.angle(), ARROW_SIZE * arrowScale, m.argb(), style);
                  }
                  MarkerPainter.label(ctx, m.text(), m.labelX(), m.labelY(), m.argb(), style);
                }
              } finally {
                ctx.restore();
              }
              return Unit.INSTANCE;
            });
        canvasFrames++;
      } catch (Throwable t) {
        canvasBroken = true;
        RestaurantRusherClient.LOGGER.error(
            "OneConfig's renderer failed; arrow labels fall back to vanilla drawing", t);
        vanilla(g, font, markers, arrowScale, style.scale(), !pixelArrows);
      }
    } else {
      vanilla(g, font, markers, arrowScale, style.scale(), true);
    }
    lastFrame = List.copyOf(drawn);
  }

  /** The fallback: sprite arrows and plain text over a square backdrop. */
  private static void vanilla(
      GuiGraphicsExtractor g,
      Font font,
      List<Marker> markers,
      float arrowScale,
      float labelScale,
      boolean withArrows) {
    if (withArrows) {
      spriteArrows(g, markers, arrowScale);
    }
    for (Marker m : markers) {
      label(g, font, m.text(), m.labelX(), m.labelY(), m.argb(), labelScale);
    }
  }

  private static void spriteArrows(GuiGraphicsExtractor g, List<Marker> markers, float scale) {
    for (Marker m : markers) {
      if (!m.onScreen()) {
        arrow(g, m.x(), m.y(), m.angle(), m.argb(), scale);
      }
    }
  }

  /** The arrow sprite points right; rotate it to {@code angle} about its centre. */
  private static void arrow(
      GuiGraphicsExtractor g, float x, float y, float angle, int argb, float scale) {
    Matrix3x2fStack pose = g.pose();
    pose.pushMatrix();
    pose.translate(x, y);
    pose.rotate(angle);
    pose.scale(scale);
    g.blitSprite(
        RenderPipelines.GUI_TEXTURED,
        ARROW,
        -ARROW_SIZE / 2,
        -ARROW_SIZE / 2,
        ARROW_SIZE,
        ARROW_SIZE,
        argb);
    pose.popMatrix();
  }

  /** {half width, half height} of {@link #label}'s backdrop (its taller half), in GUI pixels. */
  private static float[] vanillaLabelHalfs(Font font, String text, float scale) {
    return new float[] {(font.width(text) / 2f + BACKDROP_PAD_X) * scale, BACKDROP_TOP * scale};
  }

  /** Text centred on (cx, cy) over a translucent backdrop, so it reads on any floor. */
  private static void label(
      GuiGraphicsExtractor g, Font font, String text, float cx, float cy, int argb, float scale) {
    Matrix3x2fStack pose = g.pose();
    pose.pushMatrix();
    pose.translate(cx, cy);
    pose.scale(scale);
    int half = font.width(text) / 2;
    g.fill(-half - BACKDROP_PAD_X, -BACKDROP_TOP, half + BACKDROP_PAD_X, BACKDROP_BOTTOM, BACKDROP);
    g.centeredText(font, text, 0, -font.lineHeight / 2, argb);
    pose.popMatrix();
  }
}
