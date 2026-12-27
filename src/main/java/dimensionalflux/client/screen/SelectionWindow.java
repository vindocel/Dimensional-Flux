package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalDataComponents;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.client.ClientCache;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.client.gui.ResponseNotice;

import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.data.DimensionalDeviceConfigComponent;
import dimensionalflux.common.item.ItemDimensionalConfigurator;
import dimensionalflux.register.ClientMessages;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import steelframe.api.bind.Bind;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;
import steelframe.api.widget.Field;
import steelframe.api.widget.PagedList;

/**
 * Network Selection: every network the client knows, each in its own color, with the linked one marked. A click links
 * the device (or the configurator) to a network, asking for its password when needed; a right click makes it the
 * backup of a device that can have one. Row actions, armed by holding Shift, edit or delete a network without changing
 * the link; the button in the header unlinks.
 */
final class SelectionWindow {

    private static final int W = 208, H = 181, LIST_X = 12, LIST_W = 184, LIST_Y = 50, ROW_H = 21, ACTION = 14;
    private static final int BACKUP_EXTRA = 4, NOTICE_Y = 174;

    private final DeviceScreen screen;
    private final ResponseNotice notice = new ResponseNotice();
    private ListSort sort = ListSort.ID;
    /** The network a link was asked for, until the server answers. */
    @Nullable
    private DimensionalNetwork selected;
    private int revision;

    private SelectionWindow(DeviceScreen screen) {
        this.screen = screen;
        screen.onResponse(DimensionalConstants.REQUEST_TILE_NETWORK, this::onLinkAnswer);
        screen.onResponse(DimensionalConstants.REQUEST_DELETE_NETWORK, code -> revision++);
        screen.onResponse(DimensionalConstants.REQUEST_UPDATE_NETWORK, code -> revision++);
    }

    static Window create(DeviceScreen screen) {
        SelectionWindow window = new SelectionWindow(screen);
        return Window.of("selection", Component.literal(EnumNavigationTab.TAB_SELECTION.getTranslatedName()), W, H)
                .opensAtTop(DeviceScreen.TAB_WINDOW_TOP)
                .content(window::content)
                .sizeWhen((w, h) -> window.empty() ? Prompt.size(EnumNavigationTab.TAB_CREATE)
                        : new Window.Size(W, window.notice.text() == null ? H
                        : NOTICE_Y + window.notice.height(net.minecraft.client.Minecraft.getInstance().font, LIST_W) + 6 - 4))
                .refreshWhen(() -> window.empty())
                .pinnable();
    }

    private boolean empty() {
        return ClientCache.getAllNetworks().isEmpty();
    }

    private List<DimensionalNetwork> rows() {
        List<DimensionalNetwork> rows = new ArrayList<>(ClientCache.getAllNetworks());
        rows.sort(sort == ListSort.NAME ? Comparator.comparing(DimensionalNetwork::getNetworkName)
                : Comparator.comparingInt(DimensionalNetwork::getNetworkID));
        return rows;
    }

