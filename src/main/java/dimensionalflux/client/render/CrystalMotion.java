package dimensionalflux.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dimensionalflux.client.ClientCompat;
import org.joml.Matrix4f;

/**
 * How a device crystal floats and spins around its pivot, shared by its block entity renderer and its outline so
 * the outline turns with the crystal.
 *
 * @param pivotX       pivot in block units
 * @param idleTurn     seconds per turn while the crystal moves slowly
 * @param idleAmp      float amplitude in pixels while it moves slowly
 * @param idlePeriod   seconds per float cycle while it moves slowly
 * @param activeTurn   seconds per turn while it moves fast
 * @param activeAmp    float amplitude in pixels while it moves fast
 * @param activePeriod seconds per float cycle while it moves fast
 */
public record CrystalMotion(float pivotX, float pivotY, float pivotZ,
                            float idleTurn, float idleAmp, float idlePeriod,
                            float activeTurn, float activeAmp, float activePeriod) {

    /** One turn every 4 s and 0.4 px of float while idle, one turn every 2 s and 0.7 px while it charges items. */
    public static final CrystalMotion CONTROLLER = new CrystalMotion(0.5f, 0.5f, 0.5f, 4f, 0.4f, 2f, 2f, 0.7f, 1f);
    /** One turn every 4 s while idle and every 2 s while energy flows, floating 0.25 px so it never leaves the block. */
    public static final CrystalMotion BATTERY = new CrystalMotion(0.5f, 14.75f / 16f, 0.5f, 4f, 0.25f, 2f, 2f, 0.25f, 1f);
    /** One turn every 2 s, floating 0.7 px over a 1 s cycle, only while it transmits. */
    public static final CrystalMotion TESLA = new CrystalMotion(0.5f, 25.5f / 16f, 0.5f, 2f, 0.7f, 1f, 2f, 0.7f, 1f);

    private float bob(boolean fast, float seconds) {
        float amp = fast ? activeAmp : idleAmp;
        float period = fast ? activePeriod : idlePeriod;
        return amp * (float) Math.sin(2 * Math.PI * seconds / period) / 16f;
    }

    private float spinDegrees(boolean fast, float seconds) {
        float turn = fast ? activeTurn : idleTurn;
        return (seconds % turn) / turn * 360f;
    }

    /** Moves the crystal of a moving device to its pose at {@code seconds} of game time. */
    public void apply(PoseStack poseStack, boolean fast, float seconds) {
        poseStack.translate(pivotX, pivotY + bob(fast, seconds), pivotZ);
        ClientCompat.rotate(poseStack, Axis.YP.rotationDegrees(spinDegrees(fast, seconds)));
        poseStack.translate(-pivotX, -pivotY, -pivotZ);
    }

    /** The same pose as {@link #apply(PoseStack, boolean, float)}, as a matrix. */
    public Matrix4f matrix(boolean fast, float seconds) {
        return new Matrix4f()
                .translate(pivotX, pivotY + bob(fast, seconds), pivotZ)
                .rotateY((float) Math.toRadians(spinDegrees(fast, seconds)))
                .translate(-pivotX, -pivotY, -pivotZ);
    }
}
