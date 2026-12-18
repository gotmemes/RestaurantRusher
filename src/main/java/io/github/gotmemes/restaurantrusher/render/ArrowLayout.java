package io.github.gotmemes.restaurantrusher.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Where each customer marker goes on screen: a label over the customer when it is on screen, else
 * an arrow on a rounded track just inside the screen edge, on the line from the origin (your chef)
 * towards the customer. In first person the track is instead a ring around the crosshair ({@link
 * Track#ring}) and each arrow points along the customer's bearing ({@link Target#bearing}). Pure
 * math in GUI pixels (y down), so it is unit-tested without the game.
 *
 * <p>Everything that moves is continuous, so nothing jumps when the chef or camera moves a little.
 * The track has rounded corners, so arrows glide around them. A label's size along the track
 * follows the track's direction instead of flipping between its width and its height at a corner.
 * The previous frame's order and on-screen state are honoured with some hysteresis ({@link
 * Memory}), so near-ties don't flicker. The stateful smoothing on top of this is {@link
 * ArrowMotion}.
 */
public final class ArrowLayout {

  /**
   * A target becomes an on-screen label once it is this far inside the track, and stays one until
   * it leaves it.
   */
  private static final float ON_SCREEN_HYSTERESIS = 6;

  /** Neighbouring arrows trade places only once their targets have crossed by this much. */
  private static final float ORDER_HYSTERESIS = 6;

  /** Space between an edge arrow and its label's box. */
  private static final float ARROW_LABEL_GAP = 3;

  /** Least space between two neighbouring edge labels along the track. */
  private static final float LABEL_SPACING = 4;

  /** Least space between a label's box and the screen edge. */
  private static final float SCREEN_MARGIN = 2;

  private ArrowLayout() {}

  /**
   * A projected target.
   *
   * @param inFront the point is in front of the camera; {@code x, y} are its screen position
   * @param dirX screen direction (y down) its arrow takes when it is off screen; (0, 0) = the line
   *     from the origin to {@code x, y}
   */
  public record Target(boolean inFront, float x, float y, float dirX, float dirY) {

    public static Target point(float x, float y) {
      return new Target(true, x, y, 0, 0);
    }

    /** Behind the camera plane: only a screen direction is known. */
    public static Target behind(float dirX, float dirY) {
      return new Target(false, 0, 0, dirX, dirY);
    }

    /**
     * A projected point whose off-screen arrow points along a fixed direction ({@link
     * Bearing#screenDir}) instead of from the origin; {@code x, y} only decide whether it is on
     * screen.
     */
    public static Target bearing(boolean inFront, float x, float y, float dirX, float dirY) {
      return new Target(inFront, x, y, dirX, dirY);
    }

    boolean hasDirection() {
      return dirX * dirX + dirY * dirY >= 1e-6f;
    }
  }

  /**
   * A placed marker.
   *
   * @param index index of the target it belongs to
   * @param onScreen a label at the target itself; otherwise an edge arrow
   * @param angle arrow direction in radians (0 = right, y down)
   * @param s position along the track ({@link Track#param}), NaN for on-screen labels
   * @param rank order along the track, counted from its widest gap; -1 for on-screen labels
   */
  public record Placed(
      int index, boolean onScreen, float x, float y, float angle, float s, int rank) {}

  /** What the previous frame decided for each target index. */
  public interface Memory {

    Memory NONE =
        new Memory() {
          @Override
          public boolean wasOnScreen(int index) {
            return false;
          }

          @Override
          public int previousRank(int index) {
            return -1;
          }
        };

    boolean wasOnScreen(int index);

    /** Its {@link Placed#rank()} last frame, or -1 if it had no edge arrow then. */
    int previousRank(int index);
  }

  /**
   * The track arrows sit on: the screen inset by {@code margin}, with corners rounded by {@code
   * cornerRadius} (capped so the track stays valid on tiny screens).
   */
  public static Track track(float width, float height, float margin, float cornerRadius) {
    float m = Math.max(0, Math.min(margin, Math.min(width, height) / 2 - 1));
    float left = m;
    float top = m;
    float right = width - m;
    float bottom = height - m;
    float r = Math.max(0, Math.min(cornerRadius, Math.min(right - left, bottom - top) / 2));
    return new Track(left, top, right, bottom, r);
  }

