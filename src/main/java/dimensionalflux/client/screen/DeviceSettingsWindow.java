package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.ClientCache;
import dimensionalflux.client.DeviceSettings;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.register.ClientMessages;
import net.minecraft.nbt.CompoundTag;
import steelframe.api.bind.Bind;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.style.Style;
import steelframe.api.widget.Toggle;
import steelframe.api.widget.Widget;
import steelframe.api.widget.WidgetState;

/**
 * The settings window of a device: the look of the screens (light or dark) and the particles of the device, kept on
 * this computer only, with Apply to all devices; Hide Block, the device's own and shared with every player; on a
 * Dimensional Controller, the deficit alerts of its linked network.
 */
final class DeviceSettingsWindow {

    private static final int W = 200, LABEL_X = 10;
    private static final int SCREEN_ROW = 6, THEME_ROW = 18, PARTICLES_ROW = 54, APPLY_ROW = 74, DIVIDER = 94, HIDE_ROW = 106;
    private static final int THEME_W = 88, THEME_H = 22;
    private static final int LIGHT_SWATCH = 0xFFC6C6C6, DARK_SWATCH = 0xFF3F3F3F;

    private DeviceSettingsWindow() {
    }

    static Window create(DeviceScreen screen, TileDimensionalDevice device) {
        boolean controller = device.getDeviceType().isController();
        int height = device.canHide() || controller ? 134 : DIVIDER;
        return Window.of("device_settings", DimensionalTranslate.DEVICE_SETTINGS.getComponent(), W, height)
                .opensAtTop(4)
                .content(panel -> content(screen, device, controller, panel));
    }

    private static void content(DeviceScreen screen, TileDimensionalDevice device, boolean controller, Panel panel) {
        var pos = device.getBlockPos();
        int switchX = W - 10 - DfStyle.SWITCH_WIDTH, labelW = switchX - LABEL_X - 4;
        panel.paint(c -> {
            c.scrollingPanelText(DimensionalTranslate.SETTINGS_SCREEN.get(), LABEL_X, SCREEN_ROW, W - 20, DfStyle.TEXT);
            if (device.canHide() || controller) {
                c.fillChrome(LABEL_X, DIVIDER, W - 10, DIVIDER + 1, 0xFF8B8B8B);
            }
        });
        for (int i = 0; i < 2; i++) {
            panel.add(new ThemeChoice(device, i == 1).size(THEME_W, THEME_H), LABEL_X + i * (THEME_W + 4), THEME_ROW);
        }
        row(panel, DimensionalTranslate.SETTINGS_PARTICLES, DimensionalTranslate.SETTINGS_PARTICLES_HELP, PARTICLES_ROW, labelW,
                Bind.of(() -> DeviceSettings.particles(pos), on -> DeviceSettings.setParticles(pos, on)), switchX);
        row(panel, DimensionalTranslate.SETTINGS_APPLY_ALL, DimensionalTranslate.SETTINGS_APPLY_ALL_HELP, APPLY_ROW, labelW,
                Bind.of(DeviceSettings::applyToAll, on -> DeviceSettings.setApplyToAll(pos, on)), switchX);
        if (device.canHide()) {
            row(panel, DimensionalTranslate.SETTINGS_HIDE, DimensionalTranslate.SETTINGS_HIDE_HELP, HIDE_ROW, labelW,
                    Bind.of(device::isHidden, on -> {
                        CompoundTag tag = new CompoundTag();
                        tag.putBoolean(TileDimensionalDevice.HIDDEN_KEY, on);
                        ClientMessages.editTile(screen.token(), device, tag);
                    }), switchX);
            panel.paint(c -> c.scrollingPanelText(DimensionalTranslate.SETTINGS_HIDE_NOTE.get(), LABEL_X, HIDE_ROW + 13, W - 20, DfStyle.TEXT_MUTED));
        }
        if (controller) {
            // the deficit alerts of the linked network, shared with its members
            Toggle alerts = row(panel, DimensionalTranslate.NETWORK_ALERTS, DimensionalTranslate.NETWORK_ALERTS_HELP, HIDE_ROW, labelW,
                    Bind.of(() -> network(device).isAlertsEnabled(),
                            on -> ClientMessages.networkAlerts(screen.token(), network(device), on)), switchX);
            alerts.disabledWhen(() -> !network(device).isValid(), DimensionalTranslate.HUD_NO_NETWORK.getComponent());
            panel.paint(c -> c.scrollingPanelText((network(device).isValid() ? DimensionalTranslate.SETTINGS_ALERTS_NOTE
                    : DimensionalTranslate.HUD_NO_NETWORK).get(), LABEL_X, HIDE_ROW + 13, W - 20, DfStyle.TEXT_MUTED));
        }
    }

    private static DimensionalNetwork network(TileDimensionalDevice device) {
        return ClientCache.getNetwork(device.getNetworkID());
    }

    private static Toggle row(Panel panel, DimensionalTranslate label, DimensionalTranslate help, int y, int labelW,
                              Bind<Boolean> value, int switchX) {
        panel.add(new RowLabel(label::get, () -> DfStyle.TEXT, labelW, W - 20, 16).help(help::getComponent), LABEL_X, y - 4);
        return panel.add(Toggle.of(value), switchX, y - 3);
    }

    /** Light or Dark: a button with a framed swatch of that look, a check mark on the chosen one, and its name. */
    private static final class ThemeChoice extends Widget<ThemeChoice> {
        private final TileDimensionalDevice device;
        private final boolean dark;

        ThemeChoice(TileDimensionalDevice device, boolean dark) {
            super(THEME_W, THEME_H);
            this.device = device;
            this.dark = dark;
        }

        @Override
        protected void paint(Canvas c, Style style, WidgetState state, int mouseX, int mouseY) {
            boolean selected = DeviceSettings.dark(device.getBlockPos()) == dark;
            WidgetState shown = state.withActive(selected);
            style.button(c, x, y, width, height, shown);
            int by = y + style.pressOffset(shown);
            c.fill(x + 3, by + 3, x + 19, by + 19, 0xFF1A1A1A);
            c.fill(x + 4, by + 4, x + 18, by + 18, dark ? DARK_SWATCH : LIGHT_SWATCH);
            if (selected) checkMark(c, x + 7, by + 7, dark ? 0xFFFFFFFF : 0xFF2E8B47);
            String label = (dark ? DimensionalTranslate.SETTINGS_DARK : DimensionalTranslate.SETTINGS_LIGHT).get();
            c.scrollingText(label, x + 23, by + 7, width - 27, 0xFFFFFFFF);
        }

        @Override
        protected boolean onActivate() {
            DeviceSettings.setDark(device.getBlockPos(), dark);
            return true;
        }

        @Override
        protected boolean onPress(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (event.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
            DfStyle.playClick();
            return onActivate();
        }

        /** A pixel check mark, 8 x 7. */
        private static void checkMark(Canvas c, int x, int y, int color) {
            int[][] pixels = {{7, 0}, {6, 1}, {7, 1}, {5, 2}, {6, 2}, {0, 3}, {4, 3}, {5, 3}, {0, 4}, {1, 4}, {3, 4}, {4, 4},
                    {1, 5}, {2, 5}, {3, 5}, {2, 6}};
            for (int[] p : pixels) c.pixel(x + p[0], y + p[1], color);
        }
    }
}
