package dimensionalflux.common.block;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The cuboids of one of the mod's block models, read from its model file in the mod jar, so the hit shapes and
 * outlines of a device always match what is drawn. The file is read on both sides: the server needs the shapes too.
 * <p>
 * Coordinates are those of the model file (the north-facing model), converted to block units.
 */
public final class DeviceModel {

    /** One model element in block units; {@code axis} is 0 for an element without rotation. */
    public record Element(float x0, float y0, float z0, float x1, float y1, float z1,
                          char axis, float angle, float originX, float originY, float originZ) {

        public boolean isTurned() {
            return axis != 0 && angle != 0;
        }

        /** The element's own rotation around its origin, as the model file gives it; identity when it has none. */
        public Matrix4f rotation() {
            Matrix4f m = new Matrix4f();
            if (!isTurned()) {
                return m;
            }
            float rad = (float) Math.toRadians(angle);
            m.translate(originX, originY, originZ);
            switch (axis) {
                case 'x' -> m.rotateX(rad);
                case 'y' -> m.rotateY(rad);
                default -> m.rotateZ(rad);
            }
            return m.translate(-originX, -originY, -originZ);
        }

        /** The eight corners of the element after its own rotation. */
        public Vector3f[] corners() {
            Matrix4f m = rotation();
            Vector3f[] corners = new Vector3f[8];
            for (int i = 0; i < 8; i++) {
                corners[i] = m.transformPosition(new Vector3f(
                        (i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1));
            }
            return corners;
        }
    }

    private final String mName;
    private final List<Element> mElements;
    private final VoxelShape mStraight;
    private final List<Element> mTurned;
    private final VoxelShape mBounds;

    private DeviceModel(String name, List<Element> elements) {
        mName = name;
        mElements = List.copyOf(elements);
        VoxelShape straight = Shapes.empty();
        VoxelShape bounds = Shapes.empty();
        List<Element> turned = new ArrayList<>();
        for (Element e : elements) {
            if (e.isTurned()) {
                turned.add(e);
                // a turned element is hit through the box around it
                float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
                float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
                for (Vector3f c : e.corners()) {
                    min[0] = Math.min(min[0], c.x);
                    min[1] = Math.min(min[1], c.y);
                    min[2] = Math.min(min[2], c.z);
                    max[0] = Math.max(max[0], c.x);
                    max[1] = Math.max(max[1], c.y);
                    max[2] = Math.max(max[2], c.z);
                }
                bounds = Shapes.joinUnoptimized(bounds, box(min[0], min[1], min[2], max[0], max[1], max[2]), BooleanOp.OR);
            } else {
                straight = Shapes.joinUnoptimized(straight, box(e.x0, e.y0, e.z0, e.x1, e.y1, e.z1), BooleanOp.OR);
            }
        }
        mStraight = straight.optimize();
        mTurned = List.copyOf(turned);
        mBounds = bounds.isEmpty() ? mStraight : Shapes.or(mStraight, bounds);
    }

    private static VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
        if (x1 - x0 < 1.0E-6 || y1 - y0 < 1.0E-6 || z1 - z0 < 1.0E-6) {
            return Shapes.empty();
        }
        return Shapes.box(x0, y0, z0, x1, y1, z1);
    }

    /**
     * Reads {@code assets/dimensionalflux/models/block/<name>.json} from the mod jar.
     *
     * @throws IllegalStateException when the model is missing or unreadable, since the block cannot have a shape
     */
    public static DeviceModel load(String name) {
        String path = "/assets/dimensionalflux/models/block/" + name + ".json";
        try (InputStream in = DeviceModel.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing block model " + path);
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                List<Element> elements = new ArrayList<>();
                for (JsonElement json : root.getAsJsonArray("elements")) {
                    JsonObject e = json.getAsJsonObject();
                    float[] from = vector(e.getAsJsonArray("from"));
                    float[] to = vector(e.getAsJsonArray("to"));
                    char axis = 0;
                    float angle = 0;
                    float[] origin = {8 / 16f, 8 / 16f, 8 / 16f};
                    if (e.has("rotation")) {
                        JsonObject r = e.getAsJsonObject("rotation");
                        axis = r.get("axis").getAsString().charAt(0);
                        angle = r.get("angle").getAsFloat();
                        origin = vector(r.getAsJsonArray("origin"));
                    }
                    elements.add(new Element(Math.min(from[0], to[0]), Math.min(from[1], to[1]), Math.min(from[2], to[2]),
                            Math.max(from[0], to[0]), Math.max(from[1], to[1]), Math.max(from[2], to[2]),
                            axis, angle, origin[0], origin[1], origin[2]));
                }
                return new DeviceModel(name, elements);
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Cannot read block model " + path, e);
        }
    }

    /** A pixel vector of the model file in block units. */
    private static float[] vector(JsonArray array) {
        return new float[]{array.get(0).getAsFloat() / 16f, array.get(1).getAsFloat() / 16f, array.get(2).getAsFloat() / 16f};
    }

    public String name() {
        return mName;
    }

    public List<Element> elements() {
        return mElements;
    }

    /** The union of the elements without rotation: the exact surface the outline follows. */
    public VoxelShape straight() {
        return mStraight;
    }

    /** The elements with their own rotation, which a voxel shape cannot follow; the outline draws them apart. */
    public List<Element> turned() {
        return mTurned;
    }

    /** The whole model as a hit shape: the straight elements and the box around each turned one. */
    public VoxelShape bounds() {
        return mBounds;
    }
}
