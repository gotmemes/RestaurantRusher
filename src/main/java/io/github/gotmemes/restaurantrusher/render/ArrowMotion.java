package io.github.gotmemes.restaurantrusher.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Frame-to-frame state for the edge arrows, keyed by seat id. Pure Java, so it is unit-tested.
 *
 * <ul>
 *   <li>Hands {@link ArrowLayout} last frame's order and on-screen state, so near-ties don't
 *       flicker.
 *   <li>Eases each edge arrow towards its new spot along the track, and its direction towards the
 *       new angle, with a time constant {@code tau}. The easing is frame-rate independent: {@code 1
 *       - exp(-dt / tau)} per frame. A marker that is new, has just come off screen, or whose track
 *       changed size snaps instead.
 *   <li>Remembers the last good origin for frames where the chef can't be projected.
 * </ul>
 *
 * <p>On-screen labels are not eased: they are pinned to the world, and easing would make them swim
 * behind the camera.
 */
public final class ArrowMotion {

  /** Longest frame step that is eased; a longer pause (alt-tab, lag spike) counts as this. */
  public static final float MAX_DT = 0.1f;

  private static final class State {
    boolean onScreen;
    int rank = -1;
    float s;
    float angle;
  }

  private final Map<Integer, State> states = new HashMap<>();
  private float perimeter = -1;
  private float lastOriginX = Float.NaN;
  private float lastOriginY = Float.NaN;

  /** Forgets everything: the next frame snaps. */
  public void reset() {
    states.clear();
    perimeter = -1;
    lastOriginX = Float.NaN;
    lastOriginY = Float.NaN;
  }

  /**
   * The origin to lay out from: this frame's if {@code known}, else the last good one, else the
   * screen centre.
   */
  public float[] origin(boolean known, float x, float y, float width, float height) {
    if (known) {
      lastOriginX = x;
      lastOriginY = y;
    }
    if (Float.isNaN(lastOriginX)) {
      return new float[] {width / 2f, height / 2f};
    }
    return new float[] {lastOriginX, lastOriginY};
  }

  /**
   * Lays out this frame's targets and eases the edge arrows.
   *
   * @param keys a stable id per target (the seat id)
   * @param dtSeconds time since the last frame
   * @param tau easing time constant in seconds; 0 snaps
   * @return one marker per target, in target order
   */
  public List<ArrowLayout.Placed> update(
      ArrowLayout.Track track,
      float originX,
      float originY,
      List<ArrowLayout.Target> targets,
      int[] keys,
      float minGap,
      List<float[]> labelHalfs,
      float dtSeconds,
      float tau) {
    return update(
        track, track, originX, originY, targets, keys, minGap, labelHalfs, dtSeconds, tau);
  }

  /**
   * As {@link #update(ArrowLayout.Track, float, float, List, int[], float, List, float, float)},
   * with a separate {@code view} deciding which targets are on screen (the screen, when the arrows
   * sit on a ring around the crosshair).
   */
  public List<ArrowLayout.Placed> update(
      ArrowLayout.Track track,
      ArrowLayout.Track view,
      float originX,
      float originY,
      List<ArrowLayout.Target> targets,
      int[] keys,
      float minGap,
      List<float[]> labelHalfs,
      float dtSeconds,
      float tau) {
    ArrowLayout.Memory memory =
        new ArrowLayout.Memory() {
          @Override
          public boolean wasOnScreen(int index) {
            State st = states.get(keys[index]);
            return st != null && st.onScreen;
          }

          @Override
          public int previousRank(int index) {
            State st = states.get(keys[index]);
            return st != null ? st.rank : -1;
          }
        };
    List<ArrowLayout.Placed> placed =
        ArrowLayout.layout(track, view, originX, originY, targets, minGap, labelHalfs, memory);

    float p = track.perimeter();
    boolean resized = Math.abs(p - perimeter) > 0.5f;
    perimeter = p;
    float dt = Math.max(0, Math.min(dtSeconds, MAX_DT));
    float alpha = tau <= 0 ? 1 : (float) (1 - Math.exp(-dt / tau));

    Map<Integer, State> next = new HashMap<>();
    List<ArrowLayout.Placed> out = new ArrayList<>(placed.size());
    for (ArrowLayout.Placed pl : placed) {
      int key = keys[pl.index()];
      State prev = states.get(key);
      State st = new State();
      st.onScreen = pl.onScreen();
      st.rank = pl.rank();
      next.put(key, st);
      if (pl.onScreen()) {
        out.add(pl);
        continue;
      }
      if (prev == null || prev.onScreen || resized || alpha >= 1) {
        st.s = pl.s();
        st.angle = pl.angle();
      } else {
        st.s = ArrowLayout.Track.wrap(prev.s + alpha * wrapDelta(pl.s() - prev.s, p), p);
        st.angle = angleDelta(prev.angle + alpha * angleDelta(pl.angle() - prev.angle));
      }
      float[] xy = track.point(st.s);
      out.add(new ArrowLayout.Placed(pl.index(), false, xy[0], xy[1], st.angle, st.s, pl.rank()));
    }
    states.clear();
    states.putAll(next);
    return out;
  }

  /** {@code d} moved into (-perimeter/2, perimeter/2]: the short way round the track. */
  static float wrapDelta(float d, float perimeter) {
    if (perimeter <= 0) {
      return d;
    }
    float w = ArrowLayout.Track.wrap(d, perimeter);
    return w > perimeter / 2 ? w - perimeter : w;
  }

  /** {@code d} moved into (-π, π]. */
  static float angleDelta(float d) {
    return wrapDelta(d, (float) (2 * Math.PI));
  }
}
