package dimensionalflux.common.device;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.common.util.MachineEnergy;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.connection.NetworkStatistics;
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
    private static final String BACKUP_BUFFER = "backup_buffer";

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

    private static final java.util.Comparator<Ready> READY_ORDER =
            java.util.Comparator.comparingInt(Ready::priority).reversed()
                    .thenComparing(r -> r.target().entity().getBlockPos());

    @Nullable
    private final TileTeslaBroadcaster mDevice;
    private List<Target> mTargets = new ArrayList<>();
    private final List<Ready> mReady = new ArrayList<>();
    private long[] mEqualDemand = new long[0];
    private long[] mEqualShares = new long[0];
    private int[] mEqualOrder = new int[0];
    private long mDesired;
    private long mMachineDemand;
    /** Energy borrowed in a backup pass that the machines did not accept yet. */
    private long mBackupBuffer;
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
        java.util.Set<BlockPos> active = new java.util.HashSet<>(targets.size());
        for (Target t : targets) {
            active.add(t.entity().getBlockPos());
        }
        mDelivered.keySet().retainAll(active);
        mHistories.keySet().retainAll(active);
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
            mDesired = mMachineDemand = 0;
            return;
        }
        mMachineDemand = sendToMachines(getLimit(), true, false, null);
        mDesired = dimensionalflux.common.util.SaturatingMath.add(mMachineDemand,
                chargePlayers(getLimit() - mMachineDemand, true));
    }

    @Override
    public void onCycleEnd() {
        long budget = isHalted() ? 0 : Math.min(mBuffer, getLimit());
        long held = getHeldForDemand();
        long primary = Math.min(budget, mBuffer - held);
        var network = primaryNetwork();
        long sent = sendToMachines(budget, false, false, network == null ? null : network.getStatistics());
        long backupUsed = Math.max(0, sent - primary);
        mBackupBuffer = held - backupUsed;
        // Inventory runs only once the primary supply has covered this tick's machine demand on its own.
        long inventory = backupUsed == 0 && sent >= mMachineDemand ? chargePlayers(primary - sent, false) : 0;
        mBuffer += mChange = -(sent + inventory);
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
        long machineShortfall = Math.max(0, mMachineDemand + mChange);
        long budget = Math.min(Math.min(shortfall, machineShortfall), remainingLimit());
        return sendToMachines(budget, true, true, null);
    }

    @Override
    public long deliverFromBackup(long energy) {
        return deliverFromBackup(energy, primaryNetwork());
    }

    @Override
    public long deliverFromBackup(long energy, @Nullable DimensionalNetwork source) {
        if (energy <= 0) return 0;
        long budget = isHalted() ? 0 : Math.min(energy, remainingLimit());
        long sent = sendToMachines(budget, false, true, source == null ? null : source.getStatistics());
        long retained = Math.min(energy - sent, Long.MAX_VALUE - mBuffer);
        mBackupBuffer = getHeldForDemand() + retained;
        mBuffer += retained;
        mChange -= sent;
        if (mDevice != null && retained > 0) mDevice.markEnergyChanged();
        return sent;
    }

    @Nullable
    private DimensionalNetwork primaryNetwork() {
        return mDevice == null ? null : mDevice.getNetwork();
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
        // Ask the primary to cover the tick on its own before spending any held backup energy.
        return Math.max(mDesired - (mBuffer - getHeldForDemand()), 0);
    }

    @Override
    public long getHeldForDemand() {
        return Math.min(mBackupBuffer, Math.max(0, mBuffer));
    }

    @Override
    public long getCycleDemand() {
        return mDesired;
    }

    @Override
    public void onNetworkChanged() {
        super.onNetworkChanged();
        pendingInput = lastInput = 0;
        mDelivered.clear();
        mPlayerTargets.invalidate();
    }

    @Override
    public void save(net.minecraft.world.level.storage.ValueOutput output) {
        super.save(output);
        long held = getHeldForDemand();
        if (held > 0) output.putLong(BACKUP_BUFFER, held);
    }

    @Override
    public void load(net.minecraft.world.level.storage.ValueInput input) {
        super.load(input);
        mBackupBuffer = Math.clamp(input.getLongOr(BACKUP_BUFFER, 0L), 0, Math.max(0, mBuffer));
    }

    @Override
    public void applyConfiguration(dimensionalflux.common.data.DimensionalDeviceConfigComponent configuration, long energy) {
        super.applyConfiguration(configuration, energy);
        mBackupBuffer = 0;
    }

    /**
     * Demand is measured without dividing it: sharing is a delivery policy, not a reduction in demand. By default
     * machines take what they accept in priority order. Equal sharing must be enabled on the broadcaster.
     */
    private long sendToMachines(long energy, boolean simulate, boolean adding, @Nullable NetworkStatistics source) {
        if (!simulate && !adding) {
            mDelivered.replaceAll((pos, amount) -> 0L);
        }
        if (energy <= 0 || mTargets.isEmpty()) {
            return 0;
        }
        // each machine's handler is resolved once for this pass, kept beside its target
        List<Ready> ready = mReady;
        ready.clear();
        for (Target t : mTargets) {
            var handler = t.entity().isRemoved() ? null : t.handler();
            if (handler != null) {
                var settings = settings(t);
                long cap = settings.cap();
                if (adding) cap -= getDelivered(t.entity().getBlockPos());
                if (cap > 0) ready.add(new Ready(t, handler, settings.order(), cap));
            }
        }
        if (ready.size() > 1) {
            ready.sort(READY_ORDER);
        }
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
            long[] shares = share ? equalShares(ready, i, end, remaining) : null;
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
                    if (source != null && mDevice != null && sent > 0) {
                        source.recordTeslaConsumption(mDevice, t.entity(), sent);
                    }
                }
            }
            i = end;
        }
        ready.clear();
        return energy - remaining;
    }

    /**
     * Splits this priority's budget among its current demands. Small demands are satisfied first for allocation
     * purposes, leaving their unused shares for the others; delivery itself keeps the stable machine order.
     */
    private long[] equalShares(List<Ready> all, int start, int end, long energy) {
        int size = end - start;
        if (mEqualDemand.length < size) {
            mEqualDemand = new long[size];
            mEqualShares = new long[size];
            mEqualOrder = new int[size];
        }
        long[] demand = mEqualDemand;
        long[] shares = mEqualShares;
        int[] order = mEqualOrder;
        for (int i = 0; i < size; i++) {
            Ready ready = all.get(start + i);
            demand[i] = MachineEnergy.insert(ready.handler(), Math.min(energy, ready.cap()), true);
            order[i] = i;
        }
        for (int i = 1; i < size; i++) {
            int key = order[i];
            long keyDemand = demand[key];
            int j = i - 1;
            while (j >= 0 && demand[order[j]] > keyDemand) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = key;
        }
        int count = size;
        for (int i = 0; i < size; i++) {
            int index = order[i];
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

    private long chargePlayers(long energy, boolean simulate) {
        if (energy <= 0 || mDevice == null || !(mDevice.getLevel() instanceof ServerLevel level)) return 0;
        int mode = mDevice.getWirelessMode();
        DimensionalNetwork network = mDevice.getNetwork();
        if (!WirelessType.canCharge(mode) || !network.isValid()) return 0;

        AABB area = mDevice.getArea();
        boolean publicArea = WirelessType.isSharing(mode);
        var owner = mDevice.getOwnerUUID();
        boolean controllerActive = network.hasActiveControllerCharging();
        return mPlayerTargets.charge(level.getGameTime(), level.players(),
                player -> player.level() == level && area.intersects(player.getBoundingBox())
                        && (publicArea || owner.equals(player.getUUID())) && !network.isExplicitlyBlocked(player.getUUID())
                        && !(controllerActive && network.controllerInventoryLimit(player) > 0) ? Long.MAX_VALUE : 0,
                mode, Math.min(energy, mDevice.getWirelessLimit()), simulate, network.getStatistics()::recordInventoryConsumption);
    }
}
