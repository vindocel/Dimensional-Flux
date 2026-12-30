package dimensionalflux.common.device;

import dimensionalflux.common.integration.MultiblockCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The machines that have a Receiver mounted on them, whatever network that Receiver is on. A Tesla Broadcaster leaves
 * these machines alone unless the player lets it feed them too. A Receiver counts while it is loaded, linked to a
 * network and mounted on a block with energy, also while a redstone signal stops it or its network has nothing to
 * give. Server only.
 */
public final class ReceiverLocks {

    /** The machine each counted Receiver is mounted on, by dimension and Receiver position. */
    private static final Map<ResourceKey<Level>, Map<BlockPos, BlockPos>> MACHINES = new HashMap<>();
    /** Raised on every change, so broadcasters look their machines up again only when needed. */
    private static int sVersion;

    private ReceiverLocks() {
    }

    /** Records the machine a Receiver is mounted on, or forgets the Receiver when {@code machine} is null. */
    static void update(GlobalPos receiver, @Nullable BlockPos machine) {
        if (machine == null) {
            var receivers = MACHINES.get(receiver.dimension());
            if (receivers != null && receivers.remove(receiver.pos()) != null) sVersion++;
        } else if (!machine.equals(MACHINES.computeIfAbsent(receiver.dimension(), unused -> new HashMap<>())
                .put(receiver.pos(), machine))) {
            sVersion++;
        }
    }

    static int version() {
        return sVersion;
    }

    /** Forgets every Receiver when the server stops. */
    public static void clear() {
        MACHINES.clear();
        sVersion++;
    }

    /** The machines of one level that have a Receiver on them now. */
    static View in(Level level) {
        return new View(level);
    }

    /** A Receiver on any block of a multi-block machine counts for the whole machine. */
    static final class View {

        private final Level level;
        private final Set<BlockPos> machines;
        /** The multi-block machines, worked out once the first multi-block machine is asked about. */
        @Nullable
        private Set<BlockPos> groups;

        private View(Level level) {
            this.level = level;
            this.machines = new HashSet<>(MACHINES.getOrDefault(level.dimension(), Map.of()).values());
        }

        boolean isEmpty() {
            return machines.isEmpty();
        }

        boolean covers(BlockEntity machine) {
            if (machines.isEmpty()) return false;
            if (machines.contains(machine.getBlockPos())) return true;
            BlockPos group = MultiblockCompat.groupKey(machine);
            return group != null && groups().contains(group);
        }

        private Set<BlockPos> groups() {
            if (groups == null) {
                groups = new HashSet<>();
                for (BlockPos pos : machines) {
                    BlockEntity block = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
                    BlockPos group = block == null ? null : MultiblockCompat.groupKey(block);
                    if (group != null) groups.add(group);
                }
            }
            return groups;
        }
    }
}