    private void content(Panel panel) {
        if (empty()) {
            Prompt.build(screen, panel, DimensionalTranslate.ERROR_NO_NETWORK, EnumNavigationTab.TAB_CREATE);
            return;
        }
        panel.paint(c -> {
            var network = screen.network();
            c.glass(LIST_X, 6, LIST_W, 19);
            c.fill(LIST_X + 3, 9, LIST_X + 6, 22, 0xFF000000 | network.getNetworkColor());
            c.scrollingText(network.isValid() ? network.getNetworkName() : DimensionalTranslate.ERROR_NO_SELECTED.get(),
                    LIST_X + 12, 12, LIST_W - 38, c.theme().accent().displayText());
            c.scrollingPanelText(DimensionalTranslate.TOTAL.get() + ": " + ClientCache.getAllNetworks().size(), LIST_X, 34, 78, DfStyle.TEXT);
            int y = NOTICE_Y;
            for (String line : notice.lines(c.font(), LIST_W)) {
                c.panelText(line, LIST_X + Math.max(0, (LIST_W - c.font().width(line)) / 2), y, 0xFFA82020);
                y += ResponseNotice.LINE;
            }
        });
        panel.add(new IconLink(DfStyle.Icon.DISCONNECT.icon, DimensionalTranslate.BATCH_DISCONNECT_BUTTON.getComponent(), () -> {
                    notice.clear();
                    screen.setConnectedNetwork(DimensionalNetwork.INVALID, "");
                }).disabledWhen(() -> !screen.network().isValid(), DimensionalTranslate.ERROR_NO_SELECTED.getComponent()),
                178, 11);
        panel.add(Button.text(() -> Component.literal(DimensionalTranslate.SORT_BY.get() + ": " + sort.getTranslatedName()),
                        () -> sort = sort.next()).onRightClick(() -> sort = sort.previous()).size(102, 17), 94, 29);
        panel.reuse("networks", () -> PagedList.of(this::rows, ROW_H).rowGap(1).compactPages()
                .rowColor(DimensionalNetwork::getNetworkColor)
                .extraHeight(network -> isBackup(network) ? BACKUP_EXTRA : 0)
                .rows(this::paintRow)
                .rowTooltip(this::tooltip)
                .rowButtons(this::actions)
                .onClick(this::link)
                .onRightClick(this::toggleBackup)
                .size(LIST_W, 125), LIST_X, LIST_Y);
    }

    // ---- rows ----

    private void paintRow(Canvas c, DimensionalNetwork network, int x, int y, int width, int height, boolean hovered) {
        // an opaque stripe keeps dark colors and small differences visible beside the faint row background
        c.fill(x + 1, y + 1, x + 3, y + height - 1, 0xFF000000 | (network.getNetworkColor() & 0xFFFFFF));
        boolean canDelete = network.getPlayerAccess(screen.player()).canDelete();
        int textWidth = width - 26 - (canDelete ? 20 : 0) - (canEdit(network) ? 20 : 0);
        boolean backup = isBackup(network);
        c.scrollingPanelText(network.getNetworkName(), x + 19, y + (backup ? 2 : 3), textWidth, DfStyle.TEXT);
        if (backup) {
            var device = backupDevice();
            var primary = ClientCache.getNetwork(device.getPrimaryNetworkID());
            int primaryColor = primary.isValid() ? primary.getNetworkColor() : 0x798488;
            boolean active = device.isOnBackup();
            String status = !active ? DimensionalTranslate.BACKUP.get()
                    : Component.translatable(device.getBackupState() == TileDimensionalDevice.BACKUP_ONLY
                    ? "gui.dimensionalflux.network.backup.in_use" : "gui.dimensionalflux.network.backup.helping").getString();
            int labelWidth = Math.min(c.font().width(status), Math.max(1, textWidth - 24));
            int iconX = x + 19 + labelWidth + 3;
            c.scrollingPanelText(status, x + 19, y + 11, labelWidth, active ? 0xFFFFD966 : DfStyle.TEXT);
            c.icon(DfStyle.Icon.BACKUP_LINK.icon, iconX, y + 12,
                    c.theme().readable(DfStyle.mixNetworkColors(network.getNetworkColor(), primaryColor)));
            c.scrollingPanelText(primary.isValid() ? primary.getNetworkName() : DimensionalTranslate.ERROR_NO_SELECTED.get(),
                    iconX + 9, y + 11, textWidth - labelWidth - 12, 0xFF000000 | c.theme().ink(primaryColor));
            int left = x + 5, right = x + width - 4, middle = (left + right) / 2;
            c.fill(left, y + height - 4, middle, y + height - 2, 0xFF000000 | network.getNetworkColor());
            c.fill(middle, y + height - 4, right, y + height - 2, 0xFF000000 | primaryColor);
        } else {
            String details = network.getSecurityLevel().getName() + " · " + network.getPlayerAccess(screen.player()).getName();
            c.scrollingPanelText(details, x + 19, y + 12, textWidth, DfStyle.TEXT);
        }
        // the lock keeps each network's hue with enough contrast against either panel
        c.icon((network.getSecurityLevel() == SecurityLevel.PUBLIC ? DfStyle.Icon.LOCK_OPEN : DfStyle.Icon.LOCK).icon,
                x + 6, y + (height - 8) / 2, 0xFF000000 | c.theme().ink(network.getNetworkColor()));
        if (screen.network() == network) {
            // the linked network: side bars in a darker shade of its own color
            int marker = 0xFF000000 | ((network.getNetworkColor() & 0xFEFEFE) >>> 1);
            c.fill(x - 3, y, x - 1, y + height, marker);
            c.fill(x + width + 1, y, x + width + 3, y + height, marker);
        }
    }

