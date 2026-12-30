package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.device.DimensionalDeviceType;
import dimensionalflux.client.gui.DfStyle;

import dimensionalflux.client.render.BlockHighlighter;
import dimensionalflux.client.render.TeslaViewportCache;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import dimensionalflux.common.integration.MultiblockCompat;
import dimensionalflux.common.util.EnergyFormat;
import dimensionalflux.common.util.NetworkNames;
import dimensionalflux.register.ClientMessages;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import steelframe.api.bind.Bind;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;
import steelframe.api.widget.Toggle;

/**
 * The machines inside a Tesla Broadcaster's area that take energy in, drawn like the connections list: a stripe in the
 * broadcaster color, the machine, its name and the energy it receives, a button that lights it up in the world and one
 * that opens its edit window; above them Share equally and the display order. A machine with a Receiver or
 * switched off is outlined with a padlock: yellow when only its Receiver feeds it, green with the padlock open when both
 * do, red when the player switched it off.
 */
final class TeslaTargetsWindow {

    private static final int W = 224, H = 214, X = 12, LIST_W = 200, ROW_H = 23, GRID = 24, ROWS = 5, SMALL = 14, LIST_Y = 80,
            LOCK_ROOM = 10;
    private static final long REFRESH_MS = 2000;

    private final DeviceScreen screen;
    private final TileTeslaBroadcaster tesla;
    private MachineOrder order = MachineOrder.AUTOMATIC;
    private long lastRequest;
    private int scroll;

    private TeslaTargetsWindow(DeviceScreen screen, TileTeslaBroadcaster tesla) {
        this.screen = screen;
        this.tesla = tesla;
        screen.whileOpen("tesla_targets", Integer.MAX_VALUE, this::requestMachines);
    }

    static Window create(DeviceScreen screen, TileTeslaBroadcaster tesla) {
        TeslaTargetsWindow window = new TeslaTargetsWindow(screen, tesla);
        return Window.of("tesla_targets", DimensionalTranslate.TESLA_TARGETS.getComponent(), W, H)
                .opensAtTop(DeviceScreen.TAB_WINDOW_TOP)
                .content(window::content)
                .pinnable();
    }

    private void requestMachines() {
        lastRequest = System.currentTimeMillis();
        ClientMessages.teslaMachines(screen.token(), tesla);
    }

    /** The machines inside the current area, in the chosen display order. */
    private List<TeslaViewportCache.Machine> machines() {
        BlockPos min = tesla.getAreaMin().subtract(tesla.getBlockPos());
        int size = tesla.getAreaSize();
        List<TeslaViewportCache.Machine> inside = new ArrayList<>();
        for (TeslaViewportCache.Machine m : TeslaViewportCache.get(tesla.getBlockPos())) {
            BlockPos o = m.offset();
            if (o.getX() >= min.getX() && o.getX() < min.getX() + size && o.getY() >= min.getY() && o.getY() < min.getY() + size
                    && o.getZ() >= min.getZ() && o.getZ() < min.getZ() + size) {
                inside.add(m);
            }
        }
        Comparator<TeslaViewportCache.Machine> nearest = Comparator.comparingInt(m -> m.offset().distManhattan(BlockPos.ZERO));
        inside.sort(order.comparator(nearest.thenComparing(TeslaViewportCache.Machine::offset), TeslaTargetsWindow::displayName,
                m -> TargetState.of(tesla, m).locked() ? 0 : Math.max(0, m.delivered())));
        return inside;
    }

    private static String displayName(TeslaViewportCache.Machine m) {
        return !m.name().isEmpty() ? m.name() : NetworkNames.withRole(MultiblockCompat.displayName(m.state()), true);
    }

    private BlockPos worldPos(TeslaViewportCache.Machine m) {
        return tesla.getBlockPos().offset(m.offset());
    }

    @javax.annotation.Nullable
    private GlobalPos globalPos(BlockPos pos) {
        return tesla.getLevel() == null ? null : GlobalPos.of(tesla.getLevel().dimension(), pos);
    }

