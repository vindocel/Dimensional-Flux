package dimensionalflux.network.c2s;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.network.DfCodecs;

import javax.annotation.Nonnull;

/** Requests a deletion confirmation with code zero, or returns the code the server issued. */
public record DeleteNetworkRequest(int token, int networkId, int confirmation) implements CustomPacketPayload {

    public static final Type<DeleteNetworkRequest> TYPE = new Type<>(DimensionalFlux.location("delete_network"));

    public static final StreamCodec<ByteBuf, DeleteNetworkRequest> STREAM_CODEC = StreamCodec.composite(
            DfCodecs.TOKEN, DeleteNetworkRequest::token,
            ByteBufCodecs.INT, DeleteNetworkRequest::networkId,
            ByteBufCodecs.VAR_INT, DeleteNetworkRequest::confirmation,
            DeleteNetworkRequest::new);

    @Nonnull
    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
