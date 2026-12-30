package dimensionalflux.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dimensionalflux.DimensionalFlux;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * The outline of a box in the world, made of twelve solid bars. Shader packs draw the game's lines at a width of their
 * own, while bars keep the width they are given and close the corners exactly.
 */
final class WorldOutline {

    private static final Identifier WHITE = DimensionalFlux.location("textures/misc/white.png");

    /**
     * Light of the outlines and padlocks: open sky and block light 12. They show at night, and shader packs, which
     * wash out colors at full brightness, keep the yellow, the red and the green apart.
     */
    static final int LIGHT = 15 << 20 | 12 << 4;

    private WorldOutline() {
    }

    /** The width in blocks that covers this many pixels at a distance from the camera. */
    static double blocks(double pixels, double distance, CameraRenderState camera) {
        double focal = Math.abs(camera.projectionMatrix.m11()) * Minecraft.getInstance().getWindow().getHeight() * 0.5;
        return focal < 1 ? 0 : pixels * distance / focal;
    }

    /** Submits the bars, centered on the edges of the box; the pose is at the origin block. */
    static void submit(AABB world, BlockPos origin, double width, int color, PoseStack poseStack, SubmitNodeCollector collector) {
        AABB box = world.move(-origin.getX(), -origin.getY(), -origin.getZ());
        float h = (float) width / 2;
        float[] x = {(float) box.minX, (float) box.maxX}, y = {(float) box.minY, (float) box.maxY}, z = {(float) box.minZ, (float) box.maxZ};
        collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(WHITE), (pose, buffer) -> {
            for (int a = 0; a < 2; a++) {
                for (int b = 0; b < 2; b++) {
                    bar(pose, buffer, x[0] - h, y[a] - h, z[b] - h, x[1] + h, y[a] + h, z[b] + h, color);
                    bar(pose, buffer, x[a] - h, y[0] - h, z[b] - h, x[a] + h, y[1] + h, z[b] + h, color);
                    bar(pose, buffer, x[a] - h, y[b] - h, z[0] - h, x[a] + h, y[b] + h, z[1] + h, color);
                }
            }
        });
    }

    private static void bar(PoseStack.Pose pose, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
        quad(pose, b, color, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        quad(pose, b, color, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(pose, b, color, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        quad(pose, b, color, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(pose, b, color, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(pose, b, color, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer b, int color, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vertex(pose, b, color, ax, ay, az, 0, 0);
        vertex(pose, b, color, bx, by, bz, 0, 1);
        vertex(pose, b, color, cx, cy, cz, 1, 1);
        vertex(pose, b, color, dx, dy, dz, 1, 0);
    }

    /** Every face looks up, so all of them get the same light and the outline keeps one color. */
    private static void vertex(PoseStack.Pose pose, VertexConsumer b, int color, float x, float y, float z, float u, float v) {
        b.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LIGHT).setNormal(pose, 0, 1, 0);
    }
}
