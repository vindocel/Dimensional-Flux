package dimensionalflux.common.connection;

import dimensionalflux.api.device.DimensionalDeviceType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.device.*;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.NetworkMember;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.common.data.SuperAdmin;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.integration.FtbTeamsCompat;
import dimensionalflux.common.util.SaturatingMath;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.*;

/**
 * A network on the logical server: it holds the loaded devices, runs the transfer cycle each tick, applies the
 * access rules and keeps the saved state.
 */
public class ServerDimensionalNetwork extends DimensionalNetwork {

    /** Higher priority first; batteries carry an offset that puts them last. */
    private static final Comparator<TileDimensionalDevice> DESCENDING_PRIORITY =
            (lhs, rhs) -> Integer.compare(rhs.getTransferHandler().getPriority(), lhs.getTransferHandler().getPriority());

    private final List<TileDimensionalDevice> mAll = new ArrayList<>();
    private final List<TileDimensionalDevice> mEmitters = new ArrayList<>();
    private final List<TileDimensionalDevice> mReceivers = new ArrayList<>();
    private final List<TileDimensionalDevice> mBatteries = new ArrayList<>();
    private final List<TileDimensionalDevice> mControllers = new ArrayList<>();

    /** Every loaded device of the network, so membership checks do not scan the lists. */
    private final Set<TileDimensionalDevice> mMembers = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Devices that join or leave at the start of the next cycle. */
    private final Set<TileDimensionalDevice> mToAdd = new LinkedHashSet<>();
    private final Set<TileDimensionalDevice> mToRemove = new LinkedHashSet<>();
    private boolean mSortConnections = true;

    private final NetworkTransferCycle mCycle = new NetworkTransferCycle();
    private final BufferBudget mBufferBudget = new BufferBudget();
    private final StagingLedger mStaging = new StagingLedger();
    private long mBufferLimiter;


    private final NetworkAccess mAccess = new NetworkAccess(this);

    private ServerDimensionalNetwork(int id, @Nonnull NetworkSettings settings) {
        super(id, settings);
    }

    ServerDimensionalNetwork(int id, String name, int color, @Nonnull SecurityLevel security, @Nonnull Player owner,
                             @Nonnull String password) {
        super(id, NetworkSettings.initial(name, color, owner.getUUID(), security));
        mMemberMap.put(owner.getUUID(), NetworkMember.create(owner, AccessLevel.OWNER));
        mAccess.setPassword(password);
    }

    // ---- saving ----

    /** Rebuilds a network from its saved form; every connection starts unloaded. */
    @Nonnull
    public static ServerDimensionalNetwork fromSave(@Nonnull NetworkSave save) {
        ServerDimensionalNetwork network = new ServerDimensionalNetwork(save.id(), new NetworkSettings(save.name(),
                save.color(), save.owner(), save.security(), save.alerts(), save.wirelessMode(), save.wirelessLimit(),
                save.sharedTeam(), save.scoreboardTeam(), save.shareByDemand()));
        for (NetworkMember member : save.members()) {
            network.mMemberMap.put(member.getPlayerUUID(), member);
        }
        for (DeviceSnapshot snapshot : save.connections()) {
            network.mConnectionMap.put(snapshot.pos(), new PhantomDimensionalDevice(snapshot));
        }
        network.mAccess.load(save);
        network.mHasController = network.hasController();
        return network;
    }

    @Nonnull
    public NetworkSave toSave() {
        List<DeviceSnapshot> connections = new ArrayList<>(mConnectionMap.size());
        for (IDimensionalDevice device : mConnectionMap.values()) {
            connections.add(device.snapshot().unloaded());
        }
        NetworkSettings s = mSettings;
        return new NetworkSave(mID, s.name(), s.color(), s.owner(), s.security(), s.alerts(), s.wirelessMode(),
                s.wirelessLimit(), s.sharedTeam(), mAccess.password(),
                List.copyOf(mMemberMap.values()), connections, mAccess.passwordLinks(), mAccess.revokedLinks(),
                s.scoreboardTeam(), s.shareByDemand());
    }

    /** Marks the saved networks changed, so the next world save writes them. */
    private static void markDirty() {
        DimensionalNetworkData.markDirty();
    }

    @Override
    public boolean setNetworkName(@Nonnull String name) {
        boolean changed = super.setNetworkName(name);
        if (changed) markDirty();
        return changed;
    }