  /**
   * {@link #layout(Track, Track, float, float, List, float, List, Memory)} with the track as view.
   */
  public static List<Placed> layout(
      Track track,
      float originX,
      float originY,
      List<Target> targets,
      float minGap,
      List<float[]> labelHalfs,
      Memory memory) {
    return layout(track, track, originX, originY, targets, minGap, labelHalfs, memory);
  }

  /**
   * Places every target for one frame: an on-screen label, or an edge arrow on {@code track}
   * pointing from the origin towards it (or along its own direction, when it has one).
   *
   * @param view a target in front of the camera inside this is on screen and gets its label; the
   *     edge track itself, or the screen when the arrows sit on a ring
   * @param minGap least distance between two edge arrows along the track
   * @param labelHalfs per target {half width, half height} of its label, or {@code null}: edge
   *     arrows are also spaced so their labels don't overlap
   * @param memory the previous frame's decisions, or {@code null}
   * @return one marker per target, in target order
   */
  public static List<Placed> layout(
      Track track,
      Track view,
      float originX,
      float originY,
      List<Target> targets,
      float minGap,
      List<float[]> labelHalfs,
      Memory memory) {
    Memory mem = memory != null ? memory : Memory.NONE;
    float[] o = track.clampInside(originX, originY);

    List<Placed> out = new ArrayList<>(targets.size());
    List<Integer> edge = new ArrayList<>();
    for (int i = 0; i < targets.size(); i++) {
      Target t = targets.get(i);
      if (t.inFront()
          && view.contains(t.x(), t.y(), mem.wasOnScreen(i) ? 0 : ON_SCREEN_HYSTERESIS)) {
        out.add(new Placed(i, true, t.x(), t.y(), 0, Float.NaN, -1));
        continue;
      }
      boolean fromOrigin = t.inFront() && !t.hasDirection();
      float dx = fromOrigin ? t.x() - o[0] : t.dirX();
      float dy = fromOrigin ? t.y() - o[1] : t.dirY();
      if (dx * dx + dy * dy < 1e-6f) {
        dx = 0;
        dy = 1;
      }
      float[] p = track.exit(o[0], o[1], dx, dy);
      out.add(
          new Placed(
              i, false, p[0], p[1], (float) Math.atan2(dy, dx), track.param(p[0], p[1]), -1));
      edge.add(i);
    }
    spread(out, edge, track, minGap, labelHalfs, mem);
    return out;
  }

  /**
   * Centre of a marker's label, kept fully on screen. An edge arrow's label sits just inside the
   * arrow, away from the edge it points at; {@code arrowRadius} is ignored for on-screen labels,
   * which stay at their target.
   */
  public static float[] labelCentre(
      Placed p, float arrowRadius, float textHalfW, float textHalfH, float width, float height) {
    float x = p.x();
    float y = p.y();
    if (!p.onScreen()) {
      // Back along the arrow by its radius plus the text box's extent in that direction.
      float c = (float) Math.cos(p.angle());
      float s = (float) Math.sin(p.angle());
      float push =
          arrowRadius + ARROW_LABEL_GAP + textHalfW * Math.abs(c) + textHalfH * Math.abs(s);
      x -= c * push;
      y -= s * push;
    }
    x = clamp(x, textHalfW + SCREEN_MARGIN, width - textHalfW - SCREEN_MARGIN);
    y = clamp(y, textHalfH + SCREEN_MARGIN, height - textHalfH - SCREEN_MARGIN);
    return new float[] {x, y};
  }

  /**
   * Centre of a ring arrow's label: pushed outwards along the arrow ({@link Placed#angle}), past
   * its tip, so the crosshair inside the ring stays clear. Kept fully on screen.
   */
  public static float[] ringLabelCentre(
      Placed p, float arrowRadius, float textHalfW, float textHalfH, float width, float height) {
    float c = (float) Math.cos(p.angle());
    float s = (float) Math.sin(p.angle());
    float push = arrowRadius + ARROW_LABEL_GAP + textHalfW * Math.abs(c) + textHalfH * Math.abs(s);
    float x = clamp(p.x() + c * push, textHalfW + SCREEN_MARGIN, width - textHalfW - SCREEN_MARGIN);
    float y =
        clamp(p.y() + s * push, textHalfH + SCREEN_MARGIN, height - textHalfH - SCREEN_MARGIN);
    return new float[] {x, y};
  }

