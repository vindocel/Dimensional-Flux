package dimensionalflux.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.client.ClientCompat;
import dimensionalflux.client.DimensionalColorHandler;
import dimensionalflux.common.block.DeviceShapes;
import dimensionalflux.common.block.DimensionalConnectorBlock;
import dimensionalflux.common.device.EmitterAnimation.Part;
import dimensionalflux.common.device.EmitterAnimation.Pose;
import dimensionalflux.common.device.TileDimensionalEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Map;

/** Renders the four floating tips and the core independently of the fixed Emitter body. */
public final class DimensionalEmitterRenderer
        implements BlockEntityRenderer<TileDimensionalEmitter, DimensionalEmitterRenderer.State> {
    private static final String TIP_NAME = "dimensional_emitter_tip";
    private static final String CRYSTAL_NAME = "dimensional_emitter_crystal";
    private static final String CRYSTAL_IDLE_NAME = "dimensional_emitter_crystal_idle";
    private static final Map<Part, TipModel> TIPS = Map.of(
            Part.NORTH_WEST, new TipModel(TIP_NAME),
            Part.NORTH_EAST, new TipModel(TIP_NAME + "_ne"),
            Part.SOUTH_WEST, new TipModel(TIP_NAME + "_sw"),
            Part.SOUTH_EAST, new TipModel(TIP_NAME + "_se"));
    private static final StandaloneModelKey<BlockStateModelPart> CRYSTAL = key(CRYSTAL_NAME);
    private static final StandaloneModelKey<BlockStateModelPart> CRYSTAL_IDLE = key(CRYSTAL_IDLE_NAME);
    private static final Part[] PARTS = Part.values();
    private static final int[] NO_TINTS = new int[0];

    private static StandaloneModelKey<BlockStateModelPart> key(String name) {
        return new StandaloneModelKey<>(() -> DimensionalFlux.MODID + ":" + name);
    }

    private record TipModel(String name, StandaloneModelKey<BlockStateModelPart> modelKey) {
        private TipModel(String name) {
            this(name, key(name));
        }
    }

    public static void registerModels(ModelEvent.RegisterStandalone event) {
        for (TipModel tip : TIPS.values()) {
            event.register(tip.modelKey(), SimpleUnbakedStandaloneModel.simpleModelWrapper(DimensionalFlux.location("block/" + tip.name())));
        }
        event.register(CRYSTAL, SimpleUnbakedStandaloneModel.simpleModelWrapper(DimensionalFlux.location("block/" + CRYSTAL_NAME)));
        event.register(CRYSTAL_IDLE, SimpleUnbakedStandaloneModel.simpleModelWrapper(DimensionalFlux.location("block/" + CRYSTAL_IDLE_NAME)));
    }

    public static final class State extends BlockEntityRenderState {
        private Direction facing = Direction.NORTH;
        private int rotation;
        private boolean active;
        private boolean hidden;
        private final Pose[] poses = new Pose[PARTS.length];
        private final int[] tints = new int[1];
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TileDimensionalEmitter entity, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, camera, overlay);
        state.hidden = entity.isHidden();
        if (state.hidden) {
            return;
        }
        BlockState block = entity.getBlockState();
        state.facing = block.getValue(DimensionalConnectorBlock.FACING);
        state.rotation = block.getValue(DimensionalConnectorBlock.ROTATION);
        state.active = block.getValue(DimensionalConnectorBlock.ACTIVE);
        state.tints[0] = DimensionalColorHandler.getDeviceColor(entity, 0) | 0xFF000000;
        for (Part part : PARTS) {
            state.poses[part.ordinal()] = entity.animationPose(part, partialTick);
        }
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.hidden) {
            return;
        }
        var models = Minecraft.getInstance().getModelManager();
        var crystal = models.getStandaloneModel(state.active ? CRYSTAL : CRYSTAL_IDLE);
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        ClientCompat.rotate(stack, DeviceOutline.placementRotation(DeviceShapes.xTurns(state.facing),
                state.facing.getAxis().isVertical() ? state.rotation : DeviceShapes.yTurns(state.facing)));
        stack.translate(-0.5, -0.5, -0.5);
        for (Part part : PARTS) {
            boolean isCrystal = part == Part.CRYSTAL;
            var model = isCrystal ? crystal : models.getStandaloneModel(TIPS.get(part).modelKey());
            if (model == null) {
                continue;
            }
            Pose pose = state.poses[part.ordinal()];
            stack.pushPose();
            stack.translate((part.x + pose.x()) / 16f, (part.y + pose.y()) / 16f, (part.z + pose.z()) / 16f);
            ClientCompat.rotate(stack, partRotation(pose));
            if (isCrystal) {
                stack.translate(-part.x / 16f, -part.y / 16f, -part.z / 16f);
            }
            collector.submitBlockModel(stack, ClientCompat.cutoutBlockSheet(), List.of(model),
                    isCrystal ? NO_TINTS : state.tints, isCrystal ? LightCoordsUtil.FULL_BRIGHT : state.lightCoords,
                    OverlayTexture.NO_OVERLAY, 0);
            stack.popPose();
        }
        stack.popPose();
    }

    static Matrix4f partMatrix(Matrix4f placement, Part part, Pose pose) {
        Matrix4f matrix = new Matrix4f(placement)
                .translate((part.x + pose.x()) / 16f, (part.y + pose.y()) / 16f, (part.z + pose.z()) / 16f)
                .rotate(partRotation(pose));
        return part == Part.CRYSTAL ? matrix.translate(-part.x / 16f, -part.y / 16f, -part.z / 16f) : matrix;
    }

    private static Quaternionf partRotation(Pose pose) {
        return new Quaternionf().rotateZYX(pose.roll() * Mth.DEG_TO_RAD,
                pose.yaw() * Mth.DEG_TO_RAD, pose.pitch() * Mth.DEG_TO_RAD);
    }
}