    @Override
    public boolean setNetworkColor(int color) {
        boolean changed = super.setNetworkColor(color);
        if (changed) markDirty();
        return changed;
    }

    @Override
    public boolean setAlertsEnabled(boolean alerts) {
        boolean changed = super.setAlertsEnabled(alerts);
        if (changed) markDirty();
        return changed;
    }

    @Override
    public void setControllerWirelessLimit(long limit) {
        super.setControllerWirelessLimit(limit);
        markDirty();
    }

    @Override
    public void setControllerWirelessMode(int mode) {
        super.setControllerWirelessMode(mode);
        markDirty();
    }

    @Override
    public boolean isFtbTeamsAvailable() {
        return FtbTeamsCompat.isAvailable();
    }

    // ---- views for clients ----

    /** The explicit members with their presence, then the online players without a role as candidates. */
    @Nonnull
    public List<NetworkMember> membersView() {
        return membersView(false);
    }

    /** Same as {@link #membersView()}, showing Super Admin status only to viewers who are themselves Super Admins. */
    @Nonnull
    public List<NetworkMember> membersView(boolean showSuperAdmin) {
        var players = ServerLifecycleHooks.getCurrentServer().getPlayerList();
        List<NetworkMember> members = new ArrayList<>(mMemberMap.size() + players.getPlayerCount());
        for (NetworkMember member : mMemberMap.values()) {
            UUID uuid = member.getPlayerUUID();
            members.add(member.listed(players.getPlayer(uuid) != null, mAccess.hasTeamAccess(uuid)));
        }
        for (ServerPlayer player : players.getPlayers()) {
            if (getMemberByUUID(player.getUUID()) == null) {
                AccessLevel level = showSuperAdmin && SuperAdmin.isActive(player)
                        ? AccessLevel.SUPER_ADMIN : AccessLevel.BLOCKED;
                members.add(NetworkMember.candidate(player, level, hasSharedTeamAccess(player)));
            }
        }
        return members;
    }

    /** Every connection, loaded or not, as the connections list shows it. */
    @Nonnull
    public List<DeviceSnapshot> connectionsView() {
        List<DeviceSnapshot> snapshots = new ArrayList<>(mConnectionMap.size());
        for (IDimensionalDevice device : mConnectionMap.values()) {
            snapshots.add(device.snapshot());
        }
        return snapshots;
    }

    // ---- controller gate ----

    /** Set when the connections change, so the next tick refreshes the Controller gate. */
    private boolean mControllerCheck = true;

    /** Any Dimensional Controller linked to the network, loaded or not. */
    @Override
    public boolean hasController() {
        // the connection map holds loaded and unloaded devices and changes at once, unlike the loaded groups
        for (IDimensionalDevice device : mConnectionMap.values()) {
            if (device.getDeviceType().isController()) return true;
        }
        return false;
    }

    /** Sends the summary again when a Controller was the first linked or the last removed. */
    private void checkControllerChange() {
        if (!mControllerCheck) return;
        mControllerCheck = false;
        boolean has = hasController();
        if (has != mHasController) {
            mHasController = has;
            dimensionalflux.network.NetworkSync.broadcastSummary(this);
        }
    }

    // ---- loaded devices ----

    @Nonnull
    @Override
    public List<TileDimensionalDevice> getLogicalDevices(int logic) {
        return switch (logic) {
            case EMITTER -> mEmitters;
            case RECEIVER -> mReceivers;
            case STORAGE -> mBatteries;
            case CONTROLLER -> mControllers;
            default -> mAll;
        };
    }

    /** Puts a device in every group it belongs to: a battery both gives and takes energy. */
    private void place(TileDimensionalDevice device, boolean add) {
        DimensionalDeviceType type = device.getDeviceType();
        mSortConnections |= add ? mAll.add(device) : mAll.remove(device);
        if (type.givesEnergy()) {
            mSortConnections |= add ? mEmitters.add(device) : mEmitters.remove(device);
        }
        if (type.takesEnergy()) {
            mSortConnections |= add ? mReceivers.add(device) : mReceivers.remove(device);
        }
        if (type.isStorage()) {
            if (add) mBatteries.add(device); else mBatteries.remove(device);
        }
        if (type.isController()) {
            if (add) mControllers.add(device); else mControllers.remove(device);
        }
    }

