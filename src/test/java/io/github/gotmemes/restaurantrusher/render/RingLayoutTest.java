package io.github.gotmemes.restaurantrusher.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** First person: {@link Bearing} and the ring around the crosshair ({@link ArrowLayout}). */
class RingLayoutTest {

  private static final float W = 480;
  private static final float H = 270;
  private static final float CX = W / 2;
  private static final float CY = H / 2;
  private static final float RING = 56;
  private static final float GAP = 18;

  private static final ArrowLayout.Track RING_TRACK = ArrowLayout.Track.ring(CX, CY, RING);
  private static final ArrowLayout.Track SCREEN = ArrowLayout.track(W, H, 20, 0);

  private static void assertDir(float x, float y, float[] dir) {
    assertEquals(x, dir[0], 1e-4, "x");
    assertEquals(y, dir[1], 1e-4, "y");
  }

  @Test
  void bearingFollowsTheYaw() {
    // Yaw 0 faces +z (south): +z is ahead, -x (west) is on your right, -z behind.
    assertDir(0, -1, Bearing.screenDir(0, 5, 0));
    assertDir(1, 0, Bearing.screenDir(-5, 0, 0));
    assertDir(-1, 0, Bearing.screenDir(5, 0, 0));
    assertDir(0, 1, Bearing.screenDir(0, -5, 0));
    // Yaw 90 faces -x (west): west is ahead, north (-z) on your right.
    assertDir(0, -1, Bearing.screenDir(-5, 0, 90));
    assertDir(1, 0, Bearing.screenDir(0, -5, 90));
    // Yaw 180 faces north; a full turn is the same direction.
    assertDir(0, -1, Bearing.screenDir(0, -3, 180));
    assertDir(0, -1, Bearing.screenDir(0, 3, 360));
    assertDir(0, 0, Bearing.screenDir(0, 0, 45));
  }

  @Test
  void ringIsACircleAroundTheCrosshair() {
    assertEquals(2 * Math.PI * RING, RING_TRACK.perimeter(), 1e-2);
    for (int i = 0; i < 16; i++) {
      float[] p = RING_TRACK.point(RING_TRACK.perimeter() * i / 16);
      assertEquals(RING, Math.hypot(p[0] - CX, p[1] - CY), 1e-3, "point " + i);
    }
  }

  private static ArrowLayout.Placed ring(ArrowLayout.Target t) {
    return ArrowLayout.layout(RING_TRACK, SCREEN, CX, CY, List.of(t), GAP, null, null).get(0);
  }

  /** Off-screen targets go round the ring at their bearing: ahead top, behind bottom. */
  @Test
  void ringArrowsPointWhereToTurn() {
    float[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}, {0.6f, 0.8f}};
    for (float[] d : dirs) {
      // Projected off the top of the screen (looking down at a station), or behind the camera:
      // only the bearing counts.
      for (ArrowLayout.Target t :
          List.of(
              ArrowLayout.Target.bearing(true, CX, -400, d[0], d[1]),
              ArrowLayout.Target.bearing(false, 0, 0, d[0], d[1]))) {
        ArrowLayout.Placed p = ring(t);
        assertFalse(p.onScreen());
        assertEquals(RING, Math.hypot(p.x() - CX, p.y() - CY), 1e-2);
        assertEquals(d[0] * RING, p.x() - CX, 0.05, "x for " + d[0] + "," + d[1]);
        assertEquals(d[1] * RING, p.y() - CY, 0.05, "y for " + d[0] + "," + d[1]);
        assertEquals(Math.atan2(d[1], d[0]), p.angle(), 1e-4);
      }
    }
  }

  /** On screen is the screen's call, not the ring's: a seat far outside the ring gets its label. */
  @Test
  void viewDecidesOnScreen() {
    ArrowLayout.Placed p = ring(ArrowLayout.Target.bearing(true, 400, 60, 1, 0));
    assertTrue(p.onScreen());
    assertEquals(400, p.x(), 1e-4);
    // Off the edge of the screen it goes to the ring instead.
    assertFalse(ring(ArrowLayout.Target.bearing(true, 470, 60, 1, 0)).onScreen());
  }

  @Test
  void ringLabelsSitOutsideTheirArrow() {
    float halfW = 14;
    float halfH = 5;
    for (float[] d : new float[][] {{0, -1}, {1, 0}, {0, 1}, {-0.7f, 0.7f}}) {
      ArrowLayout.Placed p = ring(ArrowLayout.Target.bearing(false, 0, 0, d[0], d[1]));
      float[] at = ArrowLayout.ringLabelCentre(p, 8, halfW, halfH, W, H);
      double arrow = Math.hypot(p.x() - CX, p.y() - CY);
      double label = Math.hypot(at[0] - CX, at[1] - CY);
      assertTrue(label > arrow + 8, "label outside the arrow for " + d[0] + "," + d[1]);
    }
  }

  /** Neighbouring ring labels don't overlap; a crowd squeezes evenly instead of stacking. */
  @Test
  void ringSpreadsCrowdedArrows() {
    List<float[]> halfs = new ArrayList<>();
    List<ArrowLayout.Target> targets = new ArrayList<>();
    int n = 12; // more than the ring holds at full spacing
    for (int i = 0; i < n; i++) {
      targets.add(ArrowLayout.Target.bearing(false, 0, 0, 0.05f * i, 1)); // all nearly behind
      halfs.add(new float[] {18, 5});
    }
    List<ArrowLayout.Placed> placed =
        ArrowLayout.layout(RING_TRACK, SCREEN, CX, CY, targets, GAP, halfs, null);
    List<Float> s = new ArrayList<>();
    for (ArrowLayout.Placed p : placed) {
      s.add(p.s());
    }
    s.sort(null);
    float perimeter = RING_TRACK.perimeter();
    for (int i = 0; i < n; i++) {
      float next = i + 1 < n ? s.get(i + 1) : s.get(0) + perimeter;
      assertTrue(next - s.get(i) > 0.8f * perimeter / n, "gap " + i + ": " + (next - s.get(i)));
    }
  }

  @Test
  void edgeLayoutIsUnchangedWithoutADirection() {
    // A point target off the right edge still goes along the line from the origin.
    ArrowLayout.Track track = ArrowLayout.track(W, H, 20, 0);
    ArrowLayout.Placed p =
        ArrowLayout.layout(
                track, CX, CY, List.of(ArrowLayout.Target.point(900, CY)), GAP, null, null)
            .get(0);
    assertFalse(p.onScreen());
    assertEquals(0, p.angle(), 1e-4);
    assertEquals(W - 20, p.x(), 1e-3);
  }

  @Test
  void distanceScaleIsClampedAndContinuous() {
    assertEquals(1.0f, ArrowHud.distanceScale(12), 1e-6);
    assertEquals(1.5f, ArrowHud.distanceScale(2), 1e-6);
    assertEquals(0.6f, ArrowHud.distanceScale(60), 1e-6);
    // Real first-person distances (4-35 blocks) get visibly different sizes, not one floor.
    assertTrue(ArrowHud.distanceScale(6) >= ArrowHud.distanceScale(12) + 0.3f);
    assertTrue(ArrowHud.distanceScale(20) >= ArrowHud.distanceScale(32) + 0.1f);
    for (double d = 6; d < 32; d += 0.05) {
      float change = ArrowHud.distanceScale(d) - ArrowHud.distanceScale(d + 0.05);
      assertTrue(change > 0 && change < 0.01f, "a small change at " + d + ": " + change);
    }
  }
}
