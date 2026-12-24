package io.github.gotmemes.restaurantrusher.render;

import io.github.gotmemes.restaurantrusher.RestaurantRusherClient;
import io.github.gotmemes.restaurantrusher.config.ArrowFilter;
import io.github.gotmemes.restaurantrusher.config.ArrowStyle;
import io.github.gotmemes.restaurantrusher.config.RestaurantRusherConfig;
import io.github.gotmemes.restaurantrusher.core.CustomerView;
import io.github.gotmemes.restaurantrusher.core.Labels;
import io.github.gotmemes.restaurantrusher.core.Phase;
import io.github.gotmemes.restaurantrusher.core.PlateMatch;
import io.github.gotmemes.restaurantrusher.core.TrackerSnapshot;
import io.github.gotmemes.restaurantrusher.core.UrgencyColours;
import io.github.gotmemes.restaurantrusher.game.ChefLocator;
import java.util.ArrayList;
import java.util.Comparator;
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
 * <p>In first person (Mineplex's preference; the camera is your own player) the arrows sit on a
 * ring around the crosshair instead, each pointing the way to turn ({@link Bearing}: top = ahead,
 * bottom = behind you), with the label outside it; seat labels can shrink with distance.
 *
 * <p>"Show Off-Screen Arrows For" ({@link ArrowFilter}) picks which off-screen customers get an
 * arrow and its label, by urgency, by the plate you hold or because they are waiting to order, in
 * both modes; the labels over seats on screen stay. "Show Alongside Matching Order" picks the same
 * way who keeps both when the plate you hold matches someone else ({@link PlateMatch}).
 *
 * <p>Markers are drawn farthest first, so where labels overlap the nearest customer's is on top.
 *
 * <p>Labels and the smooth arrow are drawn with OneConfig's renderer through PolyCompose's {@link
 * InlinePolyCanvas}, in the "Label Style" options. If that ever fails, the element falls back to
 * plain vanilla drawing for the rest of the session.
 *
 * <p>Registered right after vanilla's misc overlays, so the crosshair, hotbar and the rest of the
 * HUD draw over the markers, and F1 hides them all.
 */
public final class ArrowHud implements HudElement {

  public static final ArrowHud INSTANCE = new ArrowHud();

  private static final Identifier ARROW =
      Identifier.fromNamespaceAndPath(RestaurantRusherClient.MOD_ID, "arrow");
  private static final int ARROW_SIZE = 16;

  /** The track's corners are rounded by this many arrow radii, so arrows glide round them. */
  private static final float CORNER_RADII = 3;

  // The fallback label's backdrop: colour, padding beside the text, and its extent above and below
  // the label's centre (GUI pixels before the label scale).
  private static final int BACKDROP = 0x80000000;
  private static final int BACKDROP_PAD_X = 2;
  private static final int BACKDROP_TOP = 6;
  private static final int BACKDROP_BOTTOM = 5;

  /**
   * In first person, a seat label's scale is {@code sqrt(DISTANCE_REF / distance)} (blocks), within
   * {@link #DISTANCE_MIN}..{@link #DISTANCE_MAX}. Customers sit 4–35 blocks from your eyes (median
   * 20, 12 Dec Peppermint round); the square root spreads the sizes over that whole range (5 blocks
   * 1.5×, 12 1×, 20 0.77×, 33 0.6×) instead of flooring everything past arm's length.
   */
  private static final float DISTANCE_REF = 12;

  private static final float DISTANCE_MIN = 0.6f;
  private static final float DISTANCE_MAX = 1.5f;

  /**
   * One drawn marker, kept for the game test; {@code argb} is its colour and {@code scale} its
   * label's text scale.
   */
  public record Drawn(
      int seatId,
      boolean onScreen,
      float x,
      float y,
      float angle,
      String text,
      int argb,
      float scale) {}

  /**
   * What to draw for one customer this frame. A {@code zoomed} label is scaled by distance, so it
   * is drawn at {@code zoom} times its style's scale without moving onto whole pixels.
   */
  private record Marker(
      boolean onScreen,
      float x,
      float y,
      float angle,
      float labelX,
      float labelY,
      String text,
      int argb,
      LabelStyle style,
      boolean zoomed,
      float zoom) {

    float scale() {
      return style.scale() * zoom;
    }
  }

  private final ScreenProjector projector = new ScreenProjector();
  private final ArrowMotion motion = new ArrowMotion();
  private volatile List<Drawn> lastFrame = List.of();
  private volatile long calls;
  private volatile boolean lastRing;
  private long lastNanos;
  private volatile boolean canvasBroken;
  private volatile long canvasFrames;

  /** Whether the last frame laid the arrows out on the first-person ring. */
  private boolean ringMode;

  private ArrowHud() {}

  /** The markers drawn the last time this element ran. */
  public List<Drawn> lastFrame() {
    return lastFrame;
  }

  /** How many times this element has run; vanilla skips it entirely under F1. */
  public long calls() {
    return calls;
  }

  /** True if the last frame drew first person's ring around the crosshair. */
  public boolean lastFrameRing() {
    return lastRing;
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
    if (!RestaurantRusherConfig.modEnabled
        || !RestaurantRusherConfig.showArrows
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
    float partial = camera.getCameraEntityPartialTicks(deltaTracker);

    // Mineplex's first-person preference leaves the camera on your own player; otherwise it is on
    // the overhead rig over your chef. Switching drops the easing, so nothing glides between the
    // ring and the edge.
    Entity player = mc.player;
    boolean ring = player != null && mc.getCameraEntity() == player;
    if (ring != ringMode) {
      motion.reset();
      ringMode = ring;
    }

    boolean useCanvas = !canvasBroken;
    float guiScale = mc.getWindow().getGuiScale();
    LabelStyle configured = LabelStyle.fromConfig();
    LabelStyle style = configured.crisp(guiScale);
    float arrowScale = RestaurantRusherConfig.arrowScale;
    float radius = ARROW_SIZE / 2f * arrowScale;
    Font font = mc.font;
    UrgencyColours colours = RestaurantRusherConfig.urgencyColours();
    PlateMatch match = RestaurantRusherClient.plateMatch(snap, now);
    Labels.Highlight highlight = RestaurantRusherConfig.highlight(match);

    float ox;
    float oy;
    ArrowLayout.Track track;
    ArrowLayout.Track view;
    Vec3 me = null;
    if (ring) {
      // The ring is laid out from its exact centre: only a ray from there leaves at the bearing.
      ox = width / 2f;
      oy = height / 2f;
      track = ArrowLayout.Track.ring(ox, oy, RestaurantRusherConfig.ringRadius);
      view = ArrowLayout.track(width, height, RestaurantRusherConfig.edgeMargin + radius, 0);
      me = player.getPosition(partial);
    } else {
      // The chef where it is drawn this frame (the same partial tick as the camera), not its
      // last tick position: that one steps 20 times a second and swings every arrow with it.
      boolean originKnown = false;
      float cx = 0;
      float cy = 0;
      Entity chef = ChefLocator.ownChef(mc);
      if (chef != null) {
        Vec3 pos = chef.getPosition(partial);
        ArrowLayout.Target c = projector.project(pos.x, pos.y + 1.0, pos.z);
        if (c.inFront()) {
          originKnown = true;
          cx = c.x();
          cy = c.y();
        }
      }
      float[] origin = motion.origin(originKnown, cx, cy, width, height);
      ox = origin[0];
      oy = origin[1];
      track =
          ArrowLayout.track(
              width, height, RestaurantRusherConfig.edgeMargin + radius, CORNER_RADII * radius);
      view = track;
    }

    List<CustomerView> customers = snap.customers();
    int n = customers.size();
    List<ArrowLayout.Target> targets = new ArrayList<>(n);
    List<String> texts = new ArrayList<>(n);
    List<float[]> halfs = new ArrayList<>(n);
    int[] keys = new int[n];
    for (int i = 0; i < n; i++) {
      CustomerView c = customers.get(i);
      ArrowLayout.Target t =
          projector.project(c.x(), c.y() + RestaurantRusherConfig.labelHeight, c.z());
      if (ring) {
        float[] dir = Bearing.screenDir(c.x() - me.x, c.z() - me.z, camera.yRot());
        t = ArrowLayout.Target.bearing(t.inFront(), t.x(), t.y(), dir[0], dir[1]);
      }
      targets.add(t);
      String text = Labels.label(c, now, RestaurantRusherConfig.showOrderSeconds);
      texts.add(text);
      halfs.add(halfs(useCanvas, font, text, style));
      keys[i] = c.seatId();
    }
    List<ArrowLayout.Placed> placed =
        motion.update(
            track,
            view,
            ox,
            oy,
            targets,
            keys,
            2 * radius + 2,
            halfs,
            dt,
            RestaurantRusherConfig.arrowSmoothing / 1000f);

    boolean scaleByDistance = ring && RestaurantRusherConfig.scaleLabelsByDistance;
    ArrowFilter offScreen = ArrowFilter.of(RestaurantRusherConfig.arrowsFor);
    ArrowFilter others = ArrowFilter.ofOthers(RestaurantRusherConfig.othersShown);
    Vec3 eye = camera.position();
    placed.sort(
        Comparator.comparingDouble(
                (ArrowLayout.Placed p) -> labelDistance(eye, customers.get(p.index())))
            .reversed());
    List<Marker> markers = new ArrayList<>(placed.size());
    List<Drawn> drawn = new ArrayList<>(placed.size());
    for (ArrowLayout.Placed p : placed) {
      CustomerView c = customers.get(p.index());
      boolean isNew = c.phase() == Phase.WAITING;
      // Filtered after layout, so a hidden arrow keeps its place: one that turns red shows up
      // where it would have been, and the others don't move to make room.
      if (p.onScreen()
          ? !RestaurantRusherConfig.showOnScreenLabels
          : !offScreen.shows(c.urgency(now), match.seatIds().contains(c.seatId()), isNew)) {
        continue;
      }
      if (match.excludes(c) && !others.shows(c.urgency(now), false, isNew)) {
        continue;
      }
      String text = texts.get(p.index());
      int argb = Labels.argb(c, now, colours, highlight);
      LabelStyle st = style;
      float[] half = halfs.get(p.index());
      boolean zoomed = p.onScreen() && scaleByDistance;
      float zoom = 1;
      if (zoomed) {
        st = configured;
        zoom = distanceScale(labelDistance(eye, c));
        half = halfs(useCanvas, font, text, st.withScale(zoom));
      }
      float[] at =
          ring && !p.onScreen()
              ? ArrowLayout.ringLabelCentre(p, radius, half[0], half[1], width, height)
              : ArrowLayout.labelCentre(p, radius, half[0], half[1], width, height);
      Marker m =
          new Marker(
              p.onScreen(), p.x(), p.y(), p.angle(), at[0], at[1], text, argb, st, zoomed, zoom);
      markers.add(m);
      drawn.add(
          new Drawn(c.seatId(), p.onScreen(), p.x(), p.y(), p.angle(), text, argb, m.scale()));
    }

    boolean pixelArrows = RestaurantRusherConfig.arrowStyle == ArrowStyle.PIXEL;
    if (useCanvas) {
      if (pixelArrows) {
        spriteArrows(g, markers, arrowScale);
      }
      try {
        InlinePolyCanvas.draw(
            g,
            canvas -> {
              RenderContext ctx = canvas.getContext();
              ctx.save();
              try {
                // The inline canvas works in framebuffer pixels; scale it so we can draw in GUI
                // pixels.
                ctx.scale(guiScale, guiScale);
                for (Marker m : markers) {
                  if (!m.onScreen() && !pixelArrows) {
                    MarkerPainter.arrow(
                        ctx, m.x(), m.y(), m.angle(), ARROW_SIZE * arrowScale, m.argb(), style);
                  }
                  if (m.zoomed()) {
                    MarkerPainter.zoomedLabel(
                        ctx, m.text(), m.labelX(), m.labelY(), m.argb(), m.style(), m.zoom());
                  } else {
                    MarkerPainter.label(
                        ctx, m.text(), m.labelX(), m.labelY(), m.argb(), m.style(), guiScale);
                  }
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
        vanilla(g, font, markers, arrowScale, !pixelArrows);
      }
    } else {
      vanilla(g, font, markers, arrowScale, true);
    }
    lastRing = ring;
    lastFrame = List.copyOf(drawn);
  }

  /** Blocks from {@code eye} to the point over the seat where the customer's label floats. */
  private static double labelDistance(Vec3 eye, CustomerView c) {
    return eye.distanceTo(new Vec3(c.x(), c.y() + RestaurantRusherConfig.labelHeight, c.z()));
  }

  /** A first-person seat label's scale factor at {@code distance} blocks. */
  static float distanceScale(double distance) {
    return ArrowLayout.clamp(
        (float) Math.sqrt(DISTANCE_REF / Math.max(distance, 0.1)), DISTANCE_MIN, DISTANCE_MAX);
  }

  private static float[] halfs(boolean useCanvas, Font font, String text, LabelStyle st) {
    return useCanvas
        ? MarkerPainter.labelHalfs(text, st)
        : vanillaLabelHalfs(font, text, st.scale());
  }

  /** The fallback: sprite arrows and plain text over a square backdrop. */
  private static void vanilla(
      GuiGraphicsExtractor g,
      Font font,
      List<Marker> markers,
      float arrowScale,
      boolean withArrows) {
    if (withArrows) {
      spriteArrows(g, markers, arrowScale);
    }
    for (Marker m : markers) {
      label(g, font, m.text(), m.labelX(), m.labelY(), m.argb(), m.scale());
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
