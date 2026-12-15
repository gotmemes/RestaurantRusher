package io.github.gotmemes.restaurantrusher.render;

/**
 * Which way to turn: a world offset as a screen direction relative to where you face, for the
 * first-person ring. Only the yaw counts, so the direction is the same whether you look ahead,
 * straight down at a station or straight up.
 */
public final class Bearing {

  private Bearing() {}

  /**
   * The direction of the horizontal offset ({@code dx}, {@code dz}) on a ring around the crosshair,
   * y down: ahead is (0, -1), to your right (1, 0), behind you (0, 1). Unit length, or (0, 0) for
   * no offset.
   *
   * @param yawDegrees Minecraft yaw: 0 faces +z (south), 90 faces -x (west)
   */
  public static float[] screenDir(double dx, double dz, float yawDegrees) {
    double yaw = Math.toRadians(yawDegrees);
    double sin = Math.sin(yaw);
    double cos = Math.cos(yaw);
    // Facing is (-sin, cos) and your right hand (-cos, -sin), in (x, z).
    double forward = -dx * sin + dz * cos;
    double right = -dx * cos - dz * sin;
    double len = Math.hypot(forward, right);
    if (len < 1e-9) {
      return new float[] {0, 0};
    }
    return new float[] {(float) (right / len), (float) (-forward / len)};
  }
}
