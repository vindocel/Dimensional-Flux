package dimensionalflux.network.s2c;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import dimensionalflux.DimensionalFlux;

import javax.annotation.Nonnull;

/**
 * The live figures of a device, sent every tick to the player whose screen shows it: the energy moved in the last
 * cycle and the buffer. The input and output history in one-second samples comes along only when it changed (once a
 * second while energy moves, and when the screen opens); otherwise {@code history} is false and the arrays are empty.
 */
public record DeviceGuiSync(BlockPos pos, long change, long buffer, boolean history, long[] input, long[] output)
        implements CustomPacketPayload {

    public static final Type<DeviceGuiSync> TYPE = new Type<>(DimensionalFlux.location("device_gui_sync"));

    private static final long[] NONE = new long[0];

    public static final StreamCodec<ByteBuf, DeviceGuiSync> STREAM_CODEC = StreamCodec.of((buf, sync) -> {
        BlockPos.STREAM_CODEC.encode(buf, sync.pos);
        buf.writeLong(sync.change);
        ByteBufCodecs.VAR_LONG.encode(buf, sync.buffer);
        buf.writeBoolean(sync.history);
        if (sync.history) {
            ByteBufCodecs.LONG_ARRAY.encode(buf, sync.input);
            ByteBufCodecs.LONG_ARRAY.encode(buf, sync.output);
        }
    }, buf -> {
        BlockPos pos = BlockPos.STREAM_CODEC.decode(buf);
        long change = buf.readLong();
        long buffer = ByteBufCodecs.VAR_LONG.decode(buf);
        boolean history = buf.readBoolean();
        return history
                ? new DeviceGuiSync(pos, change, buffer, true, ByteBufCodecs.LONG_ARRAY.decode(buf), ByteBufCodecs.LONG_ARRAY.decode(buf))
                : new DeviceGuiSync(pos, change, buffer, false, NONE, NONE);
    });

    /** The figures without the history, which has not changed since it was last sent. */
    public static DeviceGuiSync figures(BlockPos pos, long change, long buffer) {
        return new DeviceGuiSync(pos, change, buffer, false, NONE, NONE);
    }

    @Nonnull
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
