package dimensionalflux.common.device;

import dimensionalflux.api.device.IDimensionalDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import dimensionalflux.common.util.MachineEnergy;

import javax.annotation.Nullable;

/**
 * The machine a Receiver or Emitter is mounted on, reached through the face that touches the connector, and the
 * energy exchanged with it in the current cycle: negative for energy given to the machine, positive for energy
 * taken from it. The machine's energy handler is looked up once and kept until the game says it changed.
 */
final class MachineLink {

    /** Which Dimensional connectors this link may bind to, mounted base to base. */
    private final java.util.function.Predicate<BlockEntity> mPeer;
    /** Whether the bound block is a Dimensional connector: it is only pushed into, never pulled from. */
    private boolean mIsPeer;

    MachineLink(java.util.function.Predicate<BlockEntity> peer) {
        mPeer = peer;
    }

    @Nullable
    private BlockEntity mMachine;
    private ServerLevel mLevel;
    private BlockPos mPosition;
    private Block mBlock;
    /** The face of the machine that touches the connector. */
    private Direction mFace = Direction.DOWN;
    @Nullable
    private BlockCapabilityCache<EnergyHandler, Direction> mHandler;
    private long mChange;

    /** Binds the mounting face to its energy capability, including blocks with no block entity. */
    boolean bind(ServerLevel level, BlockPos position, Direction face) {
        if (!level.hasChunkAt(position)) {
            clear();
            return false;
        }
        var state = level.getBlockState(position);
        BlockEntity machine = level.getBlockEntity(position);
        boolean peer = machine instanceof IDimensionalDevice;
        if (peer ? !mPeer.test(machine) : MachineEnergy.isBlockBlacklisted(state)) {
            clear();
            return false;
        }
        if (mHandler != null && mLevel == level && position.equals(mPosition) && machine == mMachine
                && state.is(mBlock) && face == mFace) {
            return mHandler.getCapability() != null;
        }
        if (level.getCapability(Capabilities.Energy.BLOCK, position, state, machine, face) == null) {
            clear();
            return false;
        }
        mLevel = level;
        mPosition = position.immutable();
        mBlock = state.getBlock();
        mMachine = machine;
        mFace = face;
        mIsPeer = peer;
        mHandler = BlockCapabilityCache.create(Capabilities.Energy.BLOCK, level, mPosition, face);
        return true;
    }

    private void clear() {
        mHandler = null;
        mMachine = null;
        mLevel = null;
        mPosition = null;
        mBlock = null;
        mIsPeer = false;
    }

    /** The machine's energy handler, or null when it has none or is blacklisted. */
    @Nullable
    private EnergyHandler handler() {
        if (mHandler == null) return null;
        if (!mIsPeer) {
            if (mMachine == null && !mLevel.hasChunkAt(mPosition)) return null;
            var state = mMachine == null ? mLevel.getBlockState(mPosition) : mMachine.getBlockState();
            if (!state.is(mBlock) || MachineEnergy.isBlockBlacklisted(state)) return null;
        }
        return mHandler.getCapability();
    }

    /** The machine, or null when none is attached. */
    @Nullable
    BlockEntity machine() {
        return isBound() ? mMachine : null;
    }

    /** Whether the bound block is a Dimensional connector instead of a machine. */
    boolean isPeer() {
        return isBound() && mIsPeer;
    }

    boolean isBound() {
        return mHandler != null && (mMachine == null || !mMachine.isRemoved());
    }

    long change() {
        return mChange;
    }

    void restoreChange(long change) {
        mChange = change;
    }

    void onCycleStart() {
        mChange = 0;
    }

    /** Gives energy to the machine; a simulation changes nothing. */
    long send(long amount, boolean simulate) {
        if (!isBound()) {
            return 0;
        }
        long sent = MachineEnergy.insert(handler(), amount, simulate);
        if (!simulate) {
            mChange -= sent;
        }
        return sent;
    }

    /** Whether the machine could give energy now. */
    boolean canGive() {
        return isBound() && !mIsPeer && MachineEnergy.extract(handler(), 1, true) > 0;
    }

    /** Takes energy from the machine. */
    long pull(long amount) {
        if (amount <= 0 || !isBound() || mIsPeer) {
            return 0;
        }
        long received = MachineEnergy.extract(handler(), amount, false);
        mChange += received;
        return received;
    }

    /** Counts energy the machine pushed into the connector by itself. */
    void received(long amount) {
        mChange += amount;
    }
}