    /** Edit and delete, armed by holding Shift: an unarmed click never links the device or changes its backup. */
    private List<Button> actions(DimensionalNetwork network) {
        List<Button> buttons = new ArrayList<>();
        int height = ROW_H + (isBackup(network) ? BACKUP_EXTRA : 0), y = (height - ACTION) / 2;
        int deleteX = LIST_W - ACTION - 4;
        boolean canDelete = network.getPlayerAccess(screen.player()).canDelete();
        if (canEdit(network)) {
            buttons.add(Button.icon(DfStyle.Icon.EDIT.icon, () -> screen.openNetworkEditor(network)).whileShiftHeld()
                    .tooltip(DimensionalTranslate.EDIT_NETWORK.makeComponent(), Component.literal(network.getNetworkName()),
                            DimensionalTranslate.HOLD_SHIFT_EDIT.makeComponent().withStyle(ChatFormatting.GRAY))
                    .size(ACTION, ACTION).at(canDelete ? deleteX - ACTION - 4 : deleteX, y));
        }
        if (canDelete) {
            buttons.add(Button.icon(DfStyle.Icon.TRASH.icon, () -> screen.requestNetworkDeletion(network)).whileShiftHeld()
                    .iconColor(0xFFFF5555)
                    .tooltip(DimensionalTranslate.DELETE_NETWORK.makeComponent().withStyle(ChatFormatting.RED),
                            Component.literal(network.getNetworkName()),
                            DimensionalTranslate.HOLD_SHIFT_DELETE.makeComponent().withStyle(ChatFormatting.GRAY))
                    .size(ACTION, ACTION).at(deleteX, y));
        }
        return buttons;
    }

