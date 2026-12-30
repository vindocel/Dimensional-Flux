package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.device.DimensionalDeviceType;
import dimensionalflux.api.device.IDimensionalDevice;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;

import dimensionalflux.client.render.BlockHighlighter;
import dimensionalflux.common.connection.AttachedMachine;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.connection.NetworkView;
import dimensionalflux.common.connection.PhantomDimensionalDevice;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.util.EnergyFormat;
import dimensionalflux.common.util.NetworkNames;
import dimensionalflux.register.ClientMessages;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;
import steelframe.api.widget.PagedList;

/**
 * Connections, on the Dimensional Controller: the machines the devices power or take energy from, in place of the
 * devices, and the devices with nothing attached. Each row can light its block up in the world and open its edit
 * window; the order button cycles Automatic, Name, Highest and Lowest consumption.
 */
final class ConnectionsWindow {

    private static final int W = 224, H = 197, X = 12, LIST_W = 200, ROW_H = 23, SMALL = 14;
    private static final Comparator<IDimensionalDevice> ORDER =
            Comparator.comparing((IDimensionalDevice d) -> !d.isChunkLoaded())
                    .thenComparing(d -> d.getDeviceType().isStorage())
                    .thenComparing(d -> d.getDeviceType().isEmitter())
                    .thenComparing(d -> d.getDeviceType().isReceiver())
                    .thenComparingInt(d -> -d.getRawPriority());

    private final DeviceScreen screen;
    private MachineOrder order = MachineOrder.AUTOMATIC;
    private @Nullable PagedList<IDimensionalDevice> list;
    private List<IDimensionalDevice> rows = List.of();
    private java.util.Map<IDimensionalDevice, Integer> rowIndices = new java.util.IdentityHashMap<>();

    private ConnectionsWindow(DeviceScreen screen) {
        this.screen = screen;
        screen.whileOpen("connection", Integer.MAX_VALUE, () -> {
            if (network().isValid()) ClientMessages.updateNetwork(screen.token(), network(), NetworkView.CONNECTIONS);
        });
        screen.whileOpen("connection", 20, () -> {
            // rankings need current rates for the whole list, also the machines on other pages
            if (network().isValid() && order.usesConsumption()) ClientMessages.updateNetwork(screen.token(), network(), NetworkView.CONNECTIONS);
        });
        screen.whileOpen("connection", 5, () -> {
            if (network().isValid() && list != null) ClientMessages.updateConnections(screen.token(), network(), pageRows());
        });
        screen.onResponse(DimensionalConstants.REQUEST_UPDATE_NETWORK, code -> refresh());
        screen.onResponse(DimensionalConstants.REQUEST_UPDATE_CONNECTION, code -> refresh());
    }

    static Window create(DeviceScreen screen) {
        ConnectionsWindow window = new ConnectionsWindow(screen);
        return Window.of("connection", Component.literal(EnumNavigationTab.TAB_CONNECTION.getTranslatedName()), W, H)
                .opensAtTop(DeviceScreen.TAB_WINDOW_TOP)
                .content(window::content)
                .sizeWhen((w, h) -> window.network().isValid() ? new Window.Size(W, H) : Prompt.size(EnumNavigationTab.TAB_SELECTION))
                .refreshWhen(() -> window.network().isValid())
                .pinnable();
    }

    private DimensionalNetwork network() {
        return screen.network();
    }

    private List<IDimensionalDevice> pageRows() {
        if (list == null) return List.of();
        int from = Math.min(rows.size(), list.page() * list.perPage());
        return rows.subList(from, Math.min(rows.size(), from + list.perPage()));
    }

    private void refresh() {
        List<IDimensionalDevice> next = new ArrayList<>();
        for (IDimensionalDevice device : network().getAllConnections()) {
            if (device instanceof PhantomDimensionalDevice phantom) next.addAll(phantom.toConnectionRows());
            else next.add(device);
        }
        next.sort(order.comparator(ORDER, ConnectionsWindow::displayName, ConnectionsWindow::consumption));
        rows = next;
        rowIndices.clear();
        for (int i = 0; i < next.size(); i++) {
            rowIndices.put(next.get(i), i);
        }
    }

    private void content(Panel panel) {
        if (!network().isValid()) {
            Prompt.build(screen, panel, DimensionalTranslate.ERROR_NO_SELECTED, EnumNavigationTab.TAB_SELECTION);
            return;
        }
        refresh();
        panel.paint(c -> {
            c.glass(X, 6, LIST_W, 21);
            c.fill(X + 3, 9, X + 6, 24, 0xFF000000 | network().getNetworkColor());
            c.scrollingText(network().getNetworkName(), X + 12, 13, LIST_W - 19, c.theme().accent().displayText());
            c.scrollingPanelText(DimensionalTranslate.TOTAL.get() + ": " + rows.size(), X, 38, 74, DfStyle.TEXT);
        });
        panel.add(Button.text(() -> Component.literal(DimensionalTranslate.SORT_BY.get() + ": " + order.label()), () -> cycle(false))
                .onRightClick(() -> cycle(true)).size(122, 17), 90, 33);
        list = panel.reuse("connections", () -> PagedList.of(() -> rows, ROW_H).rowGap(1).compactPages()
                .rowColor(row -> 0x000000)
                .rows(this::paintRow)
                .rowTooltip(ConnectionsWindow::details)
                .rowButtons(this::actions)
                .size(LIST_W, 133), X, 56);
    }

