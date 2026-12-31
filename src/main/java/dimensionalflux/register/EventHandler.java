package dimensionalflux.register;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.connection.DimensionalNetworkData;
import dimensionalflux.common.level.DimensionalChunkLoading;
import dimensionalflux.common.util.DimensionalCommands;
import dimensionalflux.network.NetworkSync;

/** Game events on the server: the network tick, joining players, commands and the end of a world. */
@EventBusSubscriber(modid = DimensionalFlux.MODID)
public final class EventHandler {

    private EventHandler() {
    }

    /** Every network moves its energy once a tick, after the world ticked. */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        // the broadcasters look for machines first, while every machine can still take energy this tick
        dimensionalflux.common.device.MachineScans.run();
        for (DimensionalNetwork network : DimensionalNetworkData.getAllNetworks()) {
            network.onEndServerTick();
        }
        // then backup networks cover what each network left unmet, after serving their own consumers
        for (DimensionalNetwork network : DimensionalNetworkData.getAllNetworks()) {
            if (network instanceof dimensionalflux.common.connection.ServerDimensionalNetwork server) {
                server.supplyFromBackups();
            }
        }
        // and last the machines a Receiver feeds first, for the broadcasters allowed to complete what is missing
        for (DimensionalNetwork network : DimensionalNetworkData.getAllNetworks()) {
            if (network instanceof dimensionalflux.common.connection.ServerDimensionalNetwork server) {
                server.supplyReceiverMachines();
            }
        }
        // the online rule of chunk loading: soon after the world starts, then twice a minute for membership changes
        if (event.getServer().getTickCount() % 600 == 100) {
            DimensionalChunkLoading.refresh(event.getServer());
        }
    }

    /** The leaving player no longer counts as online, although the player list still holds the player here. */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DimensionalChunkLoading.refresh(player.level().getServer(), player);
        }
    }

    /** Drops the loaded networks, so the next single-player world loads its own. */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        DimensionalNetworkData.release();
        DimensionalChunkLoading.reset();
        dimensionalflux.common.device.NetworkBridges.clear();
        dimensionalflux.common.device.ReceiverLocks.clear();
        dimensionalflux.common.device.MachineScans.clear();
        dimensionalflux.DimensionalConfig.clearOverrides();
    }

    /**
     * A joining player gets the list of networks and their super admin status, and the chunks of the player's
     * networks load again under the online rule of chunk loading.
     */
    @SubscribeEvent
    public static void onPlayerJoined(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            DimensionalChunkLoading.refresh(player.level().getServer());
            NetworkSync.sendSummaries(player, DimensionalNetworkData.getAllNetworks());
            NetworkSync.syncPlayerData(player);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, dimensionalflux.network.s2c.ConfigStatePayload.current());
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        DimensionalCommands.register(event.getDispatcher());
    }
}
