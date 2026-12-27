package dimensionalflux.common.connection;

import net.minecraft.core.GlobalPos;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import dimensionalflux.api.device.IDimensionalDevice;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.NetworkMember;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.common.data.SuperAdmin;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.integration.FtbTeamsCompat;

import javax.annotation.Nonnull;
import java.util.*;

/**
 * Who may keep devices linked to a server network. A link stays while its owner can use the network (owner, a
 * member with access, a super admin, a shared team, or anyone on a public network), or while it was made
 * with the current password. Links that lose access are revoked, including those of unloaded devices, which drop
 * their stored link once they load.
 */
final class NetworkAccess {

    /** Ticks between two checks of every link. */
    private static final int CHECK_INTERVAL = 20;

    private final ServerDimensionalNetwork mNetwork;
    private String mPassword = "";
    /** Devices linked with the password by a player who is not a member. */
    private final Map<GlobalPos, UUID> mPasswordLinks = new HashMap<>();
    /** Unloaded devices whose link was revoked; they unlink when they load. */
    private final Set<GlobalPos> mRevokedLinks = new HashSet<>();
    private int mCheckTicks;

    NetworkAccess(ServerDimensionalNetwork network) {
        mNetwork = network;
    }

    // ---- saved state ----

    String password() {
        return mPassword;
    }

    List<NetworkSave.PasswordLink> passwordLinks() {
        List<NetworkSave.PasswordLink> links = new ArrayList<>(mPasswordLinks.size());
        mPasswordLinks.forEach((pos, player) -> links.add(new NetworkSave.PasswordLink(pos, player)));
        return links;
    }

    List<GlobalPos> revokedLinks() {
        return List.copyOf(mRevokedLinks);
    }

    void load(NetworkSave save) {
        String stored = save.password();
        if (!stored.isEmpty() && !PasswordHash.isHashed(stored)) {
            mPassword = PasswordHash.hash(stored);
            DimensionalNetworkData.markDirty();
        } else {
            mPassword = stored;
        }
        mPasswordLinks.clear();
        for (NetworkSave.PasswordLink link : save.passwordLinks()) {
            mPasswordLinks.put(link.device(), link.player());
        }
        mRevokedLinks.clear();
        mRevokedLinks.addAll(save.revokedLinks());
    }

    // ---- password ----

    boolean acceptsPassword(Player player, String password) {
        return mNetwork.getSecurityLevel() == SecurityLevel.ENCRYPTED && !password.isEmpty()
                && PasswordHash.matches(password, mPassword)
                && !mNetwork.isExplicitlyBlocked(player.getUUID());
    }

    /** @return whether a link was recorded */
    boolean rememberPasswordLink(TileDimensionalDevice device, Player player, String password) {
        if (acceptsPassword(player, password)) {
            mPasswordLinks.put(device.getGlobalPos(), player.getUUID());
            return true;
        }
        return false;
    }

    /** A new password ends the links made with the old one. */
    void setPassword(@Nonnull String password) {
        if (password.isEmpty()) {
            if (!mPassword.isEmpty()) {
                mPasswordLinks.clear();
                recheck();
            }
            mPassword = "";
            return;
        }
        if (!PasswordHash.matches(password, mPassword)) {
            mPasswordLinks.clear();
            recheck();
            mPassword = PasswordHash.hash(password);
        }
    }

    /** Leaving password mode ends the password links. */
    void onSecurityChanged(SecurityLevel level) {
        if (level != SecurityLevel.ENCRYPTED) {
            mPasswordLinks.clear();
        }
        recheck();
    }

    // ---- links ----

    void onLinked(GlobalPos pos) {
        mRevokedLinks.remove(pos);
    }

    void onRemoved(GlobalPos pos) {
        mPasswordLinks.remove(pos);
    }

    /** Checks every link on the next tick. */
    void recheck() {
        mCheckTicks = 0;
    }

