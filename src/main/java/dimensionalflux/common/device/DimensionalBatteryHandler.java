package dimensionalflux.common.device;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.common.connection.TransferHandler;

/**
 * The transfer part of a Dimensional Battery: it stores network energy up to its capacity, and takes and gives at
 * most its transfer limit per cycle. Batteries are served after every other device, and batteries of one priority
 * work as one pool (see the network transfer cycle).
 */
public class DimensionalBatteryHandler extends TransferHandler {

    private long mAdded;
    private long mRemoved;
    private boolean mCharging;

    public DimensionalBatteryHandler() {
        super(DimensionalConfig.batteryTransfer);
    }

    @Override
    public void onCycleStart() {
    }

    @Override
    public void onCycleEnd() {
        mChange = mAdded - mRemoved;
        mAdded = 0;
        mRemoved = 0;
        mCharging = false;
    }

    @Override
    public void addToBuffer(long energy) {
        mBuffer += energy;
        mAdded += energy;
        mCharging |= energy > 0;
    }

    /** The real transfer direction for this cycle, before its counters are cleared. */
    public int transferDirection() {
        if (mRemoved > 0) return -1;
        return mCharging ? 1 : 0;
    }

    @Override
    public long removeFromBuffer(long energy) {
        long moved = Math.min(Math.min(energy, mBuffer), getLimit() - mRemoved);
        mBuffer -= moved;
        mRemoved += moved;
        return moved;
    }

    /** What the battery can still give in this cycle: its charge, within what is left of its transfer limit. */
    public long getAvailable() {
        return Math.max(0, Math.min(mBuffer, getLimit() - mRemoved));
    }

    @Override
    public long getRequest() {
        return Math.max(0, Math.min(getMaxEnergyStorage() - mBuffer, getLimit() - mAdded));
    }

    /** Fills the battery, for testing and admin use; it counts as energy added in this cycle. */
    void fillUp() {
        long energy = Math.max(0, Math.min(getMaxEnergyStorage() - mBuffer, Long.MAX_VALUE - mAdded));
        mBuffer += energy;
        mAdded += energy;
    }

    public long getMaxEnergyStorage() {
        return DimensionalConfig.batteryCapacity;
    }

    @Override
    public int getPriority() {
        return super.getPriority() - STORAGE_PRI_DIFF;
    }

    @Override
    protected long clampLimit(long limit) {
        long max = getMaxEnergyStorage();
        long clamped = Math.max(0L, limit);
        return max > 0 ? Math.min(clamped, max) : clamped;
    }
}
