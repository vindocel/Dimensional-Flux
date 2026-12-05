package dimensionalflux.common.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * The Dimensional Battery Creative: infinite Forge Energy on all six faces for testing, with the Dimensional Battery
 * model and its gauge always full. {@link #FACING} turns the gauge to the player.
 */
public final class CreativeDimensionalBatteryBlock extends Block {
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<Direction> FACING =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
    //? if <26.3 {
    private static final MapCodec<CreativeDimensionalBatteryBlock> CODEC = simpleCodec(CreativeDimensionalBatteryBlock::new);
    //?}

    public static final EnergyHandler ENERGY = new EnergyHandler() {
        @Override
        public long getAmountAsLong() {
            return Long.MAX_VALUE;
        }

        @Override
        public long getCapacityAsLong() {
            return Long.MAX_VALUE;
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            return 0;
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            return Math.max(0, amount);
        }
    };

    public CreativeDimensionalBatteryBlock(Properties properties) {
        super(properties);
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
    private static final net.minecraft.world.phys.shapes.VoxelShape[] SHAPES = DeviceShapes.horizontal(DeviceShapes.BATTERY);

    /** Outline and collision follow the model; see {@link DeviceShapes#FULL_BLOCK_SUPPORT} for the rest. */
    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                                                                  BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape getBlockSupportShape(BlockState state,
                                                                              net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return DeviceShapes.FULL_BLOCK_SUPPORT;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return false;
    }

    @Override
    protected float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return DeviceShapes.FULL_BLOCK_SHADE;
    }

    //? if <26.3 {
    @Override
    protected MapCodec<CreativeDimensionalBatteryBlock> codec() {
        return CODEC;
    }
    //?}

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel serverLevel && !oldState.is(this)) {
            serverLevel.invalidateCapabilities(pos);
            serverLevel.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        level.invalidateCapabilities(pos);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        for (Direction direction : Direction.values()) {
            BlockPos neighborPos = pos.relative(direction);
            if (!level.hasChunkAt(neighborPos)) {
                continue;
            }
            EnergyHandler target = level.getCapability(Capabilities.Energy.BLOCK, neighborPos, direction.getOpposite());
            if (target != null && target != ENERGY) {
                try (Transaction transfer = Transaction.openRoot()) {
                    if (target.insert(Integer.MAX_VALUE, transfer) > 0) {
                        transfer.commit();
                    }
                }
            }
        }
        if (level.getBlockState(pos).is(this)) {
            level.scheduleTick(pos, this, 1);
        }
    }
}
