package dimensionalflux.common.device;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Client playback of the Emitter's Blockbench poses, sampled once per game tick. */
public final class EmitterAnimation {
    public enum Part {
        NORTH_WEST("tip_nw", 6.875f, 9.125f, 5.125f),
        NORTH_EAST("tip_ne", 9.125f, 9.125f, 5.125f),
        SOUTH_WEST("tip_sw", 6.875f, 6.875f, 5.125f),
        SOUTH_EAST("tip_se", 9.125f, 6.875f, 5.125f),
        CRYSTAL("floating_crystal", 8f, 8f, 5.75f);

        private final String track;
        public final float x, y, z;

        Part(String track, float x, float y, float z) {
            this.track = track;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public record Pose(float x, float y, float z, float pitch, float yaw, float roll) {
        public static final Pose REST = new Pose(0, 0, 0, 0, 0, 0);

        private Pose blend(Pose target, float fraction) {
            return new Pose(Mth.lerp(fraction, x, target.x), Mth.lerp(fraction, y, target.y),
                    Mth.lerp(fraction, z, target.z), Mth.lerp(fraction, pitch, target.pitch),
                    Mth.lerp(fraction, yaw, target.yaw), Mth.rotLerp(fraction, roll, target.roll));
        }
    }

    private static final Part[] PARTS = Part.values();
    private static final int DEPLOY_TICKS = 10;
    private static final int LOOP_TICKS = 80;
    private static final int QUARTER_TURN_TICKS = LOOP_TICKS / 4;
    private static final int SETTLE_TICKS = 3;
    private static final String RESOURCE = "/assets/dimensionalflux/animations/dimensional_emitter.json";
    private static final Tracks TRACKS = loadTracks();

    private record Tracks(Pose[][] start, Pose[][] emitting, Pose[][] settle) {}

    private Pose[] previous = TRACKS.start[0];
    private Pose[] current = previous;
    private int deployment;
    private int loopTick;
    private int settleTick;
    private float parkedRoll;
    private float previousRoll;
    private float roll;

    public void tick(boolean active) {
        previous = current;
        previousRoll = roll;

        if (settleTick > 0 || (!active && loopTick > 0 && loopTick % QUARTER_TURN_TICKS == 0)) {
            current = TRACKS.settle[(loopTick / QUARTER_TURN_TICKS - 1) * SETTLE_TICKS + settleTick];
            if (++settleTick == SETTLE_TICKS) {
                settleTick = 0;
                loopTick = 0;
                parkedRoll = roll % 360;
            }
        } else if (active && deployment < DEPLOY_TICKS) {
            current = TRACKS.start[++deployment];
        } else if (active || loopTick != 0) {
            // The core clears the tips at its resting angle. Reach the next equivalent angle
            // using the running poses before fading the hover motion and retracting the tips.
            int step = active ? 1 : Math.min(2, QUARTER_TURN_TICKS - loopTick % QUARTER_TURN_TICKS);
            loopTick = (loopTick + step) % LOOP_TICKS;
            current = TRACKS.emitting[loopTick];
            roll = parkedRoll + current[Part.CRYSTAL.ordinal()].roll();
        } else if (deployment > 0) {
            current = TRACKS.start[--deployment];
        }
    }

    public Pose pose(Part part, float partialTick) {
        int index = part.ordinal();
        Pose pose = previous[index].blend(current[index], partialTick);
        return part == Part.CRYSTAL
                ? new Pose(pose.x(), pose.y(), pose.z(), 0, 0, Mth.rotLerp(partialTick, previousRoll, roll))
                : pose;
    }

    private static Tracks loadTracks() {
        var source = EmitterAnimation.class.getResourceAsStream(RESOURCE);
        if (source == null) {
            throw new IllegalStateException("Missing Emitter animation " + RESOURCE);
        }
        try (var reader = new InputStreamReader(source, StandardCharsets.UTF_8)) {
            JsonObject animation = JsonParser.parseReader(reader).getAsJsonObject();
            Pose[][] start = readClip(animation.getAsJsonObject("start"), DEPLOY_TICKS + 1);
            Pose[][] emitting = readClip(animation.getAsJsonObject("emitting"), LOOP_TICKS + 1);
            Pose[][] settle = new Pose[3 * SETTLE_TICKS][PARTS.length];
            for (int quarter = 1; quarter < 4; quarter++) {
                for (int tick = 1; tick <= SETTLE_TICKS; tick++) {
                    float fraction = (float) tick / SETTLE_TICKS;
                    for (Part part : PARTS) {
                        int index = part.ordinal();
                        settle[(quarter - 1) * SETTLE_TICKS + tick - 1][index] =
                                emitting[quarter * QUARTER_TURN_TICKS][index].blend(start[DEPLOY_TICKS][index], fraction);
                    }
                }
            }
            return new Tracks(start, emitting, settle);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read Emitter animation " + RESOURCE, e);
        }
    }

    private static Pose[][] readClip(JsonObject clip, int ticks) {
        Pose[][] poses = new Pose[ticks][PARTS.length];
        for (Part part : PARTS) {
            JsonArray track = clip.getAsJsonArray(part.track);
            if (track.size() != ticks) {
                throw new IllegalStateException("Unexpected Emitter animation length for " + part.track);
            }
            for (int tick = 0; tick < ticks; tick++) {
                JsonArray key = track.get(tick).getAsJsonArray();
                poses[tick][part.ordinal()] = new Pose(key.get(0).getAsFloat(), key.get(1).getAsFloat(),
                        key.get(2).getAsFloat(), key.get(3).getAsFloat(), key.get(4).getAsFloat(), key.get(5).getAsFloat());
            }
        }
        return poses;
    }
}