    private void handleConnectionQueue() {
        if (!mToAdd.isEmpty()) {
            for (var device : mToAdd) {
                if (mMembers.add(device)) place(device, true);
            }
            mToAdd.clear();
        }
        if (!mToRemove.isEmpty()) {
            for (var device : mToRemove) {
                if (mMembers.remove(device)) place(device, false);
            }
            mToRemove.clear();
        }
        if (mSortConnections) {
            mEmitters.sort(DESCENDING_PRIORITY);
            mReceivers.sort(DESCENDING_PRIORITY);
            mSortConnections = false;
        }
    }

    public void markSortConnections() {
        mSortConnections = true;
    }

    @Override
    public boolean enqueueConnectionAddition(@Nonnull TileDimensionalDevice device) {
        if (mToAdd.contains(device) || mMembers.contains(device) && !mToRemove.contains(device)) {
            return false;
        }
        if (!mToRemove.remove(device)) {
            mToAdd.add(device);
        }
        mConnectionMap.put(device.getGlobalPos(), device);
        mAccess.onLinked(device.getGlobalPos());
        mControllerCheck = true;
        markDirty();
        return true;
    }

    @Override
    public void enqueueConnectionRemoval(@Nonnull TileDimensionalDevice device, boolean unload) {
        boolean queued = mToAdd.remove(device);
        boolean member = mMembers.contains(device) && !mToRemove.contains(device);
        if (!queued && !member) {
            return;
        }
        if (member) {
            mToRemove.add(device);
        }
        if (unload) {
            // the network remembers the device until its chunk loads again
            mConnectionMap.put(device.getGlobalPos(), new PhantomDimensionalDevice(device.snapshot().unloaded()));
        } else {
            mConnectionMap.remove(device.getGlobalPos());
            mAccess.onRemoved(device.getGlobalPos());
            mControllerCheck = true;
        }
        markDirty();
    }

    // ---- transfer cycle ----

    @Override
    public void onEndServerTick() {
        mStatistics.startProfiling();

        handleConnectionQueue();
        if (mAccess.checkDue()) {
            revokeUnauthorizedLinks();
            handleConnectionQueue();
        }
        checkControllerChange();

        mBufferLimiter = 0;
        mGuestDemandLast = mGuestDemand;
        mGuestDemand = 0;
        NetworkTransferCycle.Result result = mCycle.run(mAll, mEmitters, mReceivers, mBatteries, isShareByDemand());
        mStatistics.recordUnmet(result.unmet());
        mBufferBudget.record(result.consumed());
        // energy staged for devices that use this network as their backup waits for them after the cycle
        long guests = mGuestDemandLast;
        long available = SaturatingMath.subtract(SaturatingMath.subtract(bufferedEnergy(), heldForDemand()), guests);
        mCycle.moveExcessToBatteries(mAll, mBatteries, SaturatingMath.subtract(available, getBufferCapacity()));
        // buffers never hold more than the ceiling between cycles: what neither the machines nor the batteries took is lost
        mCycle.discardAbove(mAll, SaturatingMath.subtract(available, BufferBudget.MAXIMUM));
        int batteryDirection = 0;
        for (var battery : mBatteries) {
            var handler = battery.getTransferHandler();
            if (handler instanceof dimensionalflux.common.device.DimensionalBatteryHandler storage) {
                int direction = storage.transferDirection();
                // A single lens represents the buffer: show discharge if different batteries do both in this cycle.
                if (direction < 0 || batteryDirection == 0) batteryDirection = direction;
            }
            handler.onCycleEnd();
            if (handler.getChange() != 0) battery.markEnergyChanged();
        }
        if (batteryDirection != 0) mStatistics.recordBatteryActivity(batteryDirection);
        long limiter = mGuestDemandLast;
        for (var receiver : mReceivers) {
            limiter = SaturatingMath.add(limiter, receiver.getTransferHandler().getRequest());
        }
        mBufferLimiter = limiter;
        mStaging.resetAfterCycle(bufferedEnergy());
        mStatistics.stopProfiling();
    }

    /**
     * What devices using this network as their backup asked for after the last cycle, and in the tick before: machines
     * that push may stage that much more, and it is held for those devices instead of being moved into batteries.
     */
    private long mGuestDemand, mGuestDemandLast;

