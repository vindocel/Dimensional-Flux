package dimensionalflux.network;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import dimensionalflux.common.connection.DeviceSnapshot;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.connection.NetworkSummary;
import dimensionalflux.common.connection.NetworkView;
import dimensionalflux.common.connection.ServerDimensionalNetwork;
import dimensionalflux.common.data.SuperAdmin;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.network.s2c.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Server side: builds and sends the payloads that keep clients in step with networks, devices and players. */
public final class NetworkSync {

    private NetworkSync() {
    }

    /** Answers a request of the screen the token names. */
    public static void respond(ServerPlayer player, int token, int key, int code) {
        PacketDistributor.sendToPlayer(player, new ResponsePayload(token, key, code));
    }

    private static NetworkSummary summaryFor(ServerPlayer player, DimensionalNetwork network) {
        return SuperAdmin.isActive(player) || network.canPlayerAccess(player)
                ? network.summary() : network.summary().redactedForNonMember();
    }

    private static List<NetworkSummary> summariesFor(ServerPlayer player, Collection<? extends DimensionalNetwork> networks) {
        List<NetworkSummary> summaries = new ArrayList<>(networks.size());
        for (DimensionalNetwork network : networks) {
            summaries.add(summaryFor(player, network));
        }
        return summaries;
    }

    /** Sends the settings of several networks to a player, as on login. */
    public static void sendSummaries(ServerPlayer player, Collection<? extends DimensionalNetwork> networks) {
        PacketDistributor.sendToPlayer(player, new NetworkSummaryPayload(summariesFor(player, networks)));
    }

    /** Sends the settings of a network to every player, redacting private fields for non-members. */
    public static void broadcastSummary(DimensionalNetwork network) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, new NetworkSummaryPayload(List.of(summaryFor(player, network))));
        }
    }

    /**
     * After a change of roles, blocks, ownership or team sharing: sends the network's summary and member list to every
     * online player whose open device or configurator screen holds that network, so the screens follow the new access
     * without being reopened (an open Charge Items tab shows or hides its controls).
     */
    public static void refreshOpenScreens(DimensionalNetwork network) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof dimensionalflux.common.connection.DimensionalMenu menu
                    && menu.mProvider.getNetworkID() == network.getNetworkID()) {
                sendView(player, network, NetworkView.SUMMARY);
                sendView(player, network, NetworkView.MEMBERS);
            }
        }
    }

    /** Sends a view of a network to the player who asked for it. */
    public static void sendView(ServerPlayer player, DimensionalNetwork network, NetworkView view) {
        int id = network.getNetworkID();
        switch (view) {
            case SUMMARY -> PacketDistributor.sendToPlayer(player, new NetworkSummaryPayload(List.of(summaryFor(player, network))));
            case MEMBERS -> {
                if (network instanceof ServerDimensionalNetwork server) {
                    PacketDistributor.sendToPlayer(player, new NetworkMembersPayload(id,
                            server.membersView(dimensionalflux.common.data.SuperAdmin.isActive(player))));
                }
            }
            case CONNECTIONS -> {
                if (network instanceof ServerDimensionalNetwork server) {
                    PacketDistributor.sendToPlayer(player, new NetworkConnectionsPayload(id, server.connectionsView(), true));
                }
            }
            case STATISTICS -> PacketDistributor.sendToPlayer(player, new NetworkStatisticsPayload(id, network.getStatistics().view()));
            case RANKING -> PacketDistributor.sendToPlayer(player, new NetworkRankingPayload(id, network.getStatistics().rankingView()));
        }
    }

    /** Sends fresh figures of a few connections, for the rows a list shows. */
    public static void sendConnections(ServerPlayer player, DimensionalNetwork network, List<DeviceSnapshot> snapshots) {
        PacketDistributor.sendToPlayer(player, new NetworkConnectionsPayload(network.getNetworkID(), snapshots, false));
    }

    public static void broadcastDeleted(int networkId) {
        PacketDistributor.sendToAllPlayers(new NetworkDeletedPayload(networkId));
    }

    /** Sends the player their super admin status. */
    public static void syncPlayerData(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new PlayerCapabilityPayload(SuperAdmin.isActive(player)));
    }

    /**
     * Sends the live figures of a device to the player whose screen shows it, with its transfer history only when
     * {@code withHistory}: the history changes once a second at most.
     */
    public static void sendDeviceGui(ServerPlayer player, TileDimensionalDevice device, boolean withHistory) {
        var handler = device.getTransferHandler();
        var history = device.getTransferHistory();
        PacketDistributor.sendToPlayer(player, withHistory
                ? new DeviceGuiSync(device.getBlockPos(), handler.getDisplayChange(), handler.getBuffer(), true,
                history.input(), history.output())
                : DeviceGuiSync.figures(device.getBlockPos(), handler.getDisplayChange(), handler.getBuffer()));
    }

    /** Sends the stored energy of a device to every player who sees its chunk. */
    public static void sendEnergyToTracking(TileDimensionalDevice device, long energy) {
        ServerLevel level = (ServerLevel) device.getLevel();
        PacketDistributor.sendToPlayersTrackingChunk(level, level.getChunkAt(device.getBlockPos()).getPos(),
                new DeviceEnergySync(device.getBlockPos(), energy));
    }
}