    private void cycle(boolean back) {
        order = order.cycle(back);
        refresh();
        if (list != null) list.showPage(0);
    }

    // ---- a row ----

    private void paintRow(Canvas c, IDimensionalDevice row, int x, int y, int width, int height, boolean hovered) {
        boolean dark = c.theme().dark();
        // a clean row: alternating faint bands over the list row, the device type stripe, the item, the name, the transfer
        c.fill(x, y, x + width, y + height, c.theme().panel());
        if ((rowIndices.getOrDefault(row, 0) & 1) == 1) c.fill(x, y, x + width, y + height, dark ? 0x14FFFFFF : 0x14000000);
        c.fill(x + 1, y + 2, x + 3, y + height - 2, 0xFF000000 | row.getDeviceType().mColor);
        c.graphics().item(row.getDisplayStack(), x + 5, y + (height - 16) / 2);
        int text = c.theme().readable(DfStyle.TEXT), muted = c.theme().readable(DfStyle.TEXT_MUTED);
        int textX = x + 24, right = x + width - SMALL - 4 - SMALL - 4 - 4;
        boolean loaded = row.isChunkLoaded();
        c.scrollingText(displayName(row), textX, y + 3, right - textX, loaded ? text : muted);
        if (!loaded) {
            c.scrollingText(DimensionalTranslate.CHUNK_UNLOADED.get(), textX, y + 13, right - textX, muted);
            return;
        }
        long change = row.getTransferChange();
        DimensionalDeviceType type = row.getDeviceType();
        String label = (type.isEmitter() ? DimensionalTranslate.INPUT : type.isStorage() ? DimensionalTranslate.CHANGE
                : DimensionalTranslate.OUTPUT).get();
        String value = change == 0 ? "0 " + EnergyFormat.RATE : (change > 0 ? "+" : "") + EnergyFormat.rate(change);
        int labelWidth = Math.min(c.font().width(label), (right - textX) / 2);
        c.scrollingText(label, textX, y + 13, labelWidth, muted);
        int color = change > 0 ? (dark ? 0xFF6BD47A : 0xFF2E8B3A) : change < 0 ? (dark ? 0xFFE07A66 : 0xFFB0412E) : muted;
        int valueWidth = Math.min(c.font().width(value), right - textX - labelWidth - 4);
        c.scrollingText(value, right - valueWidth, y + 13, valueWidth, color);
    }

    private List<Button> actions(IDimensionalDevice row) {
        int y = (ROW_H - SMALL) / 2, editX = LIST_W - SMALL - 4;
        GlobalPos pos = highlightPos(row);
        return List.of(
                Button.icon(DfStyle.Icon.HIGHLIGHT.icon, () -> BlockHighlighter.toggle(pos, row.getNetworkID()))
                        .activeWhen(() -> BlockHighlighter.isHighlighted(pos))
                        .tooltip(DimensionalTranslate.HIGHLIGHT_BLOCK.makeComponent()).size(SMALL, SMALL).at(editX - SMALL - 4, y),
                Button.icon(DfStyle.Icon.EDIT.icon, () -> openEditor(row))
                        .tooltip((machineOf(row) != null ? DimensionalTranslate.EDIT_MACHINE : DimensionalTranslate.EDIT_CONNECTION)
                                .makeComponent()).size(SMALL, SMALL).at(editX, y));
    }

    @Nullable
    private static AttachedMachine machineOf(IDimensionalDevice row) {
        return row instanceof PhantomDimensionalDevice phantom ? phantom.getMachine() : null;
    }

    private static String displayName(IDimensionalDevice row) {
        return row.getCustomName().isEmpty()
                ? Language.getInstance().getOrDefault(row.getDisplayStack().getItem().getDescriptionId()) : row.getCustomName();
    }

    private static GlobalPos highlightPos(IDimensionalDevice row) {
        AttachedMachine machine = machineOf(row);
        return machine == null ? row.getGlobalPos() : GlobalPos.of(row.getGlobalPos().dimension(), machine.pos());
    }

    private static long consumption(IDimensionalDevice row) {
        long change = row.getTransferChange();
        return change >= 0 ? 0 : change == Long.MIN_VALUE ? Long.MAX_VALUE : -change;
    }

    private static Component line(DimensionalTranslate label, String value) {
        return Component.literal(label.get() + ": " + value);
    }

    private static String limitText(IDimensionalDevice device) {
        return device.getDisableLimit() ? DimensionalTranslate.UNLIMITED.get() : EnergyFormat.stored(device.getRawLimit());
    }