    /**
     * Gives a device that uses this network as its backup up to {@code amount}, from what this tick's cycle left;
     * called after every network ran its cycle. It counts as consumption of this network.
     */
    public long lend(long amount) {
        mGuestDemand = SaturatingMath.add(mGuestDemand, amount);
        long given = mCycle.lend(amount);
        if (given > 0) {
            mStatistics.recordBackupSupply(given);
            // part of it may have left the buffers, which pushing machines may fill again; no push came since the cycle
            mStaging.resetAfterCycle(bufferedEnergy());
        }
        return given;
    }

    /** Whether a device of this owner may use this network as its backup now. */
    public boolean allowsBackup(java.util.UUID owner) {
        return mAccess.allowsBackup(owner);
    }

    /** After every network ran its cycle: devices with a backup network take from it what this network left unmet. */
    public void supplyFromBackups() {
        for (var device : mReceivers) {
            if (device.usesBackup()) {
                long before = device.getTransferChange();
                device.supplyFromBackup();
                if (device.getTransferChange() < before) {
                    mStatistics.recordDeviceActivity(device.getDeviceType());
                }
            }
        }
    }

    /**
     * After every network and backup delivered, Receivers included: the broadcasters of this network complete the
     * machines that have a Receiver on them, where the player lets them. So the Receiver always goes first.
     */
    public void supplyReceiverMachines() {
        for (var device : mReceivers) {
            if (device instanceof dimensionalflux.common.device.TileTeslaBroadcaster tesla && tesla.supplyReceiverMachines(this)) {
                mStatistics.recordDeviceActivity(device.getDeviceType());
            }
        }
    }

    /** Buffered energy devices hold for the demand of the next ticks, which stays out of the reserve budget. */
    private long heldForDemand() {
        long held = 0;
        for (var device : mAll) {
            if (!device.getDeviceType().isStorage()) {
                held = SaturatingMath.add(held, device.getTransferHandler().getHeldForDemand());
            }
        }
        return held;
    }

    private long bufferedEnergy() {
        long stored = 0;
        for (var device : mAll) {
            if (!device.getDeviceType().isStorage()) {
                stored = SaturatingMath.add(stored, device.getTransferBuffer());
            }
        }
        return stored;
    }

    @Override
    public long getBufferCapacity() {
        return mBufferBudget.capacity();
    }

    @Override
    public long getBufferRoom() {
        // Pushing machines may stage what the receivers asked for, however much it is: it passes straight through.
        // What is left after the cycle above the ceiling is moved to batteries or lost, so staging is never storage.
        long allowance = Math.max(getBufferCapacity(), mBufferLimiter);
        return Math.max(0, allowance - mStaging.buffered());
    }

    @Override
    public void onStaged(long amount) {
        mStaging.change(amount);
    }

    @Override
    public long getBufferLimiter() {
        return mBufferLimiter;
    }

    // ---- access ----

    @Nonnull
    @Override
    public AccessLevel getPlayerAccess(@Nonnull Player player) {
        if (SuperAdmin.isActive((ServerPlayer) player)) {
            return AccessLevel.SUPER_ADMIN;
        }
        return super.getPlayerAccess(player);
    }

    @Override
    public boolean canPlayerAccess(@Nonnull Player player, @Nonnull String password) {
        return super.canPlayerAccess(player, password) || mAccess.acceptsPassword(player, password);
    }

    public boolean acceptsPassword(Player player, String password) {
        return mAccess.acceptsPassword(player, password);
    }

    public void rememberPasswordLink(TileDimensionalDevice device, Player player, String password) {
        if (mAccess.rememberPasswordLink(device, player, password)) {
            markDirty();
        }
    }

    /**
     * Whether a device that loads may keep its link: its owner still has access, or it was linked with the current
     * password. A link revoked while the device was unloaded is dropped once.
     */
    public boolean restoreLink(TileDimensionalDevice device) {
        if (mAccess.mayRestore(device)) {
            return true;
        }
        mConnectionMap.remove(device.getGlobalPos());
        mAccess.onRemoved(device.getGlobalPos());
        mControllerCheck = true;
        markDirty();
        return false;
    }

    public void recheckLinks() {
        mAccess.recheck();
    }