  /**
   * Moves edge arrows apart along the track so neither the arrows nor their labels overlap, then
   * re-centres each group that had to move on where it was, so a cluster stays where it points.
   *
   * <p>The track is a loop: arrows are laid out from just after its widest gap, so a cluster that
   * straddles the track's start is still one cluster. Arrows keep last frame's order until their
   * targets have crossed by {@link #ORDER_HYSTERESIS}.
   */
  private static void spread(
      List<Placed> out,
      List<Integer> edge,
      Track track,
      float minGap,
      List<float[]> labelHalfs,
      Memory mem) {
    int n = edge.size();
    if (n == 0) {
      return;
    }
    float perimeter = track.perimeter();
    float[] s = new float[n];
    float[] extent = new float[n];
    Integer[] byS = new Integer[n];
    for (int k = 0; k < n; k++) {
      Placed p = out.get(edge.get(k));
      s[k] = p.s();
      byS[k] = k;
      if (labelHalfs != null && p.index() < labelHalfs.size()) {
        float[] half = labelHalfs.get(p.index());
        float[] t = track.tangent(p.s());
        extent[k] = half[0] * Math.abs(t[0]) + half[1] * Math.abs(t[1]);
      }
    }
    Arrays.sort(byS, (a, b) -> Float.compare(s[a], s[b]));

    // Unroll the loop after its widest gap.
    int start = 0;
    float widest = -1;
    for (int j = 0; j < n; j++) {
      float gap = j + 1 < n ? s[byS[j + 1]] - s[byS[j]] : s[byS[0]] + perimeter - s[byS[j]];
      if (gap > widest) {
        widest = gap;
        start = (j + 1) % n;
      }
    }
    int[] order = new int[n];
    float[] pos = new float[n]; // unrolled position of entry k (indexed by k, not by rank)
    for (int m = 0; m < n; m++) {
      int k = byS[(start + m) % n];
      order[m] = k;
      pos[k] = s[k] + (start + m >= n ? perimeter : 0);
    }

    // Keep last frame's order for pairs that have only just crossed.
    for (int m = 0; m + 1 < n; m++) {
      int a = order[m];
      int b = order[m + 1];
      int ra = mem.previousRank(out.get(edge.get(a)).index());
      int rb = mem.previousRank(out.get(edge.get(b)).index());
      if (ra >= 0 && rb >= 0 && rb < ra && pos[b] - pos[a] < ORDER_HYSTERESIS) {
        order[m] = b;
        order[m + 1] = a;
      }
    }

    // If the whole loop can't hold every arrow at full spacing (many customers on a small ring),
    // squeeze all the gaps alike so the chain still fits once round instead of overlapping itself.
    float total = 0;
    for (int m = 0; m < n; m++) {
      total += need(minGap, extent[order[m]], extent[order[(m + 1) % n]]);
    }
    float squeeze = n > 1 && total > perimeter ? perimeter / total : 1;

    float[] at = new float[n];
    for (int m = 0; m < n; m++) {
      at[m] = pos[order[m]];
    }
    int chainStart = 0;
    for (int m = 1; m <= n; m++) {
      boolean pushed = false;
      if (m < n) {
        float need = squeeze * need(minGap, extent[order[m - 1]], extent[order[m]]);
        if (at[m] - at[m - 1] < need) {
          at[m] = at[m - 1] + need;
          pushed = true;
        }
      }
      if (!pushed) {
        // Close the chain [chainStart, m): shift it back so its mean is where it started.
        float moved = 0;
        for (int c = chainStart; c < m; c++) {
          moved += at[c] - pos[order[c]];
        }
        float shift = moved / (m - chainStart);
        for (int c = chainStart; c < m; c++) {
          at[c] -= shift;
        }
        chainStart = m;
      }
    }

    for (int m = 0; m < n; m++) {
      int idx = edge.get(order[m]);
      Placed p = out.get(idx);
      float sm = Track.wrap(at[m], perimeter);
      float[] xy = track.point(sm);
      out.set(idx, new Placed(p.index(), false, xy[0], xy[1], p.angle(), sm, m));
    }
  }

  /** Least distance along the track between two neighbouring arrows with these label extents. */
  private static float need(float minGap, float extentA, float extentB) {
    return Math.max(minGap, extentA + extentB + LABEL_SPACING);
  }