    /** Whether a check is due this tick; checks run once a second or right after {@link #recheck()}. */
    boolean checkDue() {
        if (--mCheckTicks <= 0) {
            mCheckTicks = CHECK_INTERVAL;
            return true;
        }
        return false;
    }

    private boolean hasOngoingAccess(UUID owner) {
        if (mNetwork.getOwnerUUID().equals(owner) || Util.NIL_UUID.equals(owner)) return true;
        var server = ServerLifecycleHooks.getCurrentServer();
        var player = server == null ? null : server.getPlayerList().getPlayer(owner);
        if (player != null && SuperAdmin.isActive(player)) return true;
        NetworkMember member = mNetwork.getMemberByUUID(owner);
        if (member != null && !member.isListedOnly()) return member.getAccessLevel().canUse();
        if (mNetwork.getSecurityLevel() == SecurityLevel.PUBLIC) return true;
        return hasTeamAccess(owner);
    }

    /** Whether the network's shared FTB party or scoreboard team includes a player, online or not. */
    boolean hasTeamAccess(UUID owner) {
        var server = ServerLifecycleHooks.getCurrentServer();
        var player = server == null ? null : server.getPlayerList().getPlayer(owner);
        if (player != null) return mNetwork.hasSharedTeamAccess(player);

        UUID team = mNetwork.getSharedTeam();
        if (team != null && team.equals(FtbTeamsCompat.serverParty(owner))) return true;
        String scoreboardTeam = mNetwork.getScoreboardTeam();
        if (server == null || scoreboardTeam == null) return false;
        var scoreboard = server.getScoreboard();
        String name = server.services().nameToIdCache().get(owner)
                .map(profile -> profile.name())
                .orElseGet(() -> {
                    NetworkMember member = mNetwork.getMemberByUUID(owner);
                    return member == null ? null : member.getCachedName();
                });
        if (name == null || name.isEmpty()) return false;
        var teamEntry = scoreboard.getPlayersTeam(name);
        return teamEntry != null && scoreboardTeam.equals(teamEntry.getName());
    }

    /**
     * Whether the owner of a device may draw on this network as its backup: the same lasting access a link needs
     * (owner, member, shared team or public network, or a super administrator online), but never for a device without
     * an owner, and a password does not count, since a backup is chosen without one.
     */
    boolean allowsBackup(UUID owner) {
        return !Util.NIL_UUID.equals(owner) && hasOngoingAccess(owner);
    }

    private boolean canKeepPasswordLink(IDimensionalDevice device) {
        UUID owner = device.getOwnerUUID();
        return mNetwork.getSecurityLevel() == SecurityLevel.ENCRYPTED
                && owner.equals(mPasswordLinks.get(device.getGlobalPos()))
                && !mNetwork.isExplicitlyBlocked(owner);
    }

    /**
     * Whether a device that loads may keep its link. A link revoked while the device was unloaded is dropped once.
     */
    boolean mayRestore(TileDimensionalDevice device) {
        return !mRevokedLinks.remove(device.getGlobalPos())
                && (hasOngoingAccess(device.getOwnerUUID()) || canKeepPasswordLink(device));
    }

    /**
     * The links that lost access, with the access of each owner worked out once.
     */
    List<IDimensionalDevice> unauthorized(Collection<IDimensionalDevice> connections) {
        var access = new HashMap<UUID, Boolean>();
        var revoked = new ArrayList<IDimensionalDevice>();
        for (var device : connections) {
            if (!access.computeIfAbsent(device.getOwnerUUID(), this::hasOngoingAccess) && !canKeepPasswordLink(device)) {
                revoked.add(device);
            }
        }
        return revoked;
    }

    /** An unloaded device lost its link: it unlinks when it loads. */
    void revokeUnloaded(GlobalPos pos) {
        mPasswordLinks.remove(pos);
        mRevokedLinks.add(pos);
    }
}