    private void revokeUnauthorizedLinks() {
        List<IDimensionalDevice> revoked = mAccess.unauthorized(mConnectionMap.values());
        for (var device : revoked) {
            if (device instanceof TileDimensionalDevice tile) {
                tile.disconnect();
            } else {
                // the unloaded block still carries the old network id until it loads
                mConnectionMap.remove(device.getGlobalPos());
                mAccess.revokeUnloaded(device.getGlobalPos());
                mControllerCheck = true;
            }
        }
        if (!revoked.isEmpty()) {
            markDirty();
        }
    }

    public void setPassword(@Nonnull String password) {
        mAccess.setPassword(password);
        markDirty();
    }

    @Override
    public boolean setSecurityLevel(@Nonnull SecurityLevel level) {
        if (!super.setSecurityLevel(level)) return false;
        mAccess.onSecurityChanged(level);
        markDirty();
        return true;
    }

    /**
     * Starts or stops sharing with the owner's scoreboard team (`/team`). The owner or an Admin may change it; it
     * always binds the owner's team.
     */
    public int setScoreboardSharing(ServerPlayer player, boolean share) {
        if (!getPlayerAccess(player).canEdit()) return DimensionalConstants.RESPONSE_NO_ADMIN;
        String team = share ? ownerScoreboardTeam(player) : null;
        if (share && team == null) return DimensionalConstants.RESPONSE_NO_TEAM;
        update(settings -> (share ? settings.withSharedTeam(Optional.empty()) : settings)
                .withScoreboardTeam(Optional.ofNullable(team)));
        recheckLinks();
        markDirty();
        return DimensionalConstants.RESPONSE_SUCCESS;
    }

    /** Starts or stops sharing with the owner's FTB party; the owner or an Admin may change it. */
    public int setTeamSharing(ServerPlayer player, boolean share) {
        if (!getPlayerAccess(player).canEdit()) return DimensionalConstants.RESPONSE_NO_ADMIN;
        UUID team = share ? FtbTeamsCompat.serverParty(getOwnerUUID()) : null;
        if (share && team == null) return DimensionalConstants.RESPONSE_NO_FTB_TEAM;
        UUID shared = getSharedTeam();
        if (share && shared != null && !shared.equals(team)) return DimensionalConstants.RESPONSE_REJECT;
        update(settings -> (share ? settings.withScoreboardTeam(Optional.empty()) : settings)
                .withSharedTeam(Optional.ofNullable(team)));
        recheckLinks();
        markDirty();
        return DimensionalConstants.RESPONSE_SUCCESS;
    }

    /** The scoreboard team of the network owner, online or not; null without one. */
    @Nullable
    private String ownerScoreboardTeam(ServerPlayer requester) {
        var server = requester.level().getServer();
        var owner = server.getPlayerList().getPlayer(getOwnerUUID());
        if (owner != null) return owner.getTeam() == null ? null : owner.getTeam().getName();
        NetworkMember member = getMemberByUUID(getOwnerUUID());
        String name = member != null ? member.getCachedName()
                : server.services().nameToIdCache().get(getOwnerUUID()).map(profile -> profile.name()).orElse(null);
        var team = name == null ? null : server.getScoreboard().getPlayersTeam(name);
        return team == null ? null : team.getName();
    }

    @Override
    public void onDelete() {
        super.onDelete();
        new ArrayList<>(mAll).forEach(TileDimensionalDevice::disconnect);
        new ArrayList<>(mToAdd).forEach(TileDimensionalDevice::disconnect);
        mAll.clear();
        mEmitters.clear();
        mReceivers.clear();
        mBatteries.clear();
        mControllers.clear();
        mMembers.clear();
        mToAdd.clear();
        mToRemove.clear();
        mStatistics.clearTransient();
    }

    @Override
    public boolean isValid() {
        return true;
    }

    // ---- membership ----

    @Override
    public int changeMembership(@Nonnull Player player, @Nonnull UUID targetUUID, byte type) {
        int code = editMembership(player, targetUUID, type);
        if (code == DimensionalConstants.RESPONSE_SUCCESS) {
            markDirty();
        }
        return code;
    }

    /**
     * Whether a player with the given access may change the access, block or inventory charging of a target. The
     * owner and a super admin may manage anyone but the owner; an Admin only players without an Admin or Owner role.
     */
    private static boolean mayManage(AccessLevel actor, @Nullable NetworkMember target) {
        if (actor.canDelete()) return true;
        if (!actor.canEdit()) return false;
        if (target == null || !target.hasRole()) return true;
        AccessLevel role = target.getRole();
        return role != AccessLevel.ADMIN && role != AccessLevel.OWNER;
    }