    private static Component faint(String text) {
        return Component.literal(text).withStyle(ChatFormatting.GRAY).withStyle(ChatFormatting.ITALIC);
    }

    private static Component dimensionLine(GlobalPos pos) {
        return Component.translatable("gui.dimensionalflux.connection.dimension",
                Component.literal(NetworkNames.dimension(pos)).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
    }

    /** The name, the transfer and the settings of a row; a machine also names the device behind it. */
    static List<Component> details(IDimensionalDevice row) {
        List<Component> lines = new ArrayList<>();
        AttachedMachine machine = machineOf(row);
        if (machine != null && row instanceof PhantomDimensionalDevice phantom && phantom.getSource() != null) {
            var source = phantom.getSource();
            lines.add(Component.literal(row.getCustomName()).withStyle(ChatFormatting.BOLD));
            String device = source.getCustomName().isEmpty() ? source.getDisplayStack().getHoverName().getString() : source.getCustomName();
            DimensionalTranslate relation = source.getDeviceType().isEmitter()
                    ? DimensionalTranslate.CONNECTION_SOURCE_FOR : DimensionalTranslate.CONNECTION_POWERED_BY;
            lines.add(Component.literal(relation.format(device)).withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(EnergyFormat.transferInfo(row)));
            var pos = machine.pos();
            lines.add(faint("X: " + pos.getX() + " Y: " + pos.getY() + " Z: " + pos.getZ()));
            lines.add(line(DimensionalTranslate.PRIORITY, ChatFormatting.GREEN + Integer.toString(source.getRawPriority())));
            lines.add(line(DimensionalTranslate.TRANSFER_LIMIT, ChatFormatting.GREEN + limitText(source)));
            lines.add(dimensionLine(source.getGlobalPos()));
            return lines;
        }
        lines.add(row.getCustomName().isEmpty()
                ? Component.empty().withStyle(ChatFormatting.BOLD).append(row.getDisplayStack().getHoverName())
                : Component.literal(row.getCustomName()).withStyle(ChatFormatting.BOLD));
        if (row.isChunkLoaded()) {
            if (row.isForcedLoading()) lines.add(DimensionalTranslate.FORCED_LOADING.makeComponent().withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(EnergyFormat.transferInfo(row)));
        } else {
            lines.add(DimensionalTranslate.CHUNK_UNLOADED.makeComponent().withStyle(ChatFormatting.RED));
        }
        lines.add(line(row.getDeviceType().isStorage() ? DimensionalTranslate.ENERGY_STORED : DimensionalTranslate.INTERNAL_BUFFER,
                ChatFormatting.BLUE + EnergyFormat.stored(row.getTransferBuffer())));
        lines.add(line(DimensionalTranslate.TRANSFER_LIMIT, ChatFormatting.GREEN + limitText(row)));
        lines.add(line(DimensionalTranslate.PRIORITY, ChatFormatting.GREEN + Integer.toString(row.getRawPriority())));
        lines.add(faint(NetworkNames.position(row.getGlobalPos())));
        lines.add(dimensionLine(row.getGlobalPos()));
        return lines;
    }

    /** A machine row edits the machine name and the settings of the device behind it; a device row the device itself. */
    private void openEditor(IDimensionalDevice row) {
        AttachedMachine machine = machineOf(row);
        if (machine != null && row instanceof PhantomDimensionalDevice phantom && phantom.getSource() != null) {
            var source = phantom.getSource();
            boolean tesla = source.getDeviceType() == DimensionalDeviceType.BROADCASTER;
            var mp = machine.pos();
            screen.openWindow(MachineEditWindow.create(screen, new MachineEditWindow.Spec(
                    "machine." + source.getGlobalPos() + "." + mp.asLong(), row.getCustomName(),
                    mp.getX() + ", " + mp.getY() + ", " + mp.getZ(), row.getDisplayStack(),
                    TileDimensionalDevice.MACHINE_NAME_KEY, machine.customName(), row.getRawPriority(), row.getRawLimit(),
                    row.getDisableLimit(), tesla ? null : source.isForcedLoading(), tesla ? Boolean.TRUE : null, null,
                    tag -> ClientMessages.editMachine(screen.token(), network().getNetworkID(), source.getGlobalPos(), mp, tag))));
            return;
        }
        GlobalPos pos = row.getGlobalPos();
        boolean chunk = !row.getDeviceType().isStorage();
        screen.openWindow(MachineEditWindow.create(screen, new MachineEditWindow.Spec("device." + pos,
                row.getCustomName().isEmpty() ? row.getDisplayStack().getHoverName().getString() : row.getCustomName(),
                NetworkNames.position(pos), row.getDisplayStack(), DimensionalConstants.CUSTOM_NAME, row.getCustomName(),
                row.getRawPriority(), row.getRawLimit(), row.getDisableLimit(), chunk ? row.isForcedLoading() : null, null, null,
                tag -> ClientMessages.editConnection(screen.token(), network(), List.of(pos), tag))));
    }
}
