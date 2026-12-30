package dimensionalflux.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.common.block.CreativeDimensionalBatteryBlock;
import dimensionalflux.common.block.DeviceModel;
import dimensionalflux.common.block.DeviceShapes;
import dimensionalflux.common.block.DimensionalBatteryBlock;
import dimensionalflux.common.block.DimensionalConnectorBlock;
import dimensionalflux.common.block.DimensionalControllerBlock;
import dimensionalflux.common.block.DimensionalDeviceBlock;
import dimensionalflux.common.block.DimensionalEmitterBlock;
import dimensionalflux.common.block.DimensionalReceiverBlock;
import dimensionalflux.common.block.TeslaBroadcasterBlock;
import dimensionalflux.common.device.TileDimensionalBattery;
import dimensionalflux.common.device.TileDimensionalController;
import dimensionalflux.common.device.EmitterAnimation;
import dimensionalflux.common.device.TileDimensionalEmitter;
import dimensionalflux.common.device.TileDimensionalReceiver;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.CustomBlockOutlineRenderer;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The selection outline of the devices, drawn in place of the game's own: every cuboid of the block model, and the
 * moving parts (the Receiver antenna and the floating crystals) in the pose they are drawn in this frame, so the
 * outline turns and floats with them. Elements that the model itself turns, such as the crystals, are outlined as
 * turned boxes. A hidden device gets the simplified outline of its {@link DeviceSilhouette} instead. The hit shapes stay
 * those of {@link DeviceShapes}.
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = DimensionalFlux.MODID)
public final class DeviceOutline {

    /** The outline segments of each model, in model coordinates: x1, y1, z1, x2, y2, z2 per segment. */
    private static final Map<DeviceModel, float[]> EDGES = new IdentityHashMap<>();

    /** The outline segments of each silhouette, in the same form. */
    private static final Map<DeviceSilhouette, float[]> SILHOUETTE_EDGES = new EnumMap<>(DeviceSilhouette.class);

    private DeviceOutline() {
    }

    private static float[] edges(DeviceModel model) {
        return EDGES.computeIfAbsent(model, m -> {
            FloatArrayList out = new FloatArrayList();
            addEdges(out, m.straight());
            for (DeviceModel.Element element : m.turned()) {
                Vector3f[] c = element.corners();
                for (int i = 0; i < 8; i++) {
                    for (int bit = 1; bit < 8; bit <<= 1) {
                        if ((i & bit) == 0) {
                            Vector3f a = c[i], b = c[i | bit];
                            out.add(a.x);
                            out.add(a.y);
                            out.add(a.z);
                            out.add(b.x);
                            out.add(b.y);
                            out.add(b.z);
                        }
                    }
                }
            }
            return out.toFloatArray();
        });
    }

    private static float[] edges(DeviceSilhouette silhouette) {
        return SILHOUETTE_EDGES.computeIfAbsent(silhouette, s -> {
            FloatArrayList out = new FloatArrayList();
            s.shapes().forEach(shape -> addEdges(out, shape));
            return out.toFloatArray();
        });
    }

