package io.github.gotmemes.restaurantrusher.render;

/**
 * The vector arrow: a dart like the {@code arrow.png} sprite, as polygon vertices. Pure math, so
 * {@link MarkerPainter} only has to fill it.
 */
public final class ArrowShape {

  /** Dart pointing right in a 16-unit box: tip, upper barb, notch, lower barb. */
  private static final float[][] DART = {{7, 0}, {-6, -6}, {-2.5f, 0}, {-6, 6}};

  /** Sharp corners grow by at most this many times {@code grow} (a miter limit). */
  private static final float MITER_LIMIT = 2.5f;

  private ArrowShape() {}

  /**
   * The dart {@code size} px across, centred on (x, y), pointing at {@code angle} (radians, y
   * down), grown outwards by {@code grow} px (0 for the arrow itself, about 1 for an outline drawn
   * behind it).
   *
   * @return {x0, y0, x1, y1, ...}
   */
  public static float[] dart(float x, float y, float angle, float size, float grow) {
    int n = DART.length;
    float k = size / 16f;
    float[] lx = new float[n];
    float[] ly = new float[n];
    for (int i = 0; i < n; i++) {
      lx[i] = DART[i][0] * k;
      ly[i] = DART[i][1] * k;
    }
    if (grow > 0) {
      float area = 0;
      for (int i = 0; i < n; i++) {
        int j = (i + 1) % n;
        area += lx[i] * ly[j] - lx[j] * ly[i];
      }
      float sign = area > 0 ? 1 : -1;
      // Outward unit normal of edge i (from vertex i to i + 1).
      float[] nx = new float[n];
      float[] ny = new float[n];
      for (int i = 0; i < n; i++) {
        int j = (i + 1) % n;
        float ex = lx[j] - lx[i];
        float ey = ly[j] - ly[i];
        float len = (float) Math.sqrt(ex * ex + ey * ey);
        nx[i] = sign * ey / len;
        ny[i] = -sign * ex / len;
      }
      float[] gx = new float[n];
      float[] gy = new float[n];
      for (int i = 0; i < n; i++) {
        int prev = (i + n - 1) % n;
        float dot = nx[prev] * nx[i] + ny[prev] * ny[i];
        float mx = (nx[prev] + nx[i]) / Math.max(1 + dot, 1e-3f);
        float my = (ny[prev] + ny[i]) / Math.max(1 + dot, 1e-3f);
        float len = (float) Math.sqrt(mx * mx + my * my);
        if (len > MITER_LIMIT) {
          mx *= MITER_LIMIT / len;
          my *= MITER_LIMIT / len;
        }
        gx[i] = lx[i] + grow * mx;
        gy[i] = ly[i] + grow * my;
      }
      lx = gx;
      ly = gy;
    }
    float c = (float) Math.cos(angle);
    float s = (float) Math.sin(angle);
    float[] out = new float[2 * n];
    for (int i = 0; i < n; i++) {
      out[2 * i] = x + lx[i] * c - ly[i] * s;
      out[2 * i + 1] = y + lx[i] * s + ly[i] * c;
    }
    return out;
  }
}
