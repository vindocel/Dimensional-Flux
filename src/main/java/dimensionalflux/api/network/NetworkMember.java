package dimensionalflux.api.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nonnull;
import java.util.Objects;
import java.util.UUID;

/**
 * A player with a role in a network. The server saves the players with an explicit role; the member list it sends
 * also carries the online players without one as candidates, marked listed only.
 */
public class NetworkMember {

    public static final long INHERIT_INVENTORY_LIMIT = -1;

    /** The saved form: the player, optional network role and any individual charging policy. */
    public static final Codec<NetworkMember> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(NetworkMember::getPlayerUUID),
            Codec.STRING.fieldOf("name").forGetter(NetworkMember::getCachedName),
            AccessLevel.CODEC.fieldOf("access").forGetter(NetworkMember::getAccessLevel),
            Codec.BOOL.optionalFieldOf("listed_only", false).forGetter(NetworkMember::isListedOnly),
            Codec.LONG.optionalFieldOf("inventory_limit", INHERIT_INVENTORY_LIMIT).forGetter(NetworkMember::getInventoryLimit)
    ).apply(instance, NetworkMember::new));

    /** The form the member list sends, with whether the player is a candidate only and whether they are online. */
    public static final StreamCodec<ByteBuf, NetworkMember> STREAM_CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, NetworkMember::getPlayerUUID,
            ByteBufCodecs.STRING_UTF8, NetworkMember::getCachedName,
            AccessLevel.STREAM_CODEC, NetworkMember::getAccessLevel,
            ByteBufCodecs.BOOL, NetworkMember::isListedOnly,
            ByteBufCodecs.BOOL, NetworkMember::isOnline,
            ByteBufCodecs.LONG, NetworkMember::getInventoryLimit,
            NetworkMember::new);

    private final UUID mPlayerUUID;
    private final String mCachedName;
    private AccessLevel mAccessLevel;
    private boolean mListedOnly;
    private final boolean mOnline;
    private long mInventoryLimit;

    private NetworkMember(@Nonnull UUID uuid, @Nonnull String name, @Nonnull AccessLevel access) {
        this(uuid, name, access, false, INHERIT_INVENTORY_LIMIT);
    }

    private NetworkMember(@Nonnull UUID uuid, @Nonnull String name, @Nonnull AccessLevel access, boolean listedOnly,
                          long inventoryLimit) {
        this(uuid, name, access, listedOnly, false, inventoryLimit);
    }

    private NetworkMember(@Nonnull UUID uuid, @Nonnull String name, @Nonnull AccessLevel access, boolean listedOnly,
                          boolean online, long inventoryLimit) {
        mPlayerUUID = Objects.requireNonNull(uuid);
        mCachedName = name.isEmpty() ? "[Anonymous]" : name;
        mAccessLevel = access;
        mListedOnly = listedOnly;
        mOnline = online;
        mInventoryLimit = Math.max(INHERIT_INVENTORY_LIMIT, inventoryLimit);
    }

    @Nonnull
    public static NetworkMember create(@Nonnull Player player, @Nonnull AccessLevel access) {
        return new NetworkMember(player.getUUID(), player.getGameProfile().name(), access);
    }

    /** This member as the member list shows it, with their presence. */
    @Nonnull
    public NetworkMember listed(boolean online) {
        return new NetworkMember(mPlayerUUID, mCachedName, mAccessLevel, mListedOnly, online, mInventoryLimit);
    }

    /** An online player without a role, shown as a candidate in the member list. */
    @Nonnull
    public static NetworkMember candidate(@Nonnull Player player, @Nonnull AccessLevel access) {
        return new NetworkMember(player.getUUID(), player.getGameProfile().name(), access, true, true, INHERIT_INVENTORY_LIMIT);
    }

    @Nonnull
    public UUID getPlayerUUID() {
        return mPlayerUUID;
    }

    @Nonnull
    public String getCachedName() {
        return mCachedName;
    }

    @Nonnull
    public AccessLevel getAccessLevel() {
        return mAccessLevel;
    }

    public boolean setAccessLevel(@Nonnull AccessLevel accessLevel) {
        if (mListedOnly || mAccessLevel != accessLevel) {
            mAccessLevel = accessLevel;
            mListedOnly = false;
            return true;
        }
        return false;
    }

    public void clearAccessLevel() {
        mListedOnly = true;
        mAccessLevel = AccessLevel.BLOCKED;
    }

    public long getInventoryLimit() {
        return mInventoryLimit;
    }

    public void setInventoryLimit(long limit) {
        mInventoryLimit = limit;
    }

    /** Candidates and players with only a charging override have no explicit network role. */
    public boolean isListedOnly() {
        return mListedOnly;
    }

    public boolean isOnline() {
        return mOnline;
    }

    @Override
    public String toString() {
        return "NetworkMember{uuid=" + mPlayerUUID + ", name='" + mCachedName + "', access=" + mAccessLevel + '}';
    }
}