    /** Whether a player could use the network if no block stood in the way: a saved role, the team or public access. */
    private boolean hasAccessApartFromBlock(UUID target, @Nullable NetworkMember member) {
        if (member != null && member.hasRole()) return true;
        return getSecurityLevel() == SecurityLevel.PUBLIC || mAccess.hasTeamAccess(target);
    }

    @Nullable
    private static ServerPlayer onlinePlayer(UUID uuid) {
        var server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.getPlayerList().getPlayer(uuid);
    }

    /**
     * Sets one player's inventory charging rule: {@link NetworkMember#INHERIT_INVENTORY_LIMIT} follows the team, 0
     * stops it, any other value is the player's own limit. A rule may be given to an online player without adding a
     * network role. Needs a Controller on the network; an Admin may not change it for another Admin.
     */
    public int editInventoryLimit(ServerPlayer player, UUID target, long limit) {
        AccessLevel access = getPlayerAccess(player);
        if (!access.canEdit()) return DimensionalConstants.RESPONSE_NO_ADMIN;
        if (getOwnerUUID().equals(target) || limit < NetworkMember.INHERIT_INVENTORY_LIMIT) {
            return DimensionalConstants.RESPONSE_INVALID_USER;
        }
        if (!hasController()) return DimensionalConstants.RESPONSE_NO_CONTROLLER;
        NetworkMember member = getMemberByUUID(target);
        if (!mayManage(access, member)) return DimensionalConstants.RESPONSE_NO_OWNER;
        if (member != null && member.isBlocked()) return DimensionalConstants.RESPONSE_INVALID_USER;
        if (member == null) {
            if (limit == NetworkMember.INHERIT_INVENTORY_LIMIT) return DimensionalConstants.RESPONSE_SUCCESS;
            ServerPlayer recipient = onlinePlayer(target);
            if (recipient == null) return DimensionalConstants.RESPONSE_INVALID_USER;
            member = NetworkMember.candidate(recipient, AccessLevel.BLOCKED, false);
            mMemberMap.put(target, member);
        }
        member.setInventoryLimit(limit);
        if (member.isEmpty()) mMemberMap.remove(target);
        markDirty();
        return DimensionalConstants.RESPONSE_SUCCESS;
    }

    /** Removes the explicit role; the entry stays while a block or a charging rule is left on it. */
    private void clearMemberRole(NetworkMember member) {
        member.clearAccessLevel();
        if (member.isEmpty()) mMemberMap.remove(member.getPlayerUUID());
    }