    private List<Component> tooltip(DimensionalNetwork network) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("ID: " + network.getNetworkID()));
        lines.add(DimensionalTranslate.NETWORK_NAME.makeComponent().append(": " + ChatFormatting.AQUA + network.getNetworkName()));
        lines.add(DimensionalTranslate.NETWORK_SECURITY.makeComponent()
                .append(": " + ChatFormatting.GOLD + network.getSecurityLevel().getName()));
        AccessLevel access = network.getPlayerAccess(screen.player());
        if (access != AccessLevel.BLOCKED) {
            lines.add(DimensionalTranslate.ACCESS.makeComponent().append(": " + access.getFormattedName()));
        }
        if (WirelessType.ENABLE_WIRELESS.isActivated(network.getControllerWirelessMode())) {
            lines.add(DimensionalTranslate.EFFECTIVE_WIRELESS_NETWORK.makeComponent().withStyle(ChatFormatting.YELLOW));
        }
        var device = backupDevice();
        if (device != null) {
            if (isBackup(network)) {
                var primary = ClientCache.getNetwork(device.getPrimaryNetworkID());
                lines.add(Component.translatable("gui.dimensionalflux.network.backup.primary",
                        primary.isValid() ? primary.getNetworkName() : DimensionalTranslate.ERROR_NO_SELECTED.get()));
                lines.add(Component.translatable(!device.isOnBackup() ? "gui.dimensionalflux.network.backup.standby"
                        : device.getBackupState() == TileDimensionalDevice.BACKUP_ONLY
                        ? "gui.dimensionalflux.network.backup.running" : "gui.dimensionalflux.network.backup.helping_tip")
                        .withStyle(ChatFormatting.GOLD));
            }
            lines.add((device.getBackupNetworkID() == network.getNetworkID() ? DimensionalTranslate.BACKUP_CLEAR
                    : DimensionalTranslate.BACKUP_SET).makeComponent().withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    // ---- actions ----

    private void link(DimensionalNetwork network) {
        notice.clear();
        selected = network;
        screen.setConnectedNetwork(network, ClientCache.getRecentPassword(network.getNetworkID()));
    }

    /** A right click makes the network the backup, or clears it when it already is. */
    private void toggleBackup(DimensionalNetwork network) {
        var device = backupDevice();
        if (device == null) return;
        int backup = device.getBackupNetworkID() == network.getNetworkID() ? DimensionalConstants.INVALID_NETWORK_ID
                : network.getNetworkID();
        var tag = new CompoundTag();
        tag.putInt(DimensionalConstants.BACKUP_NETWORK, backup);
        ClientMessages.editTile(screen.token(), device, tag);
    }

    private void onLinkAnswer(int code) {
        if (code == DimensionalConstants.RESPONSE_REQUIRE_PASSWORD && selected != null) {
            screen.openWindow(passwordWindow(selected));
        } else if (code == DimensionalConstants.RESPONSE_SUCCESS) {
            notice.clear();
            if (selected != null && screen.menu().mProvider instanceof ItemDimensionalConfigurator.Provider wand) {
                // the configurator shows the stored network at once
                var config = wand.stack().getOrDefault(DimensionalDataComponents.DIMENSIONAL_CONFIG, DimensionalDeviceConfigComponent.EMPTY);
                wand.stack().set(DimensionalDataComponents.DIMENSIONAL_CONFIG, config.withNetwork(selected.getNetworkID()));
            }
            if (selected != null && password != null) ClientCache.updateRecentPassword(selected.getNetworkID(), password);
            screen.closeWindow("network_password");
            selected = null;
            password = null;
        } else if (code == DimensionalConstants.RESPONSE_HAS_CONTROLLER) {
            screen.closeWindow("network_password");
            selected = null;
            password = null;
            notice.show(code);
        } else {
            password = null;
        }
    }

    @Nullable
    private String password;

    /** Asks for the password of the network the player chose. */
    private Window passwordWindow(DimensionalNetwork network) {
        Bind<String> typed = Bind.holder("");
        // the mod's own password window: the panel's size, no title, opened over the panel
        return Window.of("network_password", Component.empty(), DfStyle.PANEL_W, DfStyle.PANEL_H - 16)
                .opensAt(0, DeviceScreen.POPUP_TOP)
                .content(panel -> {
                    panel.paint(c -> c.centeredPanelText(DimensionalTranslate.CONNECTING_TO.format(network.getNetworkName()),
                            10, 30, DfStyle.PANEL_W - 20, 0xFF404040));
                    panel.add(Field.text(typed).masked().label(Component.literal(DimensionalTranslate.NETWORK_PASSWORD.get() + ": "))
                            .maxLength(DimensionalNetwork.MAX_PASSWORD_LENGTH).size(120, 12), (DfStyle.PANEL_W - 120) / 2, 46);
                    int center = DfStyle.PANEL_W / 2;
                    panel.add(Button.text(DimensionalTranslate.CANCEL.getComponent(), () -> screen.closeWindow("network_password"))
                            .size(48, 12), center - 12 - 48, 68);
                    panel.add(Button.text(DimensionalTranslate.CONNECT.getComponent(), () -> {
                                password = typed.get();
                                screen.setConnectedNetwork(network, typed.get());
                            }).disabledWhen(() -> typed.get().isEmpty(), DimensionalTranslate.NETWORK_PASSWORD.getComponent())
                            .size(48, 12), center + 12, 68);
                });
    }

    // ---- helpers ----

    /** The device of this screen when it may fall back to a backup network, or null. */
    @Nullable
    private TileDimensionalDevice backupDevice() {
        return screen.device() instanceof TileDimensionalDevice device && device.usesBackup() ? device : null;
    }

    private boolean isBackup(DimensionalNetwork network) {
        var device = backupDevice();
        return device != null && device.getBackupNetworkID() == network.getNetworkID();
    }

    private boolean canEdit(DimensionalNetwork network) {
        return network.getNetworkID() != screen.menu().mProvider.getNetworkID()
                && network.getPlayerAccess(screen.player()).canEdit();
    }
}
