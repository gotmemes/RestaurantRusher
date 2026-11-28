package io.github.gotmemes.restaurantrusher.render;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * World point → GUI pixel, with this frame's camera.
 *
 * <p>Not vanilla {@code GameRenderer.projectPointToScreen}: that drops the sign of w, and at the
 * game's pitch of 62° the camera plane is only ~15 blocks behind the rig, while waiting customers
 * sit up to 26 blocks behind the chef. Points behind the plane get a screen direction instead. The
 * camera matrices leave out view bobbing, so on-screen labels wobble slightly when it is on; edge
 * arrows don't.
 */
public final class ScreenProjector {

  private final Matrix4f viewProjection = new Matrix4f();
  private final Matrix4f view = new Matrix4f();
  private final Vector4f clip = new Vector4f();
  private final Vector3f viewPos = new Vector3f();
  private Vec3 camera = Vec3.ZERO;
  private float width;
  private float height;

  /** Takes this frame's camera matrices and GUI size; call before {@link #project}. */
  public void begin(Camera cam, float guiWidth, float guiHeight) {
    cam.getViewRotationProjectionMatrix(viewProjection);
    cam.getViewRotationMatrix(view);
    camera = cam.position();
    width = guiWidth;
    height = guiHeight;
  }

  /** The world point's GUI position, or its screen direction if it is behind the camera plane. */
  public ArrowLayout.Target project(double x, double y, double z) {
    float dx = (float) (x - camera.x);
    float dy = (float) (y - camera.y);
    float dz = (float) (z - camera.z);
    viewProjection.transform(clip.set(dx, dy, dz, 1f));
    if (clip.w > 1e-4f) {
      float sx = (clip.x / clip.w * 0.5f + 0.5f) * width;
      float sy = (0.5f - clip.y / clip.w * 0.5f) * height;
      return ArrowLayout.Target.point(sx, sy);
    }
    view.transformPosition(viewPos.set(dx, dy, dz));
    return ArrowLayout.Target.behind(viewPos.x, -viewPos.y);
  }
}
