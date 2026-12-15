package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import dimensionalflux.register.ClientMessages;
import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import steelframe.api.bind.Bind;
import steelframe.api.icon.Icon;
import steelframe.api.icon.Icons;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.style.Style;
import steelframe.api.widget.Button;
import steelframe.api.widget.Field;
import steelframe.api.widget.Toggle;
import steelframe.api.widget.Widget;
import steelframe.api.widget.WidgetState;

/**
 * Charge Items (wireless charging) of a Dimensional Controller or Tesla Broadcaster: the slot groups to charge (Curios,
 * armor, both hands, hot bar), team or visitor charging, the FE/t limit with its unlimited button, and Apply. A player
 * who may not configure it sees only that the function is not theirs.
 */
final class WirelessWindow {

    private static final int W = DfStyle.PANEL_W, H = DfStyle.PANEL_H - 2, SHARE_ROW = 18, DENIED_H = 56 - 2;

    private final DeviceScreen screen;
    private int mode;
    private long draftLimit = Long.MAX_VALUE;
    private boolean unlimited, dirty, loading;
    private final Bind<String> limitText = Bind.holder("");
    private int pendingTicks, modeNetworkID;
    private @Nullable Object teamScope;
    /** The hand slots switch together: hovering one lights both. */
    private final java.util.List<SlotGroup> hands = new java.util.ArrayList<>();

    private WirelessWindow(DeviceScreen screen) {
        this.screen = screen;
        screen.whileOpen("wireless", 1, this::tick);
        screen.onResponse(DimensionalConstants.REQUEST_WIRELESS, code -> {
            if (code != DimensionalConstants.RESPONSE_SUCCESS) {
                pendingTicks = 0;
                dirty = true;
            }
        });
    }

    static Window create(DeviceScreen screen) {
        WirelessWindow window = new WirelessWindow(screen);
        return Window.of("wireless", Component.literal(EnumNavigationTab.TAB_WIRELESS.getTranslatedName()), W, H)
                .opensAtTop(DeviceScreen.TAB_WINDOW_TOP)
                .content(window::content)
                .sizeWhen((w, h) -> !window.network().isValid() ? Prompt.size(EnumNavigationTab.TAB_SELECTION)
                        : new Window.Size(W, window.denied() ? DENIED_H : H + (window.showsShare() ? SHARE_ROW : 0)))
                .refreshWhen(() -> window.network().isValid() + "/" + window.denied() + "/" + window.showsShare());
    }

    private DimensionalNetwork network() {
        return screen.network();
    }

    private boolean denied() {
        return network().isValid() && !network().getPlayerAccess(screen.player()).canEdit();
    }

    private boolean isTesla() {
        return screen.device() instanceof TileTeslaBroadcaster;
    }

    private boolean isController() {
        return screen.device() instanceof TileDimensionalDevice device && device.getDeviceType().isController();
    }

    private boolean showsShare() {
        return network().isValid() && (isTesla() || isController() && network().isSharingWithTeam());
    }

    private boolean canEdit() {
        return network().isValid() && network().getPlayerAccess(screen.player()).canEdit() && pendingTicks == 0;
    }

    private @Nullable Object currentTeamScope() {
        return network().getSharedTeam() != null ? network().getSharedTeam() : network().getScoreboardTeam();
    }

    private int savedMode() {
        return screen.device() instanceof TileTeslaBroadcaster tesla ? tesla.getWirelessMode() : network().getControllerWirelessMode();
    }

    private long savedLimit() {
        return screen.device() instanceof TileTeslaBroadcaster tesla ? tesla.getWirelessLimit() : network().getControllerWirelessLimit();
    }

    private void loadSaved() {
        loading = true;
        modeNetworkID = network().getNetworkID();
        teamScope = currentTeamScope();
        mode = savedMode();
        draftLimit = savedLimit();
        unlimited = draftLimit == Long.MAX_VALUE;
        limitText.set(unlimited ? "" : Long.toString(draftLimit));
        loading = false;
    }

    private long limitValue() {
        if (unlimited) return Long.MAX_VALUE;
        try {
            return Math.max(0, Long.parseLong(limitText.get()));
        } catch (NumberFormatException e) {
            return limitText.get().isEmpty() ? 0 : -1;
        }
    }