  static float clamp(float v, float lo, float hi) {
    return v < lo ? lo : Math.min(v, hi);
  }

  /**
   * The rounded rectangle arrows sit on. Positions along it ({@code s}) run clockwise from the left
   * end of the top edge: top, top-right arc, right, bottom-right arc, bottom, bottom-left arc,
   * left, top-left arc.
   */
  public static final class Track {

    private static final float HALF_PI = (float) (Math.PI / 2);

    private final float left;
    private final float top;
    private final float right;
    private final float bottom;
    private final float radius;
    // Lengths of the straight top/bottom and left/right parts, and of one corner arc.
    private final float a;
    private final float b;
    private final float arc;

    /**
     * A circle of radius {@code r} around (cx, cy): a rounded square whose corners are rounded by
     * half its side, so it is all arcs. Its {@code s} starts at the top and runs clockwise.
     */
    public static Track ring(float cx, float cy, float r) {
      float radius = Math.max(r, 1);
      return new Track(cx - radius, cy - radius, cx + radius, cy + radius, radius);
    }

    Track(float left, float top, float right, float bottom, float radius) {
      this.left = left;
      this.top = top;
      this.right = right;
      this.bottom = bottom;
      this.radius = radius;
      this.a = Math.max(0, right - left - 2 * radius);
      this.b = Math.max(0, bottom - top - 2 * radius);
      this.arc = HALF_PI * radius;
    }

    /** Length of the whole loop, the period of {@code s}. */
    public float perimeter() {
      return 2 * a + 2 * b + 4 * arc;
    }

    static float wrap(float s, float perimeter) {
      if (perimeter <= 0) {
        return 0;
      }
      float w = s % perimeter;
      return w < 0 ? w + perimeter : w;
    }

    /** True if (x, y) is inside the track's bounding rectangle, shrunk by {@code inset}. */
    public boolean contains(float x, float y, float inset) {
      return x >= left + inset && x <= right - inset && y >= top + inset && y <= bottom - inset;
    }

    /** The point on the track at {@code s}. */
    public float[] point(float s) {
      float r = radius;
      float t = wrap(s, perimeter());
      if (t < a) {
        return new float[] {left + r + t, top};
      }
      t -= a;
      if (t < arc) {
        return corner(right - r, top + r, -HALF_PI + t / Math.max(r, 1e-6f));
      }
      t -= arc;
      if (t < b) {
        return new float[] {right, top + r + t};
      }
      t -= b;
      if (t < arc) {
        return corner(right - r, bottom - r, t / Math.max(r, 1e-6f));
      }
      t -= arc;
      if (t < a) {
        return new float[] {right - r - t, bottom};
      }
      t -= a;
      if (t < arc) {
        return corner(left + r, bottom - r, HALF_PI + t / Math.max(r, 1e-6f));
      }
      t -= arc;
      if (t < b) {
        return new float[] {left, bottom - r - t};
      }
      t -= b;
      return corner(left + r, top + r, (float) Math.PI + Math.min(t, arc) / Math.max(r, 1e-6f));
    }

    private float[] corner(float cx, float cy, float theta) {
      return new float[] {
        cx + radius * (float) Math.cos(theta), cy + radius * (float) Math.sin(theta)
      };
    }

    /** Unit direction of travel (clockwise) at {@code s}. */
    public float[] tangent(float s) {
      float r = Math.max(radius, 1e-6f);
      float t = wrap(s, perimeter());
      if (t < a) {
        return new float[] {1, 0};
      }
      t -= a;
      if (t < arc) {
        return arcTangent(-HALF_PI + t / r);
      }
      t -= arc;
      if (t < b) {
        return new float[] {0, 1};
      }
      t -= b;
      if (t < arc) {
        return arcTangent(t / r);
      }
      t -= arc;
      if (t < a) {
        return new float[] {-1, 0};
      }
      t -= a;
      if (t < arc) {
        return arcTangent(HALF_PI + t / r);
      }
      t -= arc;
      if (t < b) {
        return new float[] {0, -1};
      }
      t -= b;
      return arcTangent((float) Math.PI + Math.min(t, arc) / r);
    }

    private static float[] arcTangent(float theta) {
      return new float[] {-(float) Math.sin(theta), (float) Math.cos(theta)};
    }

