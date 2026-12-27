package dimensionalflux.common.integration;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Optional integration with Bigger Reactors Rework, without a compile dependency. An assembled battery is a
 * multiblock whose energy ports all feed the same store, so Dimensional Flux treats it like the Dimensional Flux
 * Miner: one machine, powered by a Tesla Broadcaster through a single port, listed once as the Bigger Reactors
 * battery, and drawn whole in the area preview. Without the mod, or for a battery that is not assembled, nothing here
 * matches and every block stays a machine of its own.
 */
public final class BatteryCompat {

    public static final String MODID = "biggerreactorsrework";
    private static final String TILE_PACKAGE = "biggerreactorsrework.multiblocks.battery.tiles.";
    private static final Identifier TERMINAL_BLOCK = Identifier.fromNamespaceAndPath(MODID, "battery_terminal");
    /** Translation key of the grouped machine's name. */
    public static final String BATTERY_NAME = "gui.dimensionalflux.compat.brr_battery";
    /** The largest battery whose blocks are sent for the area preview; a larger one shows as a single block. */
    static final int MAX_PREVIEW_BLOCKS = 4096;

    private BatteryCompat() {
    }

    private static final Map<String, java.util.Optional<Method>> NAMED = new ConcurrentHashMap<>();

    @Nullable
    private static Object call(Object target, String name) {
        try {
            String key = target.getClass().getName() + "#" + name;
            java.util.Optional<Method> method = NAMED.get(key);
            if (method == null) {
                try {
                    method = java.util.Optional.of(target.getClass().getMethod(name));
                } catch (NoSuchMethodException e) {
                    method = java.util.Optional.empty();
                }
                NAMED.put(key, method);
            }
            return method.isPresent() ? method.get().invoke(target) : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The controller of the assembled battery a block belongs to, or null. */
    @Nullable
    private static Object controller(BlockEntity be) {
        if (!be.getClass().getName().startsWith(TILE_PACKAGE)) {
            return null;
        }
        Object controller = call(be, "nullableController");
        if (controller == null) {
            return null;
        }
        return call(controller, "assemblyState") instanceof Enum<?> state && state.name().equals("ASSEMBLED") ? controller : null;
    }

    @Nullable
    private static BlockPos corner(Object controller, String name) {
        Object vector = call(controller, name);
        if (vector instanceof org.joml.Vector3ic v) {
            return new BlockPos(v.x(), v.y(), v.z());
        }
        return null;
    }

    /** The position that groups the blocks of one battery (its lowest corner), or null. */
    @Nullable
    public static BlockPos groupKey(BlockEntity be) {
        Object controller = controller(be);
        return controller == null ? null : corner(controller, "min");
    }

    /** The block that stands for the whole battery in lists: its terminal. */
    @Nullable
    public static BlockState displayState(BlockEntity be) {
        if (controller(be) == null) return null;
        return BuiltInRegistries.BLOCK.getOptional(TERMINAL_BLOCK).map(Block::defaultBlockState).orElse(null);
    }

    /** Every block of the assembled battery a block belongs to, with their states; empty for anything else. */
    public static List<Map.Entry<BlockPos, BlockState>> structure(BlockEntity be) {
        Object controller = controller(be);
        Level level = be.getLevel();
        if (controller == null || level == null) return List.of();
        BlockPos min = corner(controller, "min"), max = corner(controller, "max");
        if (min == null || max == null) return List.of();
        long volume = (long) (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
        if (volume <= 0 || volume > MAX_PREVIEW_BLOCKS) return List.of();
        List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>((int) volume);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockState state = level.getBlockState(pos);
            if (!state.isAir()) {
                blocks.add(Map.entry(pos.immutable(), state));
            }
        }
        return blocks;
    }

    /** Whether a block state is the battery terminal, which lists the whole battery. */
    public static boolean isBattery(BlockState state) {
        return TERMINAL_BLOCK.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }
}