    private static void addEdges(FloatArrayList out, VoxelShape shape) {
        shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> {
            out.add((float) x1);
            out.add((float) y1);
            out.add((float) z1);
            out.add((float) x2);
            out.add((float) y2);
            out.add((float) z2);
        });
    }

    /** Adds the outline of a model placed by {@code matrix}, in block coordinates. */
    private static void add(FloatArrayList lines, DeviceModel model, Matrix4f matrix) {
        add(lines, edges(model), matrix);
    }

    private static void add(FloatArrayList lines, float[] edges, Matrix4f matrix) {
        Vector3f v = new Vector3f();
        for (int i = 0; i < edges.length; i += 3) {
            matrix.transformPosition(v.set(edges[i], edges[i + 1], edges[i + 2]));
            lines.add(v.x);
            lines.add(v.y);
            lines.add(v.z);
        }
    }

    /** The block state rotation of a model: {@code xTurns} quarter turns around X, then {@code yTurns} around Y. */
    private static Matrix4f placement(int xTurns, int yTurns) {
        return new Matrix4f()
                .translate(0.5f, 0.5f, 0.5f)
                .rotate(placementRotation(xTurns, yTurns))
                .translate(-0.5f, -0.5f, -0.5f);
    }

    static Quaternionf placementRotation(int xTurns, int yTurns) {
        return new Quaternionf().rotateYXZ(-yTurns * 90 * Mth.DEG_TO_RAD, -xTurns * 90 * Mth.DEG_TO_RAD, 0f);
    }

    @SubscribeEvent
    static void extract(ExtractBlockOutlineRenderStateEvent event) {
        float[] lines = lines(event.getLevel(), event.getBlockPos(), event.getBlockState());
        if (lines != null && lines.length > 0) {
            event.addCustomRenderer(new Renderer(event.getBlockPos(), lines));
        }
    }

    /** The outline segments of a device in its block coordinates, or null for any other block. */
    private static float[] lines(ClientLevel level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float seconds = (level.getGameTime() + partialTick) / 20f;
        boolean hidden = DimensionalDeviceBlock.isHidden(state);
        FloatArrayList lines = new FloatArrayList();
        if (block instanceof DimensionalConnectorBlock) {
            Direction facing = state.getValue(DimensionalConnectorBlock.FACING);
            int rotation = facing.getAxis().isVertical() ? state.getValue(DimensionalConnectorBlock.ROTATION) : 0;
            Matrix4f placed = placement(DeviceShapes.xTurns(facing),
                    facing.getAxis().isVertical() ? rotation : DeviceShapes.yTurns(facing));
            if (hidden) {
                boolean emitter = block instanceof DimensionalEmitterBlock;
                add(lines, edges(emitter ? DeviceSilhouette.EMITTER : DeviceSilhouette.RECEIVER), placed);
                if (emitter) {
                    add(lines, DeviceShapes.EMITTER_CRYSTAL_MODEL, DimensionalEmitterRenderer.partMatrix(placed,
                            EmitterAnimation.Part.CRYSTAL, EmitterAnimation.Pose.REST));
                }
            } else if (block instanceof DimensionalEmitterBlock) {
                add(lines, DeviceShapes.EMITTER_BASE_MODEL, placed);
                TileDimensionalEmitter emitter = level.getBlockEntity(pos) instanceof TileDimensionalEmitter tile ? tile : null;
                for (EmitterAnimation.Part part : EmitterAnimation.Part.values()) {
                    var pose = emitter == null ? EmitterAnimation.Pose.REST
                            : emitter.animationPose(part, partialTick);
                    var model = part == EmitterAnimation.Part.CRYSTAL ? DeviceShapes.EMITTER_CRYSTAL_MODEL : DeviceShapes.EMITTER_TIP_MODEL;
                    add(lines, model, DimensionalEmitterRenderer.partMatrix(placed, part, pose));
                }
            } else if (block instanceof DimensionalReceiverBlock) {
                add(lines, DeviceShapes.RECEIVER_BASE_MODEL, placed);
                float[] head = level.getBlockEntity(pos) instanceof TileDimensionalReceiver receiver && !receiver.isHidden()
                        ? receiver.getHeadPose(partialTick) : new float[3];
                add(lines, DeviceShapes.RECEIVER_HEAD_MODEL, DimensionalReceiverRenderer.headMatrix(facing, rotation, head));
            }
        } else if (block instanceof DimensionalControllerBlock) {
            add(lines, DeviceShapes.CONTROLLER_MODEL,
                    placement(0, DeviceShapes.yTurns(state.getValue(DimensionalControllerBlock.FACING))));
            boolean moving = state.getValue(DimensionalControllerBlock.CONNECTED);
            boolean fast = moving && level.getBlockEntity(pos) instanceof TileDimensionalController controller
                    && controller.isTransferring();
            add(lines, DeviceShapes.CONTROLLER_CRYSTAL_MODEL,
                    moving ? CrystalMotion.CONTROLLER.matrix(fast, seconds) : new Matrix4f());
        } else if (block instanceof DimensionalBatteryBlock) {
            add(lines, DeviceShapes.BATTERY_MODEL,
                    placement(0, DeviceShapes.yTurns(state.getValue(DimensionalBatteryBlock.FACING))));
            boolean moving = state.getValue(DimensionalBatteryBlock.CONNECTED);
            boolean fast = moving && level.getBlockEntity(pos) instanceof TileDimensionalBattery battery
                    && battery.isFlowing();
            add(lines, DeviceShapes.BATTERY_CRYSTAL_MODEL,
                    moving ? CrystalMotion.BATTERY.matrix(fast, seconds) : new Matrix4f());
        } else if (block instanceof CreativeDimensionalBatteryBlock) {
            Matrix4f placed = placement(0, DeviceShapes.yTurns(state.getValue(CreativeDimensionalBatteryBlock.FACING)));
            add(lines, DeviceShapes.BATTERY_MODEL, placed);
            add(lines, DeviceShapes.BATTERY_CRYSTAL_MODEL, placed);
        } else if (block instanceof TeslaBroadcasterBlock) {
            // the whole broadcaster is drawn from its lower half
            float lower = state.getValue(TeslaBroadcasterBlock.HALF) == DoubleBlockHalf.UPPER ? -1 : 0;
            Matrix4f placed = new Matrix4f().translate(0, lower, 0)
                    .mul(placement(0, DeviceShapes.yTurns(state.getValue(TeslaBroadcasterBlock.FACING))));
            if (hidden) {
                add(lines, edges(DeviceSilhouette.TESLA), placed);
                add(lines, DeviceShapes.TESLA_CRYSTAL_MODEL, new Matrix4f().translate(0, lower, 0));
            } else {
                add(lines, DeviceShapes.TESLA_MODEL, placed);
                Matrix4f crystal = new Matrix4f().translate(0, lower, 0);
                if (state.getValue(DimensionalConnectorBlock.ACTIVE)) {
                    crystal.mul(CrystalMotion.TESLA.matrix(true, seconds));
                }
                add(lines, DeviceShapes.TESLA_CRYSTAL_MODEL, crystal);
            }
        } else {
            return null;
        }
        return lines.toFloatArray();
    }

    /** Draws the segments as lines, as the game draws a block outline. */
    private static void draw(PoseStack.Pose pose, VertexConsumer buffer, float[] lines, int color, float width) {
        Vector3f normal = new Vector3f();
        for (int i = 0; i + 5 < lines.length; i += 6) {
            normal.set(lines[i + 3] - lines[i], lines[i + 4] - lines[i + 1], lines[i + 5] - lines[i + 2]);
            if (normal.lengthSquared() < 1.0E-12f) {
                continue;
            }
            normal.normalize();
            buffer.addVertex(pose, lines[i], lines[i + 1], lines[i + 2]).setColor(color).setNormal(pose, normal).setLineWidth(width);
            buffer.addVertex(pose, lines[i + 3], lines[i + 4], lines[i + 5]).setColor(color).setNormal(pose, normal).setLineWidth(width);
        }
    }

    private static int outlineColor(BlockOutlineRenderState state) {
        return state.highContrast() ? -11010079 : ARGB.black(102);
    }

    //? if >=26.4.1 {
    /*private record Renderer(BlockPos pos, float[] lines) implements CustomBlockOutlineRenderer {
        @Override
        public boolean render(BlockOutlineRenderState state, net.minecraft.client.renderer.SubmitNodeCollector collector,
                              PoseStack poseStack, LevelRenderState levelState) {
            Vec3 camera = levelState.cameraRenderState.pos;
            var gameRenderer = Minecraft.getInstance().gameRenderer;
            float width = gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
            poseStack.pushPose();
            poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            if (state.highContrast()) {
                collector.submitCustomGeometry(poseStack, RenderTypes.lines(),
                        (pose, buffer) -> draw(pose, buffer, lines, -16777216, 7.0F));
            }
            var type = state.highContrast() ? RenderTypes.linesDepthBias()
                    : gameRenderer.useImprovedTransparency() ? RenderTypes.linesTranslucentNoDepthWrite()
                    : RenderTypes.linesTranslucent();
            int color = outlineColor(state);
            collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> draw(pose, buffer, lines, color, width));
            poseStack.popPose();
            return true;
        }
    }
    *///?} elif >=26.3 {
    /*private record Renderer(BlockPos pos, float[] lines) implements CustomBlockOutlineRenderer {
        @Override
        public boolean render(BlockOutlineRenderState state, net.minecraft.client.renderer.SubmitNodeCollector collector,
                              PoseStack poseStack, LevelRenderState levelState) {
            Vec3 camera = levelState.cameraRenderState.pos;
            var gameRenderer = Minecraft.getInstance().gameRenderer;
            float width = gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
            poseStack.pushPose();
            poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            if (state.highContrast()) {
                collector.submitCustomGeometry(poseStack, RenderTypes.secondaryBlockOutline(),
                        (pose, buffer) -> draw(pose, buffer, lines, -16777216, 7.0F));
            }
            var type = state.highContrast() ? RenderTypes.linesDepthBias()
                    : gameRenderer.useImprovedTransparency() ? RenderTypes.linesTranslucentNoDepthWrite()
                    : RenderTypes.linesTranslucent();
            int color = outlineColor(state);
            collector.submitCustomGeometry(poseStack, type, (pose, buffer) -> draw(pose, buffer, lines, color, width));
            poseStack.popPose();
            return true;
        }
    }
    *///?} else {
    private record Renderer(BlockPos pos, float[] lines) implements CustomBlockOutlineRenderer {
        @Override
        public boolean render(BlockOutlineRenderState state, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffer,
                              PoseStack poseStack, boolean translucentPass, LevelRenderState levelState) {
            // the game asks twice, before and after translucent blocks; draw once, in the pass of the block
            if (state.isTranslucent() != translucentPass) {
                return true;
            }
            Vec3 camera = levelState.cameraRenderState.pos;
            float width = Minecraft.getInstance().gameRenderer.getGameRenderState().windowRenderState.appropriateLineWidth;
            poseStack.pushPose();
            poseStack.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            if (state.highContrast()) {
                draw(poseStack.last(), buffer.getBuffer(RenderTypes.secondaryBlockOutline()), lines, -16777216, 7.0F);
            }
            draw(poseStack.last(), buffer.getBuffer(RenderTypes.lines()), lines, outlineColor(state), width);
            buffer.endLastBatch();
            poseStack.popPose();
            return true;
        }
    }
    //?}
}