    /**
     * The role rules: Admins manage Users and players without a role; only the owner (or a super admin) manages
     * Admins, promotes and demotes, and transfers ownership. Promoting, blocking and transferring need a Controller on
     * the network. While a player is blocked nothing else about them changes until the block is lifted.
     */
    private int editMembership(Player player, UUID targetUUID, byte type) {
        final AccessLevel access = getPlayerAccess(player);
        if (!access.canEdit()) {
            return DimensionalConstants.RESPONSE_NO_ADMIN;
        }
        final boolean ownerPermission = access.canDelete();
        final NetworkMember current = getMemberByUUID(targetUUID);
        if (getOwnerUUID().equals(targetUUID)
                || current != null && current.hasRole() && current.getRole() == AccessLevel.OWNER) {
            return DimensionalConstants.RESPONSE_INVALID_USER;
        }
        if (!mayManage(access, current)) {
            return DimensionalConstants.RESPONSE_NO_OWNER;
        }
        final boolean blocked = current != null && current.isBlocked();

        if (type == DimensionalConstants.MEMBERSHIP_BLOCK) {
            if (!hasController()) return DimensionalConstants.RESPONSE_NO_CONTROLLER;
            if (blocked) return DimensionalConstants.RESPONSE_INVALID_USER;
            if (current != null) {
                current.setBlocked(true);
                return DimensionalConstants.RESPONSE_SUCCESS;
            }
            ServerPlayer target = onlinePlayer(targetUUID);
            if (target == null) return DimensionalConstants.RESPONSE_INVALID_USER;
            NetworkMember member = NetworkMember.candidate(target, AccessLevel.BLOCKED, false);
            member.setBlocked(true);
            mMemberMap.put(targetUUID, member);
            return DimensionalConstants.RESPONSE_SUCCESS;
        }
        if (type == DimensionalConstants.MEMBERSHIP_UNBLOCK) {
            // lifting a block needs no Controller, so nobody stays locked out after the last one is removed
            if (!blocked) return DimensionalConstants.RESPONSE_INVALID_USER;
            current.setBlocked(false);
            if (current.isEmpty()) mMemberMap.remove(targetUUID);
            return DimensionalConstants.RESPONSE_SUCCESS;
        }
        if (blocked) {
            // the block outranks everything else; the other settings wait until it is lifted
            return DimensionalConstants.RESPONSE_INVALID_USER;
        }

        switch (type) {
            case DimensionalConstants.MEMBERSHIP_SET_USER -> {
                if (current != null && current.hasRole() && current.getRole() == AccessLevel.ADMIN) {
                    // demoting an Admin: owner only, which mayManage already checked
                    if (!hasController()) return DimensionalConstants.RESPONSE_NO_CONTROLLER;
                }
                if (current != null) {
                    return current.setAccessLevel(AccessLevel.USER)
                            ? DimensionalConstants.RESPONSE_SUCCESS : DimensionalConstants.RESPONSE_INVALID_USER;
                }
                ServerPlayer target = onlinePlayer(targetUUID);
                if (target == null) return DimensionalConstants.RESPONSE_INVALID_USER;
                mMemberMap.put(targetUUID, NetworkMember.create(target, AccessLevel.USER));
                return DimensionalConstants.RESPONSE_SUCCESS;
            }
            case DimensionalConstants.MEMBERSHIP_SET_ADMIN -> {
                if (!ownerPermission) return DimensionalConstants.RESPONSE_NO_OWNER;
                if (!hasController()) return DimensionalConstants.RESPONSE_NO_CONTROLLER;
                if (!hasAccessApartFromBlock(targetUUID, current)) return DimensionalConstants.RESPONSE_INVALID_USER;
                if (current != null) {
                    return current.setAccessLevel(AccessLevel.ADMIN)
                            ? DimensionalConstants.RESPONSE_SUCCESS : DimensionalConstants.RESPONSE_INVALID_USER;
                }
                ServerPlayer target = onlinePlayer(targetUUID);
                if (target == null) return DimensionalConstants.RESPONSE_INVALID_USER;
                mMemberMap.put(targetUUID, NetworkMember.create(target, AccessLevel.ADMIN));
                return DimensionalConstants.RESPONSE_SUCCESS;
            }
            case DimensionalConstants.MEMBERSHIP_CANCEL_MEMBERSHIP -> {
                if (current == null || !current.hasRole()) return DimensionalConstants.RESPONSE_INVALID_USER;
                clearMemberRole(current);
                return DimensionalConstants.RESPONSE_SUCCESS;
            }
            case DimensionalConstants.MEMBERSHIP_TRANSFER_OWNERSHIP -> {
                if (!ownerPermission) return DimensionalConstants.RESPONSE_NO_OWNER;
                if (!hasController()) return DimensionalConstants.RESPONSE_NO_CONTROLLER;
                if (current != null) {
                    demoteOwners();
                    update(settings -> settings.withOwner(targetUUID));
                    current.setAccessLevel(AccessLevel.OWNER);
                    return DimensionalConstants.RESPONSE_SUCCESS;
                }
                ServerPlayer target = onlinePlayer(targetUUID);
                if (target == null) return DimensionalConstants.RESPONSE_INVALID_USER;
                demoteOwners();
                mMemberMap.put(targetUUID, NetworkMember.create(target, AccessLevel.OWNER));
                update(settings -> settings.withOwner(targetUUID));
                return DimensionalConstants.RESPONSE_SUCCESS;
            }
            default -> {
                return DimensionalConstants.RESPONSE_INVALID_USER;
            }
        }
    }

    /** Before ownership moves, the previous owner becomes a user. */
    private void demoteOwners() {
        for (NetworkMember member : getAllMembers()) {
            if (member.hasRole() && member.getRole() == AccessLevel.OWNER) {
                member.setAccessLevel(AccessLevel.USER);
            }
        }
    }
}