    private void content(Panel panel) {
        panel.paint(c -> {
            if (System.currentTimeMillis() - lastRequest > REFRESH_MS) requestMachines();
            var machines = machines();
            long on = machines.stream().filter(m -> !TargetState.of(tesla, m).locked()).count();
            var network = screen.network();
            c.glass(X, 8, LIST_W, 21);
            c.fill(X + 3, 11, X + 6, 26, 0xFF000000 | network.getNetworkColor());
            c.scrollingText(network.isValid() ? network.getNetworkName() : DimensionalTranslate.ERROR_NO_SELECTED.get(),
                    X + 12, 15, LIST_W - 70, c.theme().accent().displayText());
            c.scrollingText(on + " / " + machines.size(), X + LIST_W - 48, 15, 42, c.theme().accent().displayText());
            c.scrollingPanelText(DimensionalTranslate.TOTAL.get() + ": " + machines.size(), X, 40, 74, DfStyle.TEXT);
            if (machines.isEmpty()) {
                c.centeredPanelText(DimensionalTranslate.TESLA_TARGETS_NONE.get(), X, LIST_Y + 2 * 25, LIST_W, DfStyle.TEXT_MUTED);
            }
        });
        panel.add(new Area(52, 21, (area, c, mx, my) -> {
            if (mx >= 0) {
                long on = machines().stream().filter(m -> !TargetState.of(tesla, m).locked()).count();
                area.tip(List.of(Component.literal(DimensionalTranslate.TESLA_TARGETS_POWERED.get() + ": " + on + " / " + machines().size())));
            }
        }), X + LIST_W - 52, 8);
        panel.add(Button.text(() -> Component.literal(DimensionalTranslate.SORT_BY.get() + ": " + order.label()),
                () -> order = order.cycle(false)).onRightClick(() -> order = order.cycle(true)).size(122, 17), 90, 35);
        panel.add(new RowLabel(DimensionalTranslate.TESLA_SHARE_EQUALLY::get, () -> DfStyle.TEXT, LIST_W - DfStyle.SWITCH_WIDTH - 12,
                LIST_W - DfStyle.SWITCH_WIDTH - 8, 16).help(DimensionalTranslate.TESLA_SHARE_EQUALLY_HELP::getComponent), X, 57);
        panel.add(Toggle.of(Bind.of(tesla::isSharingEqually, on -> {
            var settings = new CompoundTag();
            settings.putBoolean(TileTeslaBroadcaster.SHARE_EQUALLY, on);
            ClientMessages.editTile(screen.token(), tesla, settings);
        })), X + LIST_W - DfStyle.SWITCH_WIDTH - 4, 58);
        // the list as the mod drew it: five rows 24 pixels apart, scrolled a row at a time, with a thin bar
        panel.add(new Area(LIST_W + 6, ROWS * GRID, this::paintList).onScroll((mx, my, amount) -> {
            if (amount == 0) return false;
            scroll -= (int) Math.signum(amount);
            return true;
        }).onClick(this::click), X, LIST_Y);
    }

    private int rowY(int i) {
        return LIST_Y + i * GRID;
    }

    private int editX() {
        return X + LIST_W - SMALL - 4;
    }

