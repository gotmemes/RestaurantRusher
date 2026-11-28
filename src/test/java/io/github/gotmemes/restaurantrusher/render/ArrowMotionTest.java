package io.github.gotmemes.restaurantrusher.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ArrowMotionTest {

  private static final float W = 480;
  private static final float H = 270;
  private static final float GAP = 18;
  private static final float TAU = 0.08f;
  private static final ArrowLayout.Track TRACK = ArrowLayout.track(W, H, 20, 24);

  private static ArrowLayout.Placed step(ArrowMotion m, ArrowLayout.Target t, float dt, float tau) {
    return step(m, 1, t, dt, tau);
  }

  private static ArrowLayout.Placed step(
      ArrowMotion m, int key, ArrowLayout.Target t, float dt, float tau) {
    return m.update(TRACK, 240, 135, List.of(t), new int[] {key}, GAP, null, dt, tau).get(0);
  }

  private static ArrowLayout.Placed exact(ArrowLayout.Target t) {
    return ArrowLayout.layout(TRACK, 240, 135, List.of(t), GAP, null, null).get(0);
  }

  @Test
  void firstFrameSnaps() {
    ArrowLayout.Target t = ArrowLayout.Target.point(200, 700);
    ArrowLayout.Placed p = step(new ArrowMotion(), t, 0.016f, TAU);
    assertEquals(exact(t).x(), p.x(), 1e-4);
    assertEquals(exact(t).angle(), p.angle(), 1e-6);
  }

  @Test
  void easingIsFrameRateIndependent() {
    ArrowLayout.Target from = ArrowLayout.Target.point(200, 700);
    ArrowLayout.Target to = ArrowLayout.Target.point(320, 700);
    ArrowMotion once = new ArrowMotion();
    step(once, from, 0, TAU);
    ArrowLayout.Placed a = step(once, to, 0.016f, TAU);
    ArrowMotion twice = new ArrowMotion();
    step(twice, from, 0, TAU);
    step(twice, to, 0.008f, TAU);
    ArrowLayout.Placed b = step(twice, to, 0.008f, TAU);
    assertEquals(a.x(), b.x(), 1e-3);
    assertEquals(a.angle(), b.angle(), 1e-5);
    assertTrue(a.x() > exact(from).x() && a.x() < exact(to).x(), "part of the way: " + a.x());
  }

  @Test
  void convergesOnTheTarget() {
    ArrowMotion m = new ArrowMotion();
    step(m, ArrowLayout.Target.point(200, 700), 0, TAU);
    ArrowLayout.Target to = ArrowLayout.Target.point(320, 700);
    ArrowLayout.Placed p = null;
    for (int i = 0; i < 120; i++) {
      p = step(m, to, 0.016f, TAU);
    }
    assertEquals(exact(to).x(), p.x(), 1e-2);
    assertEquals(exact(to).angle(), p.angle(), 1e-4);
  }

  @Test
  void zeroTauSnaps() {
    ArrowMotion m = new ArrowMotion();
    step(m, ArrowLayout.Target.point(200, 700), 0, 0);
    ArrowLayout.Target to = ArrowLayout.Target.point(320, 700);
    assertEquals(exact(to).x(), step(m, to, 0.016f, 0).x(), 1e-4);
  }

  @Test
  void longPausesAreClamped() {
    ArrowMotion m = new ArrowMotion();
    step(m, ArrowLayout.Target.point(200, 700), 0, TAU);
    ArrowLayout.Target to = ArrowLayout.Target.point(320, 700);
    float x = step(m, to, 5f, TAU).x();
    ArrowMotion ref = new ArrowMotion();
    step(ref, ArrowLayout.Target.point(200, 700), 0, TAU);
    assertEquals(
        step(ref, to, ArrowMotion.MAX_DT, TAU).x(), x, 1e-4, "a 5 s gap eases like MAX_DT");
  }

  @Test
  void wrapsTheShortWayAcrossTheTrackStart() {
    // The track starts at the left end of the top edge, x = 44. Straight up from there, a
    // customer moving from just left of it to just right must not travel round the whole track.
    ArrowMotion m = new ArrowMotion();
    float seamX = 44;
    m.update(
        TRACK,
        seamX,
        135,
        List.of(ArrowLayout.Target.point(seamX - 6, -1000)),
        new int[] {1},
        GAP,
        null,
        0,
        TAU);
    ArrowLayout.Placed p =
        m.update(
                TRACK,
                seamX,
                135,
                List.of(ArrowLayout.Target.point(seamX + 6, -1000)),
                new int[] {1},
                GAP,
                null,
                0.016f,
                TAU)
            .get(0);
    assertTrue(
        Math.abs(p.x() - seamX) < 6 && p.y() < 25, "stays by the start: " + p.x() + ", " + p.y());
  }

  @Test
  void angleWrapsTheShortWay() {
    ArrowMotion m = new ArrowMotion();
    step(m, ArrowLayout.Target.behind(-1, 0.05f), 0, TAU);
    ArrowLayout.Placed p = step(m, ArrowLayout.Target.behind(-1, -0.05f), 0.016f, TAU);
    assertTrue(Math.cos(p.angle()) < -0.99, "still pointing left: " + p.angle());
  }

  @Test
  void newAndReturningKeysSnap() {
    ArrowMotion m = new ArrowMotion();
    step(m, 1, ArrowLayout.Target.point(200, 700), 0, TAU);
    ArrowLayout.Target to = ArrowLayout.Target.point(320, 700);
    assertEquals(exact(to).x(), step(m, 2, to, 0.016f, TAU).x(), 1e-4, "a new seat snaps");
    step(m, 2, to, 0.016f, TAU); // seat 1 is gone now
    assertEquals(
        exact(ArrowLayout.Target.point(200, 700)).x(),
        step(m, 1, ArrowLayout.Target.point(200, 700), 0.016f, TAU).x(),
        1e-4,
        "a returning seat snaps");
  }

  @Test
  void originFallsBackToTheLastGoodOne() {
    ArrowMotion m = new ArrowMotion();
    float[] o = m.origin(false, 0, 0, W, H);
    assertEquals(W / 2, o[0], 1e-6, "screen centre before any");
    m.origin(true, 100, 50, W, H);
    o = m.origin(false, 0, 0, W, H);
    assertEquals(100, o[0], 1e-6);
    assertEquals(50, o[1], 1e-6);
  }
}
