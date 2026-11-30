package dimensionalflux.common.device;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.common.util.MachineEnergy;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.util.WirelessCharging;
import dimensionalflux.common.connection.TransferHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Delivers network energy to machines in priority order, with optional equal sharing within a priority, and
 * charges eligible players in the area. The device transfer limit caps the combined delivery per cycle.
 */
public class TeslaBroadcasterHandler extends TransferHandler {

    /**
     * A machine of the area, the face it accepts energy on, and a cache of its energy handler, so the handler is not
     * looked up again on every simulation and delivery; the game clears the cache when the machine changes.
     */
    public record Target(BlockEntity entity, Direction side,
                         @Nullable net.neoforged.neoforge.capabilities.BlockCapabilityCache<net.neoforged.neoforge.transfer.energy.EnergyHandler, Direction> cache) {

        public static Target of(BlockEntity entity, Direction side) {
            return new Target(entity, side, entity.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                    ? net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(
                            net.neoforged.neoforge.capabilities.Capabilities.Energy.BLOCK, level, entity.getBlockPos(), side)
                    : null);
        }

        /** The machine's energy handler on its face, or null when it is gone, blacklisted or has none there. */
        @Nullable
        net.neoforged.neoforge.transfer.energy.EnergyHandler handler() {
            if (cache == null) return MachineEnergy.machine(entity, side);
            if (entity.isRemoved() || MachineEnergy.isBlockBlacklisted(entity.getBlockState())) return null;
            return cache.getCapability();
        }
    }

    @Nullable
    private final TileTeslaBroadcaster mDevice;
    private List<Target> mTargets = new ArrayList<>();
    private long mDesired;
    private long mInventoryDelivered;
    private long pendingInput, lastInput;
    /** Energy each machine received in the last cycle, for the network connections list. */
    private final Map<BlockPos, Long> mDelivered = new LinkedHashMap<>();
    private final Map<BlockPos, dimensionalflux.common.util.TransferHistory> mHistories = new LinkedHashMap<>();

    public TeslaBroadcasterHandler() {
        this(null);
    }

    public TeslaBroadcasterHandler(@Nullable TileTeslaBroadcaster device) {
        super(DimensionalConfig.defaultLimit);
        mDevice = device;
    }

    public void setTargets(@Nonnull List<Target> targets) {
        mTargets = targets;
        mDelivered.keySet().removeIf(pos -> targets.stream().noneMatch(t -> t.entity().getBlockPos().equals(pos)));
        mHistories.keySet().retainAll(targets.stream().map(t -> t.entity().getBlockPos()).collect(java.util.stream.Collectors.toSet()));
    }

    /** Samples the previous completed cycle, including zero delivery while idle. */
    public void recordMachineHistory(boolean connected) {
        for (Target target : mTargets) {
            BlockPos pos = target.entity().getBlockPos();
            mHistories.computeIfAbsent(pos.immutable(), unused -> new dimensionalflux.common.util.TransferHistory(30))
                    .record(0, connected ? getDelivered(pos) : 0);
        }
    }

    public long[] getMachineHistory(BlockPos pos) {
        var history = mHistories.get(pos);
        return history == null ? new long[0] : history.output();
    }

    public List<Target> getTargets() {
        return mTargets;
    }

    /** @return the energy a machine received in the last cycle */
    public long getDelivered(BlockPos pos) {
        return mDelivered.getOrDefault(pos, 0L);
    }

    @Override
    public void onCycleStart() {
        if (isHalted()) {
            mDesired = 0;
            return;
        }
        long machines = sendToMachines(getLimit(), true, false);
        mDesired = machines + chargePlayers(getLimit() - machines, true, 0);
    }

    @Override
    public void onCycleEnd() {
        long budget = isHalted() ? 0 : Math.min(mBuffer, getLimit());
        mInventoryDelivered = 0;
        mBuffer += mChange = -deliver(budget, false);
        lastInput = pendingInput;
        pendingInput = 0;
    }

    /** What is left of the limit after this cycle's delivery. */
    private long remainingLimit() {
        return Math.max(0, getLimit() - Math.max(0, -mChange));
    }

    @Override
    public long backupDemand(long shortfall) {
        if (isHalted() || shortfall <= 0) return 0;
        long budget = Math.min(shortfall, remainingLimit());
        long machines = sendToMachines(budget, true, true);
        return machines + chargePlayers(budget - machines, true, mInventoryDelivered);
    }

    @Override
    public long deliverFromBackup(long energy) {
        if (energy <= 0) return 0;
        mBuffer += energy;
        long sent = deliver(Math.min(mBuffer, remainingLimit()), true);
        mBuffer -= sent;
        mChange -= sent;
        return sent;
    }

    private long deliver(long budget, boolean adding) {
        long sent = sendToMachines(budget, false, adding);
        long inventory = chargePlayers(budget - sent, false, mInventoryDelivered);
        mInventoryDelivered += inventory;
        if (inventory > 0 && mDevice != null) {
            mDevice.getNetwork().getStatistics().recordInventoryConsumption(inventory);
        }
        return sent + inventory;
    }

