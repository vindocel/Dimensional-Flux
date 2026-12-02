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
 * A player with a role in a network. The server saves the players with an explicit role, a block or a charging
 * rule; the member list it sends also carries the online players without one as candidates, marked listed only.
 * <p>
 * A block is kept apart from the role: while it is on the player has no access at all, and lifting it gives back
 * the role saved before (and any team access).
 */
public class NetworkMember {

    public static final long INHERIT_INVENTORY_LIMIT = -1;

    /** The saved form: the player, optional network role, block and any individual charging policy. */
    public static final Codec<NetworkMember> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("player").forGetter(NetworkMember::getPlayerUUID),
            Codec.STRING.fieldOf("name").forGetter(NetworkMember::getCachedName),
            AccessLevel.CODEC.fieldOf("access").forGetter(NetworkMember::getRole),
            Codec.BOOL.optionalFieldOf("listed_only", false).forGetter(m -> m.mListedOnly),
            Codec.LONG.optionalFieldOf("inventory_limit", INHERIT_INVENTORY_LIMIT).forGetter(NetworkMember::getInventoryLimit),
            Codec.BOOL.optionalFieldOf("blocked", false).forGetter(NetworkMember::isBlocked)
    ).apply(instance, (uuid, name, access, listedOnly, limit, blocked) ->
            new NetworkMember(uuid, name, access, listedOnly, false, limit, blocked, false)));

    /**
     * The form the member list sends, with whether the player is a candidate only, whether they are online and
     * whether the shared team gives them access.
     */
    public static final StreamCodec<ByteBuf, NetworkMember> STREAM_CODEC = StreamCodec.of((buf, member) -> {
        UUIDUtil.STREAM_CODEC.encode(buf, member.mPlayerUUID);
        ByteBufCodecs.STRING_UTF8.encode(buf, member.mCachedName);
        AccessLevel.STREAM_CODEC.encode(buf, member.mRole);
        buf.writeBoolean(member.mListedOnly);
        buf.writeBoolean(member.mOnline);
        buf.writeLong(member.mInventoryLimit);
        buf.writeBoolean(member.mBlocked);
        buf.writeBoolean(member.mTeamAccess);
    }, buf -> new NetworkMember(UUIDUtil.STREAM_CODEC.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
            AccessLevel.STREAM_CODEC.decode(buf), buf.readBoolean(), buf.readBoolean(), buf.readLong(),
            buf.readBoolean(), buf.readBoolean()));

    private final UUID mPlayerUUID;
    private final String mCachedName;
    /** The explicit role; meaningless while {@link #mListedOnly}. */
    private AccessLevel mRole;
    private boolean mListedOnly;
    private boolean mBlocked;
    private final boolean mOnline;
    private final boolean mTeamAccess;
    private long mInventoryLimit;

    private NetworkMember(@Nonnull UUID uuid, @Nonnull String name, @Nonnull AccessLevel role, boolean listedOnly,
                          boolean online, long inventoryLimit, boolean blocked, boolean teamAccess) {
        mPlayerUUID = Objects.requireNonNull(uuid);
        mCachedName = name.isEmpty() ? "[Anonymous]" : name;
        // an explicit BLOCKED role is the older form of a block without a role
        if (role == AccessLevel.BLOCKED && !listedOnly) {
            blocked = true;
            listedOnly = true;
        }
        mRole = role;
        mListedOnly = listedOnly;
        mOnline = online;
        mInventoryLimit = Math.max(INHERIT_INVENTORY_LIMIT, inventoryLimit);
        mBlocked = blocked;
        mTeamAccess = teamAccess;
    }

    @Nonnull
    public static NetworkMember create(@Nonnull Player player, @Nonnull AccessLevel access) {
        return new NetworkMember(player.getUUID(), player.getGameProfile().name(), access, false, false,
                INHERIT_INVENTORY_LIMIT, false, false);
    }

    /** This member as the member list shows it, with their presence and team access. */
    @Nonnull
    public NetworkMember listed(boolean online, boolean teamAccess) {
        return new NetworkMember(mPlayerUUID, mCachedName, mRole, mListedOnly, online, mInventoryLimit, mBlocked, teamAccess);
    }

    /** An online player without a role, shown as a candidate in the member list or holding only a rule. */
    @Nonnull
    public static NetworkMember candidate(@Nonnull Player player, @Nonnull AccessLevel access, boolean teamAccess) {
        return new NetworkMember(player.getUUID(), player.getGameProfile().name(), access, true, true,
                INHERIT_INVENTORY_LIMIT, false, teamAccess);
    }

    @Nonnull
    public UUID getPlayerUUID() {
        return mPlayerUUID;
    }

    @Nonnull
    public String getCachedName() {
        return mCachedName;
    }

    /**
     * The access this entry gives by itself: BLOCKED while blocked, the explicit role otherwise. For an entry without
     * a role, see {@link #isListedOnly()}.
     */
    @Nonnull
    public AccessLevel getAccessLevel() {
        return mBlocked ? AccessLevel.BLOCKED : mRole;
    }

    /** The saved role, kept while a block is on. BLOCKED (or a candidate's level) when there is none. */
    @Nonnull
    public AccessLevel getRole() {
        return mRole;
    }

    /** Whether an explicit role (User, Admin or Owner) is saved, blocked or not. */
    public boolean hasRole() {
        return !mListedOnly;
    }

    public boolean setAccessLevel(@Nonnull AccessLevel role) {
        if (role == AccessLevel.BLOCKED) {
            return setBlocked(true);
        }
        if (mListedOnly || mRole != role) {
            mRole = role;
            mListedOnly = false;
            return true;
        }
        return false;
    }

    /** Removes the explicit role; a block and a charging rule stay. */
    public void clearAccessLevel() {
        mListedOnly = true;
        mRole = AccessLevel.BLOCKED;
    }

    public boolean isBlocked() {
        return mBlocked;
    }

    public boolean setBlocked(boolean blocked) {
        if (mBlocked == blocked) return false;
        mBlocked = blocked;
        return true;
    }

    /** Whether the network's shared team (FTB or /team) gives this player access; sent with the member list only. */
    public boolean hasTeamAccess() {
        return mTeamAccess;
    }

    public long getInventoryLimit() {
        return mInventoryLimit;
    }

    public void setInventoryLimit(long limit) {
        mInventoryLimit = limit;
    }

    /** Whether the entry sets nothing: no role, no block and no charging rule. */
    public boolean isEmpty() {
        return mListedOnly && !mBlocked && mInventoryLimit == INHERIT_INVENTORY_LIMIT;
    }

    /**
     * Whether this entry gives no explicit access level: candidates and players with only a charging rule. A blocked
     * player is explicit (their level is BLOCKED).
     */
    public boolean isListedOnly() {
        return mListedOnly && !mBlocked;
    }

    public boolean isOnline() {
        return mOnline;
    }

    @Override
    public String toString() {
        return "NetworkMember{uuid=" + mPlayerUUID + ", name='" + mCachedName + "', role=" + mRole
                + ", listedOnly=" + mListedOnly + ", blocked=" + mBlocked + '}';
    }
}
