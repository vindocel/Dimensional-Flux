package dimensionalflux.common.device;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * A machine with a mark in the area of a Tesla Broadcaster, for the outline in the world while Show Area is on.
 *
 * @param min lowest block of the machine
 * @param max highest block of the machine
 * @param kind what the broadcaster does with it
 */
public record LockMark(BlockPos min, BlockPos max, Kind kind) {

    /** Why a machine is marked. The order is part of the client data. */
    public enum Kind {
        /** Left to the Receiver mounted on it: the broadcaster gives it nothing. */
        RECEIVER,
        /** Switched off by the player: the broadcaster gives it nothing. */
        OFF,
        /** Fed by its Receiver and by the broadcaster. */
        SHARED;

        private static final Kind[] VALUES = values();
    }

    private static final int INTS = 7;

    /** Packs the marks for the client, relative to the broadcaster. */
    static int[] pack(List<LockMark> marks, BlockPos origin) {
        int[] packed = new int[marks.size() * INTS];
        int i = 0;
        for (LockMark mark : marks) {
            BlockPos min = mark.min.subtract(origin), max = mark.max.subtract(origin);
            for (int value : new int[]{min.getX(), min.getY(), min.getZ(), max.getX(), max.getY(), max.getZ(), mark.kind.ordinal()}) {
                packed[i++] = value;
            }
        }
        return packed;
    }

    static List<LockMark> unpack(int[] packed, BlockPos origin) {
        List<LockMark> marks = new ArrayList<>(packed.length / INTS);
        for (int i = 0; i + INTS <= packed.length; i += INTS) {
            marks.add(new LockMark(origin.offset(packed[i], packed[i + 1], packed[i + 2]),
                    origin.offset(packed[i + 3], packed[i + 4], packed[i + 5]), Kind.VALUES[Math.clamp(packed[i + 6], 0, Kind.VALUES.length - 1)]));
        }
        return List.copyOf(marks);
    }
}
