package dimensionalflux.register;

import dimensionalflux.client.ClientCompat;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import dimensionalflux.DimensionalFlux;
import dimensionalflux.client.ClientCache;
import dimensionalflux.client.render.BlockHighlighter;

/** Game events on the client. */
@EventBusSubscriber(value = Dist.CLIENT, modid = DimensionalFlux.MODID)
public final class ClientEventHandler {

    private ClientEventHandler() {
    }

    /** Leaving a world forgets its networks and highlights. */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientCache.release();
        dimensionalflux.client.ConfigServerState.clear();
        BlockHighlighter.clear();
        dimensionalflux.client.render.TeslaBroadcasterRenderer.clear();
    }

    /** Steelframe controls look pressed while the left mouse button holds them down. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            dimensionalflux.client.gui.DfStyle.mousePressed(event.getMouseX(), event.getMouseY());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getButton() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            dimensionalflux.client.gui.DfStyle.mouseReleased();
        }
    }

    @SubscribeEvent
    public static void onScreenClosing(ScreenEvent.Closing event) {
        dimensionalflux.client.gui.DfStyle.mouseReleased();
    }

    /**
     * Sneaking and turning the mouse wheel with the Dimensional Configurator in the main hand switches it between
     * configure and wrench mode, instead of changing the hotbar slot.
     */
    @SubscribeEvent
    public static void onScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null || ClientCompat.screen() != null || !player.isShiftKeyDown() || event.getScrollDeltaY() == 0
                || !(player.getMainHandItem().getItem() instanceof dimensionalflux.common.item.ItemDimensionalConfigurator)) {
            return;
        }
        event.setCanceled(true);
        net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                dimensionalflux.network.c2s.ConfiguratorModeRequest.INSTANCE);
    }

}