    /** Position along the track of the track point nearest (x, y). */
    public float param(float x, float y) {
      float r = radius;
      if (r > 0) {
        boolean east = x >= right - r;
        boolean west = x <= left + r;
        boolean north = y <= top + r;
        boolean south = y >= bottom - r;
        if (east && north) {
          float th = clamp((float) Math.atan2(y - (top + r), x - (right - r)), -HALF_PI, 0);
          return a + r * (th + HALF_PI);
        }
        if (east && south) {
          float th = clamp((float) Math.atan2(y - (bottom - r), x - (right - r)), 0, HALF_PI);
          return a + arc + b + r * th;
        }
        if (west && south) {
          float th =
              clamp((float) Math.atan2(y - (bottom - r), x - (left + r)), HALF_PI, (float) Math.PI);
          return 2 * a + b + 2 * arc + r * (th - HALF_PI);
        }
        if (west && north) {
          float th = (float) Math.atan2(y - (top + r), x - (left + r));
          if (th < 0) {
            th += (float) (2 * Math.PI);
          }
          th = clamp(th, (float) Math.PI, 3 * HALF_PI);
          return 2 * a + 2 * b + 3 * arc + r * (th - (float) Math.PI);
        }
      }
      float dTop = Math.abs(y - top);
      float dRight = Math.abs(x - right);
      float dBottom = Math.abs(y - bottom);
      float dLeft = Math.abs(x - left);
      float min = Math.min(Math.min(dTop, dRight), Math.min(dBottom, dLeft));
      if (min == dTop) {
        return clamp(x - (left + r), 0, a);
      }
      if (min == dRight) {
        return a + arc + clamp(y - (top + r), 0, b);
      }
      if (min == dBottom) {
        return a + b + 2 * arc + clamp((right - r) - x, 0, a);
      }
      return 2 * a + b + 3 * arc + clamp((bottom - r) - y, 0, b);
    }

    /** (x, y) moved inside the track if it is outside. */
    float[] clampInside(float x, float y) {
      float cx = clamp(x, left, right);
      float cy = clamp(y, top, bottom);
      float r = radius;
      if (r > 0) {
        float kx = cx > right - r ? right - r : cx < left + r ? left + r : Float.NaN;
        float ky = cy > bottom - r ? bottom - r : cy < top + r ? top + r : Float.NaN;
        if (!Float.isNaN(kx) && !Float.isNaN(ky)) {
          float dx = cx - kx;
          float dy = cy - ky;
          float d = (float) Math.sqrt(dx * dx + dy * dy);
          float max = r * 0.999f;
          if (d > max) {
            cx = kx + dx / d * max;
            cy = ky + dy / d * max;
          }
        }
      }
      return new float[] {cx, cy};
    }

    /** Where the ray from (ox, oy) inside the track along (dx, dy) leaves it. */
    public float[] exit(float ox, float oy, float dx, float dy) {
      float t = Float.POSITIVE_INFINITY;
      if (dx > 0) {
        t = Math.min(t, (right - ox) / dx);
      } else if (dx < 0) {
        t = Math.min(t, (left - ox) / dx);
      }
      if (dy > 0) {
        t = Math.min(t, (bottom - oy) / dy);
      } else if (dy < 0) {
        t = Math.min(t, (top - oy) / dy);
      }
      if (!Float.isFinite(t)) {
        t = 0;
      }
      float hx = clamp(ox + t * dx, left, right);
      float hy = clamp(oy + t * dy, top, bottom);
      float r = radius;
      if (r > 0) {
        float kx = hx > right - r ? right - r : hx < left + r ? left + r : Float.NaN;
        float ky = hy > bottom - r ? bottom - r : hy < top + r ? top + r : Float.NaN;
        if (!Float.isNaN(kx) && !Float.isNaN(ky)) {
          // The rectangle's corner is cut off: leave through this corner's arc instead.
          float px = ox - kx;
          float py = oy - ky;
          float qa = dx * dx + dy * dy;
          float qb = 2 * (dx * px + dy * py);
          float qc = px * px + py * py - r * r;
          float disc = qb * qb - 4 * qa * qc;
          if (qa > 0 && disc >= 0) {
            float tc = (-qb + (float) Math.sqrt(disc)) / (2 * qa);
            if (tc >= 0) {
              hx = ox + tc * dx;
              hy = oy + tc * dy;
            }
          }
        }
      }
      return new float[] {hx, hy};
    }
  }
}
