package dimensionalflux.common.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Hit and collision shapes of the devices, built from every element of their block models (see {@link DeviceModel}),
 * so the outline follows each cuboid of the model. The client draws the outline itself, with the moving parts in
 * their current pose ({@code dimensionalflux.client.render.DeviceOutline}); these shapes give moving parts their
 * rest pose.
 * <p>
 * Every rotation a block state can take is built once, when the block is created, so a shape query is only an
 * array lookup. The rotations follow the block state variants: first around X, then around Y, both as in the
 * block state files.
 */
public final class DeviceShapes {

    private DeviceShapes() {
    }

    public static final DeviceModel EMITTER_MODEL = DeviceModel.load("dimensional_emitter");
    public static final DeviceModel RECEIVER_BASE_MODEL = DeviceModel.load("dimensional_receiver_base");
    /** Drawn by a block entity renderer and turned by the antenna animation. */
    public static final DeviceModel RECEIVER_HEAD_MODEL = DeviceModel.load("dimensional_receiver_head");
    public static final DeviceModel CONTROLLER_MODEL = DeviceModel.load("dimensional_controller_base");
    /** Drawn by a block entity renderer, floating and spinning in the middle of the controller. */
    public static final DeviceModel CONTROLLER_CRYSTAL_MODEL = DeviceModel.load("dimensional_controller_crystal");
    public static final DeviceModel BATTERY_MODEL = DeviceModel.load("dimensional_battery_base");
    /** Drawn by a block entity renderer on the battery; part of the block model on the creative battery. */
    public static final DeviceModel BATTERY_CRYSTAL_MODEL = DeviceModel.load("dimensional_battery_crystal");
    /** The whole broadcaster, both halves, drawn from the lower half. */
    public static final DeviceModel TESLA_MODEL = DeviceModel.load("tesla_broadcaster_base");
    /** Drawn by a block entity renderer, floating and spinning above the crown. */
    public static final DeviceModel TESLA_CRYSTAL_MODEL = DeviceModel.load("tesla_broadcaster_crystal");

    // north-facing shapes, moving parts in their rest pose
    static final VoxelShape EMITTER = EMITTER_MODEL.bounds();
    static final VoxelShape RECEIVER = join(RECEIVER_BASE_MODEL.bounds(), RECEIVER_HEAD_MODEL.bounds());
    static final VoxelShape CONTROLLER = join(CONTROLLER_MODEL.bounds(), CONTROLLER_CRYSTAL_MODEL.bounds());
    static final VoxelShape BATTERY = join(BATTERY_MODEL.bounds(), BATTERY_CRYSTAL_MODEL.bounds());
    /** Both halves of the Tesla Broadcaster in the coordinates of its lower half. */
    static final VoxelShape TESLA = join(TESLA_MODEL.bounds(), TESLA_CRYSTAL_MODEL.bounds());

    /**
     * The Controller and the batteries were full blocks before their shapes followed the model. Only the outline and
     * the collision follow the model; these values keep everything else as it was for a full block: faces stay sturdy
     * for torches, levers and other attached blocks, skylight stays blocked, ambient occlusion and redstone
     * conduction stay as before.
     */
    static final VoxelShape FULL_BLOCK_SUPPORT = Shapes.block();
    static final float FULL_BLOCK_SHADE = 0.2F;

    private static VoxelShape join(VoxelShape a, VoxelShape b) {
        return Shapes.or(a, b).optimize();
    }

    /** The part of a shape inside its own block. */
    static VoxelShape insideBlock(VoxelShape shape) {
        return Shapes.join(shape, Shapes.block(), BooleanOp.AND).optimize();
    }

    /**
     * @return the shape for each horizontal facing, indexed by {@link Direction#get2DDataValue()}
     */
    static VoxelShape[] horizontal(VoxelShape north) {
        VoxelShape[] shapes = new VoxelShape[4];
        for (Direction d : Direction.Plane.HORIZONTAL) {
            shapes[d.get2DDataValue()] = rotate(north, 0, yTurns(d));
        }
        return shapes;
    }

    /**
     * @return the shape of a face-mounted device for each facing and rotation, indexed by {@link #mountedIndex}
     */
    static VoxelShape[] mounted(VoxelShape north) {
        VoxelShape[] shapes = new VoxelShape[24];
        for (Direction d : Direction.values()) {
            for (int rotation = 0; rotation < 4; rotation++) {
                shapes[mountedIndex(d, rotation)] = rotate(north, xTurns(d), d.getAxis().isVertical() ? rotation : yTurns(d));
            }
        }
        return shapes;
    }

    public static int mountedIndex(Direction facing, int rotation) {
        return facing.get3DDataValue() * 4 + rotation;
    }

    /** Quarter turns around X of a face-mounted device, as in the block state files (270 up, 90 down). */
    public static int xTurns(Direction facing) {
        return facing == Direction.UP ? 3 : facing == Direction.DOWN ? 1 : 0;
    }

    /** Quarter turns around Y that bring the north-facing model to {@code facing}, as in the block state files. */
    public static int yTurns(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    /**
     * Turns a shape like a block state variant: {@code xTurns} quarter turns around X, then {@code yTurns} quarter
     * turns around Y. A turn of 90 around X moves the north face down; a turn of 90 around Y moves it east.
     */
    static VoxelShape rotate(VoxelShape shape, int xTurns, int yTurns) {
        if (xTurns % 4 == 0 && yTurns % 4 == 0) {
            return shape;
        }
        VoxelShape[] result = {Shapes.empty()};
        shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> {
            double[] box = {x0, y0, z0, x1, y1, z1};
            for (int i = 0; i < Math.floorMod(xTurns, 4); i++) {
                // x 90: y' = z, z' = 1 - y
                box = new double[]{box[0], box[2], 1 - box[4], box[3], box[5], 1 - box[1]};
            }
            for (int i = 0; i < Math.floorMod(yTurns, 4); i++) {
                // y 90: x' = 1 - z, z' = x
                box = new double[]{1 - box[5], box[1], box[0], 1 - box[2], box[4], box[3]};
            }
            result[0] = Shapes.or(result[0], Shapes.box(box[0], box[1], box[2], box[3], box[4], box[5]));
        });
        return result[0].optimize();
    }
}