    private void tick() {
        if (!network().isValid() || denied()) return;
        if (modeNetworkID != network().getNetworkID()) {
            pendingTicks = 0;
            dirty = false;
        }
        if (pendingTicks > 0 && (savedMode() == mode && savedLimit() == draftLimit || --pendingTicks == 0)) pendingTicks = 0;
        if (!dirty && pendingTicks == 0) loadSaved();
        Object scope = currentTeamScope();
        boolean canShare = isTesla() || isController() && network().getPlayerAccess(screen.player()).canEdit();
        if (!isTesla() && (!Objects.equals(teamScope, scope) || !canShare)) {
            mode = WirelessType.withSharing(mode, WirelessType.isSharing(savedMode()));
        }
        teamScope = scope;
        long limit = limitValue();
        if (limit >= 0) draftLimit = limit;
    }

    private boolean canApply() {
        long limit = limitValue();
        return canEdit() && limit >= 0 && (WirelessType.fromSelection(mode) != savedMode() || limit != savedLimit());
    }

    // ---- layout ----

    private void content(Panel panel) {
        if (!network().isValid()) {
            Prompt.build(screen, panel, DimensionalTranslate.ERROR_NO_SELECTED, EnumNavigationTab.TAB_SELECTION);
            return;
        }
        if (denied()) {
            // a User sees nothing of the settings, only that the function is not theirs
            panel.paint(c -> {
                var lines = c.font().split(DimensionalTranslate.NO_PERMISSION.makeComponent(), 148);
                int lineHeight = c.font().lineHeight + 1;
                int y = (DENIED_H + 2 - lines.size() * lineHeight) / 2 - 3;
                for (var line : lines) {
                    c.text(line, (W - c.font().width(line)) / 2, y, c.theme().readable(DfStyle.TEXT));
                    y += lineHeight;
                }
            });
            return;
        }
        if (!dirty && pendingTicks == 0) loadSaved();
        hands.clear();
        int share = showsShare() ? SHARE_ROW : 0;
        panel.paint(c -> {
            c.slot(12, 4, 148, 12);
            c.fill(13, 5, 17, 15, 0xFF000000 | network().getNetworkColor());
            c.scrollingPanelText(network().getNetworkName(), 20, 6, 136, DfStyle.TEXT);
            var scope = isTesla() ? DimensionalTranslate.WIRELESS_LOCAL : DimensionalTranslate.WIRELESS_GLOBAL;
            c.scrollingPanelText(scope.get(), 12, 21 + share, 148, c.theme().headingColor());
            String heading = Component.translatable(isTesla() ? "gui.dimensionalflux.wireless.limit_heading"
                    : "gui.dimensionalflux.wireless.per_player_limit").getString();
            c.scrollingText(heading, 13, 109 + share + 4, 146, c.theme().headingColor());
            c.fill(12, 109 + share + 13, 160, 109 + share + 14, (c.theme().headingColor() & 0xFFFFFF) | 0x80000000);
        });
        if (showsShare()) {
            String label = isTesla() ? "gui.dimensionalflux.wireless.share_visitors" : "gui.dimensionalflux.wireless.share_team";
            int switchX = 160 - DfStyle.SWITCH_WIDTH;
            panel.add(new RowLabel(() -> Component.translatable(label).getString(), () -> DfStyle.TEXT, switchX - 16, switchX - 12, 16), 12, 17);
            panel.add(Toggle.of(Bind.of(() -> WirelessType.isSharing(mode), on -> {
                        mode = WirelessType.withSharing(mode, on);
                        dirty = true;
                    })).tooltip(Component.translatable(isTesla() ? "gui.dimensionalflux.wireless.share_visitors_hint"
                            : "gui.dimensionalflux.wireless.share_team_hint"))
                    .disabledWhen(() -> !canEdit() || !(isTesla() || isController()), Component.empty()), switchX, 19);
        }
        panel.add(new SlotGroup(WirelessType.CURIOS).size(16, 52), 30, 33 + share);
        panel.add(new SlotGroup(WirelessType.ARMOR).size(16, 52), 78, 33 + share);
        panel.add(new SlotGroup(WirelessType.MAIN_HAND).size(16, 16), 60, 69 + share);
        panel.add(new SlotGroup(WirelessType.OFF_HAND).size(16, 16), 96, 69 + share);
        panel.add(new SlotGroup(WirelessType.HOT_BAR).size(112, 16), 30, 87 + share);
        panel.reuse("limit", () -> Field.text(Bind.of(limitText::get, text -> {
                    limitText.set(text);
                    if (!loading) dirty = true;
                })).digits().maxLength(19).label(Component.literal("FE/t: "))
                .placeholder(DimensionalTranslate.UNLIMITED.getComponent())
                .disabledWhen(() -> unlimited || !canEdit(), DimensionalTranslate.UNLIMITED.getComponent()).size(128, 16), 12, 125 + share);
        panel.add(Button.icon(DfStyle.Icon.INFINITY.icon, () -> {
                    unlimited = !unlimited;
                    loading = true;
                    limitText.set(unlimited ? "" : "2000");
                    loading = false;
                    dirty = true;
                }).activeWhen(() -> unlimited)
                .tooltip(() -> List.of(Component.translatable(unlimited ? "gui.dimensionalflux.wireless.set_limited"
                        : "gui.dimensionalflux.wireless.set_unlimited")))
                .disabledWhen(() -> !canEdit(), Component.empty()).size(16, 16), 144, 125 + share);
        panel.add(Button.text(DimensionalTranslate.APPLY.getComponent(), () -> {
            mode = WirelessType.fromSelection(mode);
            draftLimit = limitValue();
            ClientMessages.wirelessMode(screen.token(), mode, network().getNetworkID(), draftLimit);
            pendingTicks = 100;
            dirty = false;
        }).disabledWhen(() -> !canApply(), Component.empty()).size(84, 16), 44, 147 + share);
    }

