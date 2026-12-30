package dimensionalflux.client.render;

import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * The simplified selection outline of each device that can be hidden: the parts that give the device its form,
 * without cables, terminals, rods and other small parts. A hidden device is not drawn, so the full outline of
 * {@link DeviceOutline} would be hard to read without the block behind it.
 * <p>
 * The boxes are in the pixels of the north-facing block model, moving parts in their rest pose, and follow elements
 * of the model files. Update them when the form of a model changes. The boxes of one group are joined into one
 * outline; groups are outlined apart, so a part that runs through another keeps its whole outline. The crystals of
 * the Emitter and the Tesla Broadcaster are turned and are added by {@link DeviceOutline}. Hit shapes are not
 * affected.
 */
enum DeviceSilhouette {

    /** Wall plate and step, the four coil turns, body with its fins and panels, collar and claws. */
    EMITTER(new double[][]{
            {4, 4, 15, 12, 12, 16},
            {5.5, 5.5, 14.25, 10.5, 10.5, 15},
            // coil turns
            {6.25, 6.375, 12.0625, 9.75, 9.625, 12.4375},
            {6.25, 6.375, 12.625, 9.75, 9.625, 13},
            {6.25, 6.375, 13.1875, 9.75, 9.625, 13.5625},
            {6.25, 6.375, 13.75, 9.75, 9.625, 14.125},
            // body, front panel, indicator box and collar
            {5.75, 5.75, 8.5, 10.25, 10.25, 11.875},
            {6.75, 5.55, 8.875, 9.25, 5.75, 11.5},
            {6.5, 10.25, 9.0625, 9.5, 11.1, 11.0625},
            {6, 6, 7.75, 10, 10, 8.5},
            // fins
            {5.25, 6.875, 9, 5.75, 9.125, 9.75},
            {5.25, 6.875, 10.75, 5.75, 9.125, 11.5},
            {10.25, 6.875, 9, 10.75, 9.125, 9.75},
            {10.25, 6.875, 10.75, 10.75, 9.125, 11.5},
            // claws, each with the two docks at its end
            {5.75, 9.5, 4.75, 6.5, 10.25, 7.75},
            {5.75, 8.75, 4.75, 6.5, 9.5, 5.5},
            {6.5, 9.5, 4.75, 7.25, 10.25, 5.5},
            {9.5, 9.5, 4.75, 10.25, 10.25, 7.75},
            {9.5, 8.75, 4.75, 10.25, 9.5, 5.5},
            {8.75, 9.5, 4.75, 9.5, 10.25, 5.5},
            {5.75, 5.75, 4.75, 6.5, 6.5, 7.75},
            {5.75, 6.5, 4.75, 6.5, 7.25, 5.5},
            {6.5, 5.75, 4.75, 7.25, 6.5, 5.5},
            {9.5, 5.75, 4.75, 10.25, 6.5, 7.75},
            {9.5, 6.5, 4.75, 10.25, 7.25, 5.5},
            {8.75, 5.75, 4.75, 9.5, 6.5, 5.5}}),
    /** Wall plate, housing with its indicator box, arm and arm ring, and the stepped dish with its four caps. */
    RECEIVER(new double[][]{
            {4, 4, 15, 12, 12, 16},
            {5, 5, 13.5, 11, 11, 15},
            {6.5, 11, 13, 9.5, 12, 15},
            {6.25, 6.25, 12.75, 9.75, 9.75, 13.5},
            {6.5, 6.5, 8.5, 9.5, 9.5, 12.75},
            {6.75, 6.75, 8, 9.25, 9.25, 8.5},
            {6.5, 6.5, 7.5, 9.5, 9.5, 8},
            // the four rings of the dish by their outer edge only: without the block, their inner edges would tangle
            {4.5, 4.5, 5.5, 11.5, 11.5, 6},
            {5, 5, 6, 11, 11, 6.5},
            {5.5, 5.5, 6.5, 10.5, 10.5, 7},
            {6, 6, 7, 10, 10, 7.5},
            // caps
            {4.25, 10.75, 5.25, 5.25, 11.75, 6.25},
            {10.75, 10.75, 5.25, 11.75, 11.75, 6.25},
            {4.25, 4.25, 5.25, 5.25, 5.25, 6.25},
            {10.75, 4.25, 5.25, 11.75, 5.25, 6.25}}),
    /** Case with its recessed sides, steps and posts, coils, column, collar and ring; both halves, from the lower half. */
    TESLA(new double[][]{
            {0, 0, 0, 16, 1.5, 16},
            {1, 1.5, 1, 15, 11, 15},
            {0, 1.5, 0, 1.5, 11, 1.5},
            {14.5, 1.5, 0, 16, 11, 1.5},
            {0, 1.5, 14.5, 1.5, 11, 16},
            {14.5, 1.5, 14.5, 16, 11, 16},
            {0, 11, 0, 16, 12, 16},
            {3, 12, 3, 13, 13, 13},
            {4.5, 13, 4.5, 11.5, 14, 11.5},
            {4.5, 14, 4.5, 5.25, 19.5, 5.25},
            {10.75, 14, 4.5, 11.5, 19.5, 5.25},
            {4.5, 14, 10.75, 5.25, 19.5, 11.5},
            {10.75, 14, 10.75, 11.5, 19.5, 11.5},
    }, new double[][]{
            {5.25, 15, 5.25, 10.75, 16, 10.75},
            {5.25, 16.5, 5.25, 10.75, 17.5, 10.75},
            {5.25, 18, 5.25, 10.75, 19, 10.75},
            {5.5, 19.5, 5.5, 10.5, 20.5, 10.5},
    }, new double[][]{
            {6.5, 14, 6.5, 9.5, 23, 9.5},
    }, new double[][]{
            {1.5, 23.5, 1.5, 14.5, 25.5, 4},
            {1.5, 23.5, 12, 14.5, 25.5, 14.5},
            {1.5, 23.5, 4, 4, 25.5, 12},
            {12, 23.5, 4, 14.5, 25.5, 12},
            {1, 23.25, 1, 3.5, 26.5, 3.5},
            {12.5, 23.25, 1, 15, 26.5, 3.5},
            {1, 23.25, 12.5, 3.5, 26.5, 15},
            {12.5, 23.25, 12.5, 15, 26.5, 15}});

    private final List<VoxelShape> mShapes;

    DeviceSilhouette(double[][]... groups) {
        List<VoxelShape> shapes = new ArrayList<>();
        for (double[][] group : groups) {
            VoxelShape shape = Shapes.empty();
            for (double[] b : group) {
                shape = Shapes.joinUnoptimized(shape, Shapes.box(b[0] / 16, b[1] / 16, b[2] / 16,
                        b[3] / 16, b[4] / 16, b[5] / 16), BooleanOp.OR);
            }
            shapes.add(shape.optimize());
        }
        mShapes = List.copyOf(shapes);
    }

    /** The groups of joined boxes in block units, facing north; each is outlined on its own. */
    List<VoxelShape> shapes() {
        return mShapes;
    }
}
