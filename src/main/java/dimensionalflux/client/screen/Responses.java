package dimensionalflux.client.screen;

import dimensionalflux.DimensionalFlux;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.ClientCompat;
import dimensionalflux.api.DimensionalConstants;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

/**
 * The answers of the server to the requests of a device screen: a refusal shows a toast, except for the requests whose
 * windows write the reason inside themselves.
 */
final class Responses {

    private Responses() {
    }

    static void handle(DeviceScreen screen, int key, int code) {
        DimensionalTranslate message = DimensionalTranslate.fromResponseCode(code);
        if (message != null && !answersInScreen(key, code)) {
            ClientCompat.toast(SystemToast.SystemToastId.WORLD_ACCESS_FAILURE, Component.literal(DimensionalFlux.NAME),
                    message.getComponent());
        }
        if (key == DimensionalConstants.REQUEST_PREPARE_DELETE_NETWORK) {
            var network = screen.takeDeletionRequest();
            if (network != null && code < DimensionalConstants.RESPONSE_REQUIRE_PASSWORD) {
                screen.openWindow(confirmDeletion(screen, network, code));
            }
        }
    }

    /** Confirms which network to delete, leaving the screen and its other windows open. */
    private static steelframe.api.screen.Window confirmDeletion(DeviceScreen screen,
                                                                dimensionalflux.common.connection.DimensionalNetwork network, int code) {
        int w = dimensionalflux.client.gui.DfStyle.PANEL_W, center = w / 2;
        return steelframe.api.screen.Window.of("delete_network", DimensionalTranslate.DELETE_NETWORK.getComponent(), w, 46)
                .opensAt(0, DeviceScreen.POPUP_TOP)
                .content(panel -> {
                    panel.paint(c -> c.scrollingPanelText(network.getNetworkName(), 10, 9, w - 20, dimensionalflux.client.gui.DfStyle.TEXT));
                    panel.add(steelframe.api.widget.Button.text(net.minecraft.network.chat.CommonComponents.GUI_CANCEL,
                            () -> screen.closeWindow("delete_network")).size(66, 12), center - 70, 26);
                    panel.add(steelframe.api.widget.Button.text(net.minecraft.network.chat.CommonComponents.GUI_YES, () -> {
                        dimensionalflux.register.ClientMessages.deleteNetwork(screen.token(), network, code);
                        screen.closeWindow("delete_network");
                    }).size(66, 12), center + 4, 26);
                });
    }

    /** Requests whose refusals are displayed by their own windows. */
    static boolean answersInScreen(int key, int code) {
        return key == DimensionalConstants.REQUEST_EDIT_MEMBER || key == DimensionalConstants.REQUEST_MEMBER_CHARGING
                || key == DimensionalConstants.REQUEST_TEAM_SHARING
                || key == DimensionalConstants.REQUEST_TILE_NETWORK && code == DimensionalConstants.RESPONSE_HAS_CONTROLLER;
    }
}
