package dimensionalflux.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dimensionalflux.client.ClientCompat;
import dimensionalflux.common.block.DeviceShapes;
import dimensionalflux.common.block.DimensionalControllerBlock;
import dimensionalflux.common.connection.NetworkStatistics;
import dimensionalflux.common.device.TileDimensionalController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

import java.util.ArrayList;
import java.util.List;

/**
 * The floating crystal and the independently lit lenses of the Dimensional Controller.
 */
public class DimensionalControllerRenderer extends FloatingCrystalRenderer<TileDimensionalController> {

    public static final StandaloneModelKey<BlockStateModelPart> CRYSTAL = crystal("dimensional_controller_crystal");
    public static final StandaloneModelKey<BlockStateModelPart> CRYSTAL_OFFLINE =
            crystal("dimensional_controller_crystal_offline");

    public static final BlockEntityRendererProvider<TileDimensionalController, State> PROVIDER =
            context -> new DimensionalControllerRenderer();

    private enum Light {
        EMITTER("emitter"), RECEIVER("receiver"), TESLA("tesla"), BATTERY("battery"),
        FRONT_CENTER("front_center"), FRONT_INNER("front_inner"), FRONT_OUTER("front_outer"),
        REAR_GREEN("rear_green"), REAR_BLUE("rear_blue"), BATTERY_DISCHARGE("battery_discharge");

        private final StandaloneModelKey<BlockStateModelPart> model;

        Light(String name) {
            model = crystal("dimensional_controller_indicator_" + name);
        }

        int bit() {
            return 1 << ordinal();
        }
    }

    private static final Light[] LIGHTS = Light.values();
    private static final StandaloneModelKey<BlockStateModelPart> BATTERY_DISCHARGE_DIM =
            crystal("dimensional_controller_indicator_battery_discharge_dim");
    private static final int[] FRONT_PHASES = {
            Light.FRONT_CENTER.bit(),
            Light.FRONT_CENTER.bit() | Light.FRONT_INNER.bit(),
            Light.FRONT_CENTER.bit() | Light.FRONT_INNER.bit() | Light.FRONT_OUTER.bit(),
            0
    };
    private static final int[] NO_TINTS = {};

    private static class ControllerState extends State {
        int lights;
        boolean dimDischarge;
        Direction facing;
    }

    private DimensionalControllerRenderer() {
        super(CRYSTAL, CRYSTAL_OFFLINE, CrystalMotion.CONTROLLER);
    }

    public static void registerIndicatorModels(ModelEvent.RegisterStandalone event) {
        for (Light light : LIGHTS) {
            event.register(light.model, SimpleUnbakedStandaloneModel.simpleModelWrapper(modelOf(light.model)));
        }
        event.register(BATTERY_DISCHARGE_DIM,
                SimpleUnbakedStandaloneModel.simpleModelWrapper(modelOf(BATTERY_DISCHARGE_DIM)));
    }

    @Override
    public State createRenderState() {
        return new ControllerState();
    }

    @Override
    public void extractRenderState(TileDimensionalController device, State state, float partialTick, Vec3 camera,
                                   ModelFeatureRenderer.CrumblingOverlay overlay) {
        super.extractRenderState(device, state, partialTick, camera, overlay);
        var controller = (ControllerState) state;
        controller.lights = 0;
        controller.dimDischarge = false;
        if (!state.connected || state.hidden || device.getLevel() == null) {
            return;
        }
        controller.facing = device.getBlockState().getValue(DimensionalControllerBlock.FACING);
        long gameTime = device.getLevel().getGameTime();
        boolean bright = Math.floorMod(gameTime, 20) + partialTick < 10;
        boolean discharging = device.hasDeviceActivity(NetworkStatistics.BATTERY_DISCHARGING);
        if (bright) {
            controller.lights |= indicator(device, NetworkStatistics.EMITTER_ACTIVE, Light.EMITTER);
            controller.lights |= indicator(device, NetworkStatistics.RECEIVER_ACTIVE, Light.RECEIVER);
            controller.lights |= indicator(device, NetworkStatistics.TESLA_ACTIVE, Light.TESLA);
            controller.lights |= discharging ? Light.BATTERY_DISCHARGE.bit()
                    : indicator(device, NetworkStatistics.BATTERY_CHARGING, Light.BATTERY);
        }
        controller.dimDischarge = discharging && !bright;
        if (device.hasActiveIndicators()) {
            long elapsed = Math.max(0, gameTime - device.indicatorCycleStart());
            double ticks = elapsed % 20 + partialTick;
            double clock = device.hasFastIndicators() ? ticks * 2 : ticks;
            controller.lights |= FRONT_PHASES[(int) (clock / 5) % FRONT_PHASES.length];
            controller.lights |= Light.REAR_GREEN.bit() | Light.REAR_BLUE.bit();
        }
    }

    private static int indicator(TileDimensionalController device, int activity, Light light) {
        return device.hasDeviceActivity(activity) ? light.bit() : 0;
    }

    @Override
    public void submit(State state, PoseStack stack, SubmitNodeCollector collector, CameraRenderState camera) {
        super.submit(state, stack, collector, camera);
        var controller = (ControllerState) state;
        if (controller.lights == 0 && !controller.dimDischarge) {
            return;
        }
        var models = Minecraft.getInstance().getModelManager();
        stack.pushPose();
        stack.translate(0.5, 0.5, 0.5);
        ClientCompat.rotate(stack, DeviceOutline.placementRotation(0, DeviceShapes.yTurns(controller.facing)));
        stack.translate(-0.5, -0.5, -0.5);
        var renderType = ClientCompat.cutoutBlockSheet();
        if (controller.lights != 0) {
            var litModels = new ArrayList<BlockStateModelPart>(Integer.bitCount(controller.lights));
            for (int remaining = controller.lights; remaining != 0; remaining &= remaining - 1) {
                Light light = LIGHTS[Integer.numberOfTrailingZeros(remaining)];
                BlockStateModelPart part = models.getStandaloneModel(light.model);
                if (part != null) litModels.add(part);
            }
            if (!litModels.isEmpty()) {
                collector.submitBlockModel(stack, renderType, litModels, NO_TINTS,
                        LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            }
        }
        if (controller.dimDischarge) {
            BlockStateModelPart dimPart = models.getStandaloneModel(BATTERY_DISCHARGE_DIM);
            if (dimPart != null) {
                collector.submitBlockModel(stack, renderType, List.of(dimPart),
                        NO_TINTS, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            }
        }
        stack.popPose();
    }

    @Override
    protected boolean isFlowing(TileDimensionalController device) {
        return device.isTransferring();
    }

    @Override
    protected boolean isConnected(TileDimensionalController device) {
        var state = device.getBlockState();
        return state.hasProperty(DimensionalControllerBlock.CONNECTED) && state.getValue(DimensionalControllerBlock.CONNECTED);
    }
}
