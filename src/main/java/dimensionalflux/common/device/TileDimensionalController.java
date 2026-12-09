package dimensionalflux.common.device;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import dimensionalflux.api.device.DimensionalDeviceType;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.common.connection.ServerDimensionalNetwork;
import dimensionalflux.common.util.DimensionalGuiStack;
import dimensionalflux.register.RegistryBlockEntityTypes;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import javax.annotation.Nonnull;

public class TileDimensionalController extends TileDimensionalDevice {

    private static final int ACTIVE = 1 << 8;
    private static final int FAST = 1 << 9;
    private static final String INDICATORS = "controller_activity_lights";
    private static final String INDICATOR_START = "indicator_start";

    private final DimensionalControllerHandler mHandler = new DimensionalControllerHandler(this);
    private int mIndicators;
    private long mIndicatorCycleStart;

    public TileDimensionalController(@Nonnull BlockPos pos, @Nonnull BlockState state) {
        super(RegistryBlockEntityTypes.DIMENSIONAL_CONTROLLER.get(), pos, state);
    }

    @Nonnull
    @Override
    public DimensionalDeviceType getDeviceType() {
        return DimensionalDeviceType.CONTROLLER;
    }

    @Nonnull
    @Override
    public DimensionalControllerHandler getTransferHandler() {
        return mHandler;
    }

    @Nonnull
    @Override
    public ItemStack getDisplayStack() {
        return DimensionalGuiStack.DIMENSIONAL_CONTROLLER;
    }

    /** Always shown: no Hide Block. */
    @Override
    public boolean canHide() {
        return false;
    }

    @Override
    protected void onServerTick() {
        super.onServerTick();
        int indicators = 0;
        if (getNetwork() instanceof ServerDimensionalNetwork network && network.isValid()) {
            var statistics = network.getStatistics();
            indicators = statistics.deviceActivity();
            if (statistics.hasRecentTransfer()) {
                indicators |= ACTIVE;
                if (WirelessType.ENABLE_WIRELESS.isActivated(network.getControllerWirelessMode())) {
                    indicators |= FAST;
                }
            }
        }
        if (mIndicators != indicators) {
            if ((indicators & ACTIVE) != 0 && ((mIndicators ^ indicators) & (ACTIVE | FAST)) != 0 && level != null) {
                mIndicatorCycleStart = level.getGameTime();
            }
            mIndicators = indicators;
            sendBlockUpdate();
        }
    }

    public boolean hasDeviceActivity(int activity) {
        return (mIndicators & activity) != 0;
    }

    public boolean hasActiveIndicators() {
        return (mIndicators & ACTIVE) != 0;
    }

    public boolean hasFastIndicators() {
        return (mIndicators & FAST) != 0;
    }

    public long indicatorCycleStart() {
        return mIndicatorCycleStart;
    }

    @Override
    protected void writeDeviceClientState(ValueOutput output) {
        output.putInt(INDICATORS, mIndicators);
        output.putLong(INDICATOR_START, mIndicatorCycleStart);
    }

    @Override
    protected void readDeviceClientState(ValueInput input) {
        mIndicators = input.getIntOr(INDICATORS, 0);
        mIndicatorCycleStart = input.getLongOr(INDICATOR_START, 0);
    }
}
