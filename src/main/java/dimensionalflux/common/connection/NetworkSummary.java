package dimensionalflux.common.connection;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import dimensionalflux.api.network.SecurityLevel;

import java.util.Optional;
import java.util.UUID;

/**
 * The settings of a network every client keeps: enough to list it, color its devices and open its screens, and
 * whether a Dimensional Controller is linked to it, which unlocks the member roles.
 */
public record NetworkSummary(int id, String name, int color, UUID owner, SecurityLevel security, boolean alerts,
                             int wirelessMode, long wirelessLimit, Optional<UUID> sharedTeam, boolean ftbTeamsAvailable,
                             Optional<String> scoreboardTeam, boolean shareByDemand, boolean hasController) {

    private static final StreamCodec<ByteBuf, Optional<UUID>> OPTIONAL_UUID = ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC);
    private static final StreamCodec<ByteBuf, Optional<String>> OPTIONAL_TEAM = ByteBufCodecs.optional(ByteBufCodecs.stringUtf8(64));

    public static final StreamCodec<ByteBuf, NetworkSummary> STREAM_CODEC = StreamCodec.of((buf, s) -> {
        buf.writeInt(s.id);
        ByteBufCodecs.STRING_UTF8.encode(buf, s.name);
        buf.writeInt(s.color);
        UUIDUtil.STREAM_CODEC.encode(buf, s.owner);
        SecurityLevel.STREAM_CODEC.encode(buf, s.security);
        buf.writeBoolean(s.alerts);
        buf.writeInt(s.wirelessMode);
        buf.writeLong(s.wirelessLimit);
        OPTIONAL_UUID.encode(buf, s.sharedTeam);
        buf.writeBoolean(s.ftbTeamsAvailable);
        OPTIONAL_TEAM.encode(buf, s.scoreboardTeam);
        buf.writeBoolean(s.shareByDemand);
        buf.writeBoolean(s.hasController);
    }, buf -> new NetworkSummary(buf.readInt(), ByteBufCodecs.STRING_UTF8.decode(buf), buf.readInt(),
            UUIDUtil.STREAM_CODEC.decode(buf), SecurityLevel.STREAM_CODEC.decode(buf), buf.readBoolean(), buf.readInt(),
            buf.readLong(), OPTIONAL_UUID.decode(buf), buf.readBoolean(), OPTIONAL_TEAM.decode(buf), buf.readBoolean(),
            buf.readBoolean()));

    /**
     * Copy sent to players who cannot access this network: keeps listing fields and omits private operational settings.
     */
    public NetworkSummary redactedForNonMember() {
        return new NetworkSummary(id, name, color, owner, security, false, 0, 0L,
                Optional.empty(), ftbTeamsAvailable, Optional.empty(), false, false);
    }
}
