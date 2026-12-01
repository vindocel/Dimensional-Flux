package dimensionalflux.network.c2s;

import dimensionalflux.DimensionalFlux;
import dimensionalflux.network.DfCodecs;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/** Changes one player's Controller charging policy on the open network. */
public record MemberChargingRequest(int token, int networkId, UUID target, long limit) implements CustomPacketPayload {
    public static final Type<MemberChargingRequest> TYPE = new Type<>(DimensionalFlux.location("member_charging"));

    public static final StreamCodec<ByteBuf, MemberChargingRequest> STREAM_CODEC = StreamCodec.composite(
            DfCodecs.TOKEN, MemberChargingRequest::token,
            ByteBufCodecs.INT, MemberChargingRequest::networkId,
            UUIDUtil.STREAM_CODEC, MemberChargingRequest::target,
            ByteBufCodecs.LONG, MemberChargingRequest::limit,
            MemberChargingRequest::new);

    @Override
    public Type<MemberChargingRequest> type() {
        return TYPE;
    }
}
