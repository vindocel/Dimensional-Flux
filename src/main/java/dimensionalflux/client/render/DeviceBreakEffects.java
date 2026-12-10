package dimensionalflux.client.render;

import dimensionalflux.DimensionalFlux;
import dimensionalflux.client.DimensionalColorHandler;
import dimensionalflux.common.block.TeslaBroadcasterBlock;
import dimensionalflux.common.device.TileDimensionalDevice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientBlockExtensions;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/** A fixed number of material fragments using isolated, single-face crops of each device's textures. */
public final class DeviceBreakEffects implements IClientBlockExtensions {
    public static final DeviceBreakEffects EMITTER = new DeviceBreakEffects("emitter", 56, false);
    public static final DeviceBreakEffects RECEIVER = new DeviceBreakEffects("receiver", 56, false);
    public static final DeviceBreakEffects CONTROLLER = new DeviceBreakEffects("controller", 64, false);
    public static final DeviceBreakEffects BATTERY = new DeviceBreakEffects("battery", 64, false);
    public static final DeviceBreakEffects TESLA = new DeviceBreakEffects("tesla", 80, true);

    private final Identifier casing;
    private final Identifier trim;
    private final Identifier copper;
    private final Identifier marker;
    private final int budget;
    private final TeslaBursts teslaBursts;

    private DeviceBreakEffects(String name, int budget, boolean twoBlocksTall) {
        String prefix = "block/debris/" + name + "_";
        casing = DimensionalFlux.location(prefix + "casing");
        trim = DimensionalFlux.location(prefix + "trim");
        copper = DimensionalFlux.location(prefix + "copper");
        marker = DimensionalFlux.location(prefix + "marker");
        this.budget = budget;
        teslaBursts = twoBlocksTall ? new TeslaBursts() : null;
    }

    @Override
    public boolean addDestroyEffects(BlockState state, Level level, BlockPos pos, ParticleEngine engine) {
        if (!(level instanceof ClientLevel clientLevel)) {
            return false;
        }
        BlockPos origin = pos;
        BlockState placedState = state;
        if (teslaBursts != null) {
            if (state.getValue(TeslaBroadcasterBlock.HALF) == DoubleBlockHalf.UPPER) {
                origin = pos.below();
                placedState = state.setValue(TeslaBroadcasterBlock.HALF, DoubleBlockHalf.LOWER);
            }
            if (!teslaBursts.firstAt(clientLevel, origin)) {
                return true;
            }
        }

        Minecraft minecraft = Minecraft.getInstance();
        int count = switch (minecraft.options.particles().get()) {
            case ALL -> budget;
            case DECREASED -> budget * 2 / 3;
            case MINIMAL -> budget / 3;
        };
        int tint = DimensionalColorHandler.NO_NETWORK_DEVICE_COLOR;
        if (level.getBlockState(origin).is(state.getBlock())
                && level.getBlockEntity(origin) instanceof TileDimensionalDevice device) {
            tint = DimensionalColorHandler.getDeviceColor(device, 0);
        }

        var atlas = minecraft.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        var casingSprite = atlas.getSprite(casing);
        var trimSprite = atlas.getSprite(trim);
        var copperSprite = atlas.getSprite(copper);
        var markerSprite = atlas.getSprite(marker);
        var shape = placedState.getShape(level, origin);
        AABB bounds = shape.isEmpty() ? new AABB(0, 0, 0, 1, teslaBursts == null ? 1 : 2, 1) : shape.bounds();
        RandomSource random = level.getRandom();
        for (int i = 0; i < count; i++) {
            boolean tinted = i % 7 == 2;
            var sprite = tinted ? markerSprite : i % 5 == 1 ? copperSprite : i % 3 == 0 ? trimSprite : casingSprite;
            double dx = random.nextDouble() - .5, dy = random.nextDouble() - .5, dz = random.nextDouble() - .5;
            double x = origin.getX() + Mth.lerp(.5 + dx * .74, bounds.minX, bounds.maxX);
            double y = origin.getY() + Mth.lerp(.5 + dy * .74, bounds.minY, bounds.maxY);
            double z = origin.getZ() + Mth.lerp(.5 + dz * .74, bounds.minZ, bounds.maxZ);
            var fragment = new Fragment(clientLevel, x, y, z, sprite, tinted ? tint : 0xFFFFFF, random);
            fragment.setParticleSpeed(dx * .24, .065 + dy * .145, dz * .24);
            engine.add(fragment);
        }
        return true;
    }

    /** The second half can send its own break event, especially to observers in creative mode. */
    private static final class TeslaBursts {
        private final Map<BlockPos, Long> recent = new HashMap<>();
        private WeakReference<ClientLevel> level = new WeakReference<>(null);
        private long lastTick;

        boolean firstAt(ClientLevel current, BlockPos origin) {
            long tick = current.getGameTime();
            if (level.get() != current || tick < lastTick) {
                recent.clear();
                level = new WeakReference<>(current);
            } else if (tick != lastTick) {
                recent.values().removeIf(time -> tick - time > 2);
            }
            lastTick = tick;
            return recent.putIfAbsent(origin.immutable(), tick) == null;
        }
    }

    private static final class Fragment extends SingleQuadParticle {
        Fragment(ClientLevel level, double x, double y, double z, TextureAtlasSprite sprite,
                 int tint, RandomSource random) {
            super(level, x, y, z, sprite);
            gravity = .75F;
            friction = .91F;
            lifetime = 13 + random.nextInt(8);
            quadSize = .055F + random.nextFloat() * .035F;
            setSize(.08F, .08F);
            float shade = .83F + random.nextFloat() * .17F;
            setColor(shade * channel(tint >> 16), shade * channel(tint >> 8), shade * channel(tint));
        }

        private static float channel(int value) {
            return Mth.lerp(.20F, (value & 0xFF) / 255F, 1F);
        }

        @Override
        protected Layer getLayer() {
            return Layer.bySprite(sprite);
        }
    }
}
