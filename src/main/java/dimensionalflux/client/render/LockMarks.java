package dimensionalflux.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.client.ClientCompat;
import dimensionalflux.common.device.LockMark;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The outline and padlock, in the world, of the machines with a Receiver or switched off in a Tesla Broadcaster, while
 * its area is shown: the same marks as in the preview of the area window. Both keep their proportion to the machine at any distance.
 */
public final class LockMarks {

    private static final int RECEIVER_COLOR = 0xFFFFD04A, OFF_COLOR = 0xFFE75046, SHARED_COLOR = 0xFF5BD66B;
    private static final Identifier RECEIVER_LOCK = DimensionalFlux.location("textures/misc/lock_receiver.png");
    private static final Identifier OFF_LOCK = DimensionalFlux.location("textures/misc/lock_off.png");
    private static final Identifier SHARED_LOCK = DimensionalFlux.location("textures/misc/lock_shared.png");
    /**
     * Width of an outline in blocks, the least it measures in pixels, so it still shows from far away, and the most it
     * measures in GUI pixels up close: a little more than the outline that finds a machine ({@link BlockHighlighter}).
     */
    private static final double WIDTH = 0.042, MIN_PIXELS = 1.5, MAX_GUI_PIXELS = 6;
    /** Edge of the padlock and the gap under it, as a part of the width of the machine. */
    private static final double LOCK_SIZE = 0.5, LOCK_GAP = 0.08;
    /** Most blocks on top of a machine, such as its Receiver, that lift the padlock above them. */
    private static final int MAX_LIFT = 3;

    /** A mark ready to draw: the space of the machine, how many blocks the padlock is lifted, and its meaning. */
    record Shown(AABB box, int lift, LockMark.Kind kind) {
    }

    private LockMarks() {
    }

    /** Red for a machine the player switched off, yellow for one left to its Receiver, green for one both feed. */
    public static int color(LockMark.Kind kind) {
        return switch (kind) {
            case RECEIVER -> RECEIVER_COLOR;
            case OFF -> OFF_COLOR;
            case SHARED -> SHARED_COLOR;
        };
    }

    /** A closed padlock, or an open one for a machine both feed. */
    private static Identifier texture(LockMark.Kind kind) {
        return switch (kind) {
            case RECEIVER -> RECEIVER_LOCK;
            case OFF -> OFF_LOCK;
            case SHARED -> SHARED_LOCK;
        };
    }

    static List<Shown> extract(TileTeslaBroadcaster tesla) {
        var level = tesla.getLevel();
        if (level == null || tesla.getLockMarks().isEmpty()) return List.of();
        List<Shown> shown = new ArrayList<>();
        for (LockMark mark : tesla.getLockMarks()) {
            BlockPos min = mark.min(), max = mark.max();
            BlockPos above = new BlockPos(Math.floorDiv(min.getX() + max.getX(), 2), max.getY() + 1, Math.floorDiv(min.getZ() + max.getZ(), 2));
            int lift = 0;
            while (lift < MAX_LIFT && !level.getBlockState(above.above(lift)).isAir()) lift++;
            shown.add(new Shown(new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1),
                    lift, mark.kind()));
        }
        return shown;
    }

    static void submit(List<Shown> marks, BlockPos origin, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        double most = MAX_GUI_PIXELS * Minecraft.getInstance().getWindow().getGuiScale();
        for (Shown mark : marks) {
            double pixel = WorldOutline.blocks(1, Math.max(0.5, Math.sqrt(mark.box().distanceToSqr(camera.pos))), camera);
            double width = pixel == 0 ? WIDTH : Math.clamp(WIDTH, MIN_PIXELS * pixel, most * pixel);
            WorldOutline.submit(mark.box(), origin, width, color(mark.kind()), poseStack, collector);
            padlock(mark, origin, poseStack, collector, camera);
        }
    }

    /** A padlock over the machine that always faces the camera. */
    private static void padlock(Shown mark, BlockPos origin, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        AABB box = mark.box();
        double width = Math.min(box.getXsize(), box.getZsize()), edge = width * LOCK_SIZE;
        Vec3 center = box.getCenter();
        poseStack.pushPose();
        poseStack.translate(center.x - origin.getX(), box.maxY + mark.lift() + width * LOCK_GAP + edge / 2 - origin.getY(), center.z - origin.getZ());
        ClientCompat.rotate(poseStack, camera.orientation);
        final float h = (float) edge / 2;
        // the text render type is hidden by blocks in front, and works with shader packs
        collector.submitCustomGeometry(poseStack, RenderTypes.text(texture(mark.kind())), (pose, buffer) -> {
            vertex(pose, buffer, -h, h, 0, 0);
            vertex(pose, buffer, -h, -h, 0, 1);
            vertex(pose, buffer, h, -h, 1, 1);
            vertex(pose, buffer, h, h, 1, 0);
        });
        poseStack.popPose();
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float u, float v) {
        buffer.addVertex(pose, x, y, 0).setColor(0xFFFFFFFF).setUv(u, v).setLight(WorldOutline.LIGHT);
    }
}
