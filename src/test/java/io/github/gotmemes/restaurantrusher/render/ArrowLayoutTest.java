package io.github.gotmemes.restaurantrusher.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ArrowLayoutTest {

  private static final float W = 480;
  private static final float H = 270;
  private static final float MARGIN = 20;
  private static final float GAP = 18;

  /** Corner radius of the rounded track. */
  private static final float R = 24;

  private static List<ArrowLayout.Placed> layout(
      float ox, float oy, ArrowLayout.Target... targets) {
    return squareLayout(ox, oy, List.of(targets), null);
  }

  /** One frame on a square-cornered track, with no memory of earlier frames. */
  private static List<ArrowLayout.Placed> squareLayout(
      float ox, float oy, List<ArrowLayout.Target> targets, List<float[]> labelHalfs) {
    return ArrowLayout.layout(
        ArrowLayout.track(W, H, MARGIN, 0), ox, oy, targets, GAP, labelHalfs, null);
  }

  @Test
  void onScreenTargetGetsALabelInPlace() {
    ArrowLayout.Placed p = layout(240, 135, ArrowLayout.Target.point(100, 80)).get(0);
    assertTrue(p.onScreen());
    assertEquals(100, p.x(), 1e-4);
    assertEquals(80, p.y(), 1e-4);
  }

  @Test
  void customerBelowTheScreenGetsABottomArrowPointingDown() {
    // The usual case: seated behind the chef, projected below the bottom edge.
    ArrowLayout.Placed p = layout(240, 150, ArrowLayout.Target.point(240, 600)).get(0);
    assertFalse(p.onScreen());
    assertEquals(240, p.x(), 1e-3);
    assertEquals(H - MARGIN, p.y(), 1e-3);
    assertEquals(Math.PI / 2, p.angle(), 1e-4);
  }

  @Test
  void customerBehindTheCameraPlaneUsesItsDirection() {
    // Behind the camera and below: view-space direction (0, +1) on screen, so the bottom edge.
    ArrowLayout.Placed p = layout(240, 150, ArrowLayout.Target.behind(0.2f, 1f)).get(0);
    assertFalse(p.onScreen());
    assertEquals(H - MARGIN, p.y(), 1e-3);
    assertTrue(p.x() > 240, "leans right with the direction");
  }

  @Test
  void rayIsClippedAtTheFirstEdgeItCrosses() {
    // From (240,135) towards (1000,1000): the bottom edge (y = 250) comes before the right one.
    ArrowLayout.Placed p = layout(240, 135, ArrowLayout.Target.point(1000, 1000)).get(0);
    float t = (H - MARGIN - 135) / (1000f - 135);
    assertEquals(240 + t * (1000 - 240), p.x(), 1e-2);
    assertEquals(H - MARGIN, p.y(), 1e-3);
  }

  @Test
  void originOffScreenIsPulledInside() {
    ArrowLayout.Placed p = layout(-50, 135, ArrowLayout.Target.point(240, 900)).get(0);
    assertFalse(p.onScreen());
    assertTrue(p.x() >= MARGIN && p.x() <= W - MARGIN);
    assertEquals(H - MARGIN, p.y(), 1e-3);
  }

  @Test
  void arrowsOnTheSameSpotArePushedApart() {
    List<ArrowLayout.Placed> ps =
        layout(
            240,
            135,
            ArrowLayout.Target.point(240, 700),
            ArrowLayout.Target.point(241, 700),
            ArrowLayout.Target.point(239, 700));
    for (int i = 0; i < ps.size(); i++) {
      for (int j = i + 1; j < ps.size(); j++) {
        float d = Math.abs(ps.get(i).x() - ps.get(j).x()) + Math.abs(ps.get(i).y() - ps.get(j).y());
        assertTrue(d >= GAP - 1e-3, "arrows " + i + " and " + j + " are " + d + " apart");
      }
      assertEquals(H - MARGIN, ps.get(i).y(), 1e-3, "still on the bottom edge");
      assertEquals(Math.PI / 2, ps.get(i).angle(), 0.01, "still pointing down");
    }
  }

  @Test
  void labelsSpaceTheirArrowsAndTheGroupStaysCentred() {
    // "29s" and "#1 51s" under the same spot: labels 20 and 30 px half-wide.
    List<ArrowLayout.Placed> ps =
        squareLayout(
            240,
            135,
            List.of(ArrowLayout.Target.point(240, 700), ArrowLayout.Target.point(240, 700)),
            List.of(new float[] {20, 6}, new float[] {30, 6}));
    float a = ps.get(0).x();
    float b = ps.get(1).x();
    assertTrue(Math.abs(a - b) >= 20 + 30 + 4 - 1e-3, "labels don't overlap: " + a + ", " + b);
    assertEquals(240, (a + b) / 2, 1e-3, "pair centred where both point");
  }

  @Test
  void edgeLabelSitsInsideTheArrow() {
    ArrowLayout.Placed p = layout(240, 150, ArrowLayout.Target.point(240, 600)).get(0);
    float[] at = ArrowLayout.labelCentre(p, 8, 15, 6, W, H);
    assertEquals(240, at[0], 1e-3);
    assertTrue(at[1] < p.y() - 8 - 6, "above the arrow: " + at[1]);
  }

  @Test
  void labelIsKeptOnScreen() {
    ArrowLayout.Placed p = layout(240, 135, ArrowLayout.Target.point(-500, 135)).get(0);
    float[] at = ArrowLayout.labelCentre(p, 8, 30, 6, W, H);
    assertTrue(at[0] - 30 >= 0, "left edge on screen: " + at[0]);
  }

  // --- rounded track --------------------------------------------------------------------------

  private static ArrowLayout.Track roundTrack() {
    return ArrowLayout.track(W, H, MARGIN, R);
  }

  @Test
  void trackPointsAndParamsAgreeAllTheWayRound() {
    ArrowLayout.Track t = roundTrack();
    float p = t.perimeter();
    float[] prev = t.point(0);
    for (float s = 0.5f; s < p; s += 0.5f) {
      float[] xy = t.point(s);
      assertEquals(s, t.param(xy[0], xy[1]), 1e-2, "param(point(" + s + "))");
      float step = (float) Math.hypot(xy[0] - prev[0], xy[1] - prev[1]);
      assertTrue(step <= 0.5f + 1e-3, "the track is continuous at " + s + ": step " + step);
      float[] tan = t.tangent(s);
      assertEquals(1, Math.hypot(tan[0], tan[1]), 1e-4, "unit tangent at " + s);
      prev = xy;
    }
    assertEquals(
        2 * (W - 2 * MARGIN - 2 * R) + 2 * (H - 2 * MARGIN - 2 * R) + 2 * Math.PI * R, p, 1e-2);
  }

  @Test
  void rayIntoACornerLeavesThroughItsArc() {
    ArrowLayout.Track t = roundTrack();
    // Straight at the bottom-right corner of the inset rectangle, which the arc cuts off.
    float[] e = t.exit(240, 135, W - MARGIN - 240, H - MARGIN - 135);
    float cx = W - MARGIN - R;
    float cy = H - MARGIN - R;
    assertEquals(R, Math.hypot(e[0] - cx, e[1] - cy), 1e-3, "on the arc: " + e[0] + ", " + e[1]);
    assertTrue(e[0] > cx && e[1] > cy, "in the bottom-right quarter");
  }

  /**
   * Two customers a few degrees apart, swept from the bottom edge round the bottom-right corner to
   * the right edge in 0.1° steps: their arrows and labels must slide, never jump. The old square
   * track jumped about 11 px at the diagonal, when the label extent along the edge flipped from
   * half-width to half-height.
   */
  @Test
  void sweepingRoundACornerNeverJumps() {
    ArrowLayout.Track t = roundTrack();
    ArrowMotion motion = new ArrowMotion();
    List<float[]> halfs = List.of(new float[] {20, 6}, new float[] {14, 6});
    float[][] prev = null;
    for (double deg = 70; deg >= -10; deg -= 0.1) {
      List<ArrowLayout.Target> targets = List.of(direction(deg), direction(deg + 3));
      List<ArrowLayout.Placed> ps =
          motion.update(t, 240, 150, targets, new int[] {1, 2}, GAP, halfs, 0.016f, 0);
      float[][] now = new float[4][];
      for (int i = 0; i < 2; i++) {
        ArrowLayout.Placed p = ps.get(i);
        assertFalse(p.onScreen());
        now[i] = new float[] {p.x(), p.y()};
        now[2 + i] = ArrowLayout.labelCentre(p, 8, halfs.get(i)[0], halfs.get(i)[1], W, H);
      }
      if (prev != null) {
        for (int k = 0; k < 4; k++) {
          double step = Math.hypot(now[k][0] - prev[k][0], now[k][1] - prev[k][1]);
          assertTrue(
              step < 1.5,
              (k < 2 ? "arrow " : "label ") + (k % 2) + " jumped " + step + " px at " + deg + "°");
        }
      }
      prev = now;
    }
  }

  private static ArrowLayout.Target direction(double deg) {
    double rad = Math.toRadians(deg);
    return ArrowLayout.Target.point(
        240 + 2000 * (float) Math.cos(rad), 150 + 2000 * (float) Math.sin(rad));
  }

  @Test
  void clusterAcrossTheTrackStartIsSpreadAsOne() {
    // The track starts at the left end of the top edge (x = MARGIN + R). Two customers straight
    // up from there sit either side of that point and must still push each other apart.
    ArrowLayout.Track t = roundTrack();
    float seamX = MARGIN + R;
    List<ArrowLayout.Placed> ps =
        ArrowLayout.layout(
            t,
            seamX,
            135,
            List.of(
                ArrowLayout.Target.point(seamX - 2, -1000),
                ArrowLayout.Target.point(seamX + 2, -1000)),
            GAP,
            List.of(new float[] {20, 6}, new float[] {20, 6}),
            null);
    float along = Math.abs(ArrowMotion.wrapDelta(ps.get(0).s() - ps.get(1).s(), t.perimeter()));
    assertTrue(along >= 20 + 20 + 4 - 1e-2, "labels don't overlap along the track: " + along);
    float mid =
        ps.get(0).s() + ArrowMotion.wrapDelta(ps.get(1).s() - ps.get(0).s(), t.perimeter()) / 2;
    assertEquals(
        0, ArrowMotion.wrapDelta(mid, t.perimeter()), 0.5, "pair centred on where both point");
  }

  @Test
  void neighboursSwapOnlyOnceTheyHaveReallyCrossed() {
    ArrowLayout.Track t = roundTrack();
    ArrowMotion motion = new ArrowMotion();
    int[] keys = {1, 2};
    float[] x = frame(motion, t, keys, 230, 250);
    assertTrue(x[0] < x[1], "A starts left of B");
    x = frame(motion, t, keys, 262, 250); // A's exit is now ~2.4 px right of B's
    assertTrue(x[0] < x[1], "a small crossing keeps the order: " + x[0] + ", " + x[1]);
    x = frame(motion, t, keys, 310, 250); // ~12 px
    assertTrue(x[0] > x[1], "a real crossing swaps them: " + x[0] + ", " + x[1]);
  }

  private static float[] frame(
      ArrowMotion motion, ArrowLayout.Track t, int[] keys, float ax, float bx) {
    List<ArrowLayout.Placed> ps =
        motion.update(
            t,
            240,
            135,
            List.of(ArrowLayout.Target.point(ax, 700), ArrowLayout.Target.point(bx, 700)),
            keys,
            GAP,
            null,
            0.016f,
            0);
    return new float[] {ps.get(0).x(), ps.get(1).x()};
  }

  @Test
  void onScreenLabelsHaveHysteresisAtTheEdge() {
    ArrowLayout.Track t = roundTrack();
    ArrowMotion motion = new ArrowMotion();
    assertFalse(onScreen(motion, t, MARGIN + 3), "3 px inside: still an arrow when it was one");
    assertTrue(onScreen(motion, t, MARGIN + 10), "10 px inside: a label");
    assertTrue(onScreen(motion, t, MARGIN + 3), "3 px inside: still a label when it was one");
    assertFalse(onScreen(motion, t, MARGIN - 1), "outside the track: an arrow");
  }

  private static boolean onScreen(ArrowMotion motion, ArrowLayout.Track t, float x) {
    return motion
        .update(
            t,
            240,
            135,
            List.of(ArrowLayout.Target.point(x, 135)),
            new int[] {7},
            GAP,
            null,
            0.016f,
            0)
        .get(0)
        .onScreen();
  }
}
