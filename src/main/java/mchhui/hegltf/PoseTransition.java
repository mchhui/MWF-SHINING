package mchhui.hegltf;

import java.util.HashMap;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Optional first-person clip crossfade. Track the last displayed base pose,
 * before procedural layers. A second interruption starts from that pose too.
 * Progress advances on the animation clock, never per hand or per render pass.
 */
public final class PoseTransition {
    private static final class Local {
        final Matrix4f source = new Matrix4f();
        final Matrix4f shown = new Matrix4f();
        boolean hasSource;
    }

    private final HashMap<String, Local> poses = new HashMap<>();
    private final Vector3f position = new Vector3f(), scale = new Vector3f(), tmp = new Vector3f();
    private final Quaternionf rotation = new Quaternionf(), to = new Quaternionf();
    private double elapsed, duration;
    private long revision;

    public long revision() {
        return revision;
    }

    public void clear() {
        poses.clear();
        elapsed = duration = 0;
        revision++;
    }

    public void start(double seconds) {
        duration = Double.isFinite(seconds) && seconds > 0 && !poses.isEmpty() ? seconds : 0;
        elapsed = 0;
        if (duration > 0) {
            for (Local p : poses.values()) {
                p.source.set(p.shown);
                p.hasSource = true;
            }
        }
        revision++;
    }

    public void advance(double seconds) {
        if (elapsed < duration && seconds > 0) {
            elapsed = Math.min(duration, elapsed + seconds);
            revision++;
        }
    }

    /** A layer can reverse direction without replacing its present weight with an endpoint. */
    public static double slide(double progress, boolean enter, double seconds, double duration) {
        if (!(duration > 0) || !Double.isFinite(duration)) return enter ? 1 : 0;
        double step = Math.max(0, seconds) / duration;
        return Math.min(1, Math.max(0, progress + (enter ? step : -step)));
    }

    public static double ease(double t) {
        return t * t * (3 - 2 * t);
    }

    void apply(String name, Matrix4f target, int mask) {
        Local p = poses.computeIfAbsent(name, key -> new Local());
        if (elapsed < duration && p.hasSource) {
            Matrix4f from = p.source;
            // Hidden meshes use zero scale. Do not extract rotations or
            // interpolate visibility across a singular or mirrored transform.
            if (from.determinant3x3() > 0 && target.determinant3x3() > 0) {
                float a = (float) ease(elapsed / duration);
                from.getTranslation(position).lerp(target.getTranslation(tmp), (mask & DataAnimation.STEP_TRANSLATION) != 0 ? 1f : a);
                from.getScale(scale).lerp(target.getScale(tmp), (mask & DataAnimation.STEP_SCALE) != 0 ? 1f : a);
                rotation.setFromUnnormalized(from).normalize()
                        .slerp(to.setFromUnnormalized(target).normalize(), (mask & DataAnimation.STEP_ROTATION) != 0 ? 1f : a);
                target.identity().translate(position).rotate(rotation).scale(scale);
            }
        }
        p.shown.set(target);
    }
}