    private int highlightX() {
        return editX() - SMALL - 4;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private void paintList(Area area, Canvas c, int mouseX, int mouseY) {
        var g = c.graphics();
        var machines = machines();
        scroll = Math.clamp(scroll, 0, Math.max(0, machines.size() - ROWS));
        boolean dark = c.theme().dark();
        int text = c.theme().readable(DfStyle.TEXT), muted = c.theme().readable(DfStyle.TEXT_MUTED);
        for (int i = 0; i < ROWS && scroll + i < machines.size(); i++) {
            TeslaViewportCache.Machine m = machines.get(scroll + i);
            BlockPos pos = worldPos(m);
            TargetState state = TargetState.of(tesla, m);
            boolean marked = state.marked();
            int ink = marked ? state.inkColor(c.theme()) : muted;
            int x = X, y = rowY(i);
            if ((scroll + i) % 2 == 1) c.fill(x, y, x + LIST_W, y + ROW_H, dark ? 0x14FFFFFF : 0x14000000);
            if (marked) {
                c.fill(x, y, x + LIST_W, y + ROW_H, state.frameColor() & 0x00FFFFFF | 0x28000000);
                c.frame(x, y, LIST_W, ROW_H, state.frameColor());
            }
            c.fill(x + 1, y + 2, x + 3, y + ROW_H - 2, marked ? state.frameColor() : 0xFF000000 | DimensionalDeviceType.BROADCASTER.mColor);
            g.item(new ItemStack(m.state().getBlock().asItem()), x + 5, y + (ROW_H - 16) / 2);
            int by = y + (ROW_H - SMALL) / 2;
            var gp = globalPos(pos);
            action(c, DfStyle.Icon.HIGHLIGHT, highlightX(), by, mouseX, mouseY, gp != null && BlockHighlighter.isHighlighted(gp));
            action(c, DfStyle.Icon.EDIT, editX(), by, mouseX, mouseY, false);
            int textX = x + 24, right = highlightX() - 4;
            c.scrollingText(displayName(m), textX, y + 3, right - textX - (marked ? LOCK_ROOM : 0), state == TargetState.OFF ? muted : text);
            if (marked) DfStyle.icon(g, state.icon(), right - 8, y + 3, 8, ink);
            if (state.locked()) {
                c.scrollingText((state == TargetState.OFF ? DimensionalTranslate.TESLA_TARGET_OFF_SHORT
                        : DimensionalTranslate.TESLA_TARGET_RECEIVER).get(), textX, y + 13, right - textX, ink);
            } else {
                String label = (state == TargetState.WITH_RECEIVER ? DimensionalTranslate.TESLA_TARGET_WITH_RECEIVER
                        : DimensionalTranslate.OUTPUT).get();
                String value = EnergyFormat.rate(-Math.max(0, m.delivered()));
                int color = m.delivered() > 0 ? (dark ? 0xFFE07A66 : 0xFFB0412E) : muted;
                int valueWidth = Math.min(c.font().width(value), (right - textX) * 2 / 3);
                c.scrollingText(label, textX, y + 13, Math.min(c.font().width(label), right - textX - valueWidth - 4), ink);
                c.scrollingText(value, right - valueWidth, y + 13, valueWidth, color);
            }
            if (mouseX < 0) continue;
            if (inside(mouseX, mouseY, highlightX(), by, SMALL, SMALL)) {
                area.tip(List.of(DimensionalTranslate.HIGHLIGHT_BLOCK.getComponent()));
            } else if (inside(mouseX, mouseY, editX(), by, SMALL, SMALL)) {
                area.tip(List.of(DimensionalTranslate.EDIT_MACHINE.getComponent()));
            } else if (inside(mouseX, mouseY, x, y, LIST_W, ROW_H)) {
                area.tip(details(m));
            }
        }
        if (machines.size() > ROWS) {
            int trackH = ROWS * GRID;
            int thumb = Math.max(8, trackH * ROWS / machines.size());
            int top = rowY(0) + (trackH - thumb) * scroll / Math.max(1, machines.size() - ROWS);
            c.fill(X + LIST_W + 3, top, X + LIST_W + 5, top + thumb, DfStyle.accentHover());
        }
    }

    private void action(Canvas c, DfStyle.Icon icon, int x, int y, int mouseX, int mouseY, boolean active) {
        int press = DfStyle.button(c.graphics(), x, y, SMALL, SMALL, inside(mouseX, mouseY, x, y, SMALL, SMALL), active, false);
        int inset = (SMALL - DfStyle.ACTION_ICON_SIZE) / 2;
        DfStyle.icon(c.graphics(), icon, x + inset, y + inset + press, DfStyle.ACTION_ICON_SIZE, 0xFFFFFFFF);
    }

    private boolean click(double mouseX, double mouseY, int button) {
        if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
        var machines = machines();
        for (int i = 0; i < ROWS && scroll + i < machines.size(); i++) {
            TeslaViewportCache.Machine m = machines.get(scroll + i);
            int by = rowY(i) + (ROW_H - SMALL) / 2;
            if (inside(mouseX, mouseY, highlightX(), by, SMALL, SMALL)) {
                DfStyle.playClick();
                var gp = globalPos(worldPos(m));
                if (gp != null) BlockHighlighter.toggle(gp, tesla.getNetworkID());
                return true;
            }
            if (inside(mouseX, mouseY, editX(), by, SMALL, SMALL)) {
                DfStyle.playClick();
                openEditor(m);
                return true;
            }
        }
        return false;
    }

    private List<Component> details(TeslaViewportCache.Machine m) {
        BlockPos pos = worldPos(m);
        var s = m.settings();
        List<Component> lines = new ArrayList<>(List.of(Component.literal(displayName(m)).withStyle(ChatFormatting.BOLD),
                Component.literal(DimensionalTranslate.PRIORITY.get() + ": " + s.priority()),
                Component.literal(DimensionalTranslate.TRANSFER_LIMIT.get() + ": " + (s.bypass()
                        ? DimensionalTranslate.UNLIMITED.get() : EnergyFormat.rate(s.limit()))),
                Component.literal(pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).withStyle(ChatFormatting.GRAY)));
        switch (TargetState.of(tesla, m)) {
            case LEFT_TO_RECEIVER -> lines.addAll(TeslaAreaWindow.wrapped(DimensionalTranslate.TESLA_TARGET_RECEIVER_HELP.get()));
            case WITH_RECEIVER -> lines.addAll(TeslaAreaWindow.wrapped(DimensionalTranslate.TESLA_TARGET_USE_TOO_HELP.get()));
            case OFF -> lines.add(DimensionalTranslate.TESLA_TARGET_OFF_HELP.getComponent());
            default -> { }
        }
        return lines;
    }

    private void openEditor(TeslaViewportCache.Machine m) {
        BlockPos pos = worldPos(m);
        var s = m.settings();
        screen.openWindow(MachineEditWindow.create(screen, new MachineEditWindow.Spec("tesla." + pos.asLong(), displayName(m),
                pos.getX() + ", " + pos.getY() + ", " + pos.getZ(), new ItemStack(m.state().getBlock().asItem()),
                TileDimensionalDevice.MACHINE_NAME_KEY, m.name(), s.priority(), s.limit(), s.bypass(), null,
                tesla.isTargetEnabled(pos), m.receiver() ? tesla.isUsedWithReceiver(pos) : null,
                tag -> ClientMessages.editMachine(screen.token(), tesla.getNetworkID(), tesla.getGlobalPos(), pos, tag))));
    }
}
