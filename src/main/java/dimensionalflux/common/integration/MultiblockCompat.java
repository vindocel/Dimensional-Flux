package dimensionalflux.common.integration;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Multi-block machines of other mods that Dimensional Flux treats as one machine: the Dimensional Flux Miner and the
 * Bigger Reactors Rework battery. Each is powered through a single block, listed once under its own name and drawn
 * whole in the Tesla Broadcaster's area preview. Every other block is a machine of its own.
 */
public final class MultiblockCompat {

    /** The most blocks a machine sends for the area preview: a Bigger Reactors battery of up to 4,096 blocks. */
    public static final int MAX_PARTS = BatteryCompat.MAX_PREVIEW_BLOCKS;

    private MultiblockCompat() {
    }

    /** The position that groups the blocks of one machine, or null when the block is a machine of its own. */
    @Nullable
    public static BlockPos groupKey(BlockEntity be) {
        BlockPos miner = MinerCompat.groupKey(be);
        return miner != null ? miner : BatteryCompat.groupKey(be);
    }

    /** The block that stands for the whole machine in lists. */
    public static BlockState displayState(BlockEntity be) {
        if (MinerCompat.controller(be) != null) return MinerCompat.displayState(be);
        BlockState battery = BatteryCompat.displayState(be);
        return battery != null ? battery : be.getBlockState();
    }

    /** Every block of the multi-block machine a block belongs to, with their states; empty for anything else. */
    public static List<Map.Entry<BlockPos, BlockState>> structure(BlockEntity be) {
        var miner = MinerCompat.structure(be);
        return !miner.isEmpty() ? miner : BatteryCompat.structure(be);
    }

    /** The look of a formed Dimensional Flux Miner, for its assembled model; empty for anything else. */
    public static String stageKey(BlockEntity be) {
        return MinerCompat.stageKey(be);
    }

    /** The translation key of a machine's default name: the whole machine, or the block's own name. */
    public static String nameKey(BlockState state) {
        if (MinerCompat.isMiner(state)) return MinerCompat.MINER_NAME;
        if (BatteryCompat.isBattery(state)) return BatteryCompat.BATTERY_NAME;
        return state.getBlock().getDescriptionId();
    }

    /** The default name of a machine in the player's language: the whole machine, or the block's own name. */
    public static String displayName(BlockState state) {
        String key = nameKey(state);
        return key.equals(state.getBlock().getDescriptionId()) ? state.getBlock().getName().getString()
                : net.minecraft.locale.Language.getInstance().getOrDefault(key);
    }
}