    @Override
    public void addToBuffer(long energy) {
        mBuffer += energy;
        pendingInput += energy;
    }

    public long getLastInput() {
        return lastInput;
    }

    @Override
    public long getRequest() {
        return Math.max(mDesired - mBuffer, 0);
    }

    @Override
    public long getCycleDemand() {
        return mDesired;
    }

    @Override
    public void onNetworkChanged() {
        super.onNetworkChanged();
        pendingInput = lastInput = 0;
        mInventoryDelivered = 0;
        mDelivered.clear();
        mPlayerTargets.invalidate();
    }

    /**
     * Demand is measured without dividing it: sharing is a delivery policy, not a reduction in demand. By default
     * machines take what they accept in priority order. Equal sharing must be enabled on the broadcaster.
     */
    private long sendToMachines(long energy, boolean simulate, boolean adding) {
        if (!simulate && !adding) {
            mDelivered.replaceAll((pos, amount) -> 0L);
        }
        if (energy <= 0 || mTargets.isEmpty()) {
            return 0;
        }
        // each machine's handler is resolved once for this pass, kept beside its target
        List<Ready> ready = new ArrayList<>(mTargets.size());
        for (Target t : mTargets) {
            var handler = t.entity().isRemoved() ? null : t.handler();
            if (handler != null) {
                var settings = settings(t);
                long cap = settings.cap();
                if (adding) cap -= getDelivered(t.entity().getBlockPos());
                if (cap > 0) ready.add(new Ready(t, handler, settings.order(), cap));
            }
        }
        ready.sort(java.util.Comparator.comparingInt(Ready::priority).reversed()
                .thenComparing(r -> r.target().entity().getBlockPos()));
        boolean share = !simulate && mDevice != null && mDevice.isSharingEqually();
        long remaining = energy;
        int i = 0, n = ready.size();
        while (i < n && remaining > 0) {
            // one priority group
            int order = ready.get(i).priority();
            int end = i;
            while (end < n && ready.get(end).priority() == order) {
                end++;
            }
            long[] shares = share ? equalShares(ready.subList(i, end), remaining) : null;
            for (int k = i; k < end && remaining > 0; k++) {
                Ready r = ready.get(k);
                Target t = r.target();
                long offer = Math.min(remaining, r.cap());
                if (shares != null) offer = Math.min(offer, shares[k - i]);
                long sent = offer <= 0 ? 0 : MachineEnergy.insert(r.handler(), offer, simulate);
                remaining -= sent;
                if (!simulate) {
                    if (adding) mDelivered.merge(t.entity().getBlockPos(), sent, Long::sum);
                    else mDelivered.put(t.entity().getBlockPos(), sent);
                    if (mDevice != null && sent > 0) {
                        mDevice.getNetwork().getStatistics().recordTeslaConsumption(mDevice, t.entity(), sent);
                    }
                }
            }
            i = end;
        }
        return energy - remaining;
    }

    /**
     * Splits this priority's budget among its current demands. Small demands are satisfied first for allocation
     * purposes, leaving their unused shares for the others; delivery itself keeps the stable machine order.
     */
    private long[] equalShares(List<Ready> group, long energy) {
        long[] demand = new long[group.size()];
        List<Integer> order = new ArrayList<>(group.size());
        for (int i = 0; i < group.size(); i++) {
            Ready ready = group.get(i);
            demand[i] = MachineEnergy.insert(ready.handler(), Math.min(energy, ready.cap()), true);
            order.add(i);
        }
        order.sort(java.util.Comparator.comparingLong(i -> demand[i]));
        long[] shares = new long[group.size()];
        int count = group.size();
        for (int index : order) {
            long offered = Math.min(demand[index], energy / count--);
            shares[index] = offered;
            energy -= offered;
        }
        return shares;
    }

    /** A target with its handler and settings, resolved once per pass. */
    private record Ready(Target target, net.neoforged.neoforge.transfer.energy.EnergyHandler handler, int priority, long cap) {
    }

    private TileTeslaBroadcaster.MachineSettings settings(Target t) {
        return mDevice == null ? TileTeslaBroadcaster.MachineSettings.DEFAULT
                : mDevice.getMachineSettings(t.entity().getBlockPos());
    }

    /** The players in the area and their items, looked up once a second. */
    private final WirelessCharging.Targets mPlayerTargets = new WirelessCharging.Targets();

    private long chargePlayers(long energy, boolean simulate, long alreadyCharged) {
        if (energy <= 0 || mDevice == null || !(mDevice.getLevel() instanceof ServerLevel level)) return 0;
        int mode = mDevice.getWirelessMode();
        DimensionalNetwork network = mDevice.getNetwork();
        if (!WirelessType.canCharge(mode) || !network.isValid() || network.hasActiveControllerCharging()) return 0;

        AABB area = mDevice.getArea();
        return mPlayerTargets.charge(level.getGameTime(), level.players(),
                player -> player.level() == level && area.intersects(player.getBoundingBox()) && network.canPlayerAccess(player),
                mode, Math.min(energy, mDevice.getWirelessLimit() - alreadyCharged), simulate);
    }
}