    /**
     * A group of inventory slots that switches as one: a column (Curios, armor with their outlines), a row (hot bar) or a
     * hand; both hands switch together and hovering one lights both.
     */
    private final class SlotGroup extends Widget<SlotGroup> {
        private final WirelessType type;

        SlotGroup(WirelessType type) {
            super(16, 16);
            this.type = type;
            if (type == WirelessType.MAIN_HAND || type == WirelessType.OFF_HAND) hands.add(this);
            tooltip(Component.literal(type.getTranslatedName()));
            disabledWhen(() -> !canEdit(), Component.literal(type.getTranslatedName()));
        }

        private boolean hand() {
            return type == WirelessType.MAIN_HAND || type == WirelessType.OFF_HAND;
        }

        @Override
        protected void paint(Canvas c, Style style, WidgetState state, int mouseX, int mouseY) {
            boolean lit = state.hovered() || hand() && hands.stream().anyMatch(other -> other.contains(mouseX, mouseY));
            boolean active = type.isActivated(mode);
            style.button(c, x, y, width, height, new WidgetState(lit, state.pressed(), active, false, false));
            int slots = type == WirelessType.HOT_BAR ? 9 : type == WirelessType.ARMOR || type == WirelessType.CURIOS ? 4 : 1;
            boolean column = height > width;
            int columns = column ? 1 : Math.min(slots, 9);
            int rows = column ? slots : (slots + columns - 1) / columns;
            int cell = Math.min((width - 4) / columns, (height - 4) / rows);
            int startX = x + (width - columns * cell) / 2, startY = y + (height - rows * cell) / 2;
            for (int row = 0; row < rows; row++) {
                for (int col = 0; col < columns; col++) {
                    int sx = startX + col * cell, sy = startY + row * cell;
                    c.slot(sx, sy, cell - 1, cell - 1);
                    if (active) c.fill(sx + 1, sy + 1, sx + cell - 2, sy + cell - 2, 0x60000000 | (network().getNetworkColor() & 0xFFFFFF));
                    Icon icon = outline(row * columns + col);
                    if (icon != null) drawOutline(c, icon, sx + 1, sy + 1, cell - 3);
                }
            }
        }

        private @Nullable Icon outline(int index) {
            return switch (type) {
                case ARMOR -> switch (index) {
                    case 0 -> Icons.SLOT_HELMET;
                    case 1 -> Icons.SLOT_CHESTPLATE;
                    case 2 -> Icons.SLOT_LEGGINGS;
                    case 3 -> Icons.SLOT_BOOTS;
                    default -> null;
                };
                case OFF_HAND -> Icons.SLOT_SHIELD;
                default -> null;
            };
        }

        /** The outline at half size, centered in the slot, darkened with the screen in the dark look. */
        private void drawOutline(Canvas c, Icon icon, int x, int y, int side) {
            float scale = Math.min(0.5f, Math.min(side / (float) icon.width(), side / (float) icon.height()));
            var pose = c.graphics().pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(scale, scale);
            int ox = Math.round((side / scale - icon.width()) / 2f), oy = Math.round((side / scale - icon.height()) / 2f);
            c.icon(icon, ox, oy, c.theme().chrome(0xFFFFFFFF));
            pose.popMatrix();
        }

        @Override
        protected boolean onPress(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (event.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
            DfStyle.playClick();
            return onActivate();
        }

        @Override
        protected boolean onActivate() {
            int mask = hand() ? 1 << WirelessType.MAIN_HAND.ordinal() | 1 << WirelessType.OFF_HAND.ordinal() : 1 << type.ordinal();
            mode = (mode & mask) == 0 ? mode | mask : mode & ~mask;
            dirty = true;
            return true;
        }
    }
}
