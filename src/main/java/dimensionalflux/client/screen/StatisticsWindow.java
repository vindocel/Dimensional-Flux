package dimensionalflux.client.screen;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.gui.BalanceBadge;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.client.gui.TransferBars;
import dimensionalflux.client.render.TeslaViewportCache;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.connection.NetworkStatistics;
import dimensionalflux.common.connection.NetworkView;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import dimensionalflux.common.util.EnergyFormat;
import dimensionalflux.common.util.TransferHistory;
import dimensionalflux.register.ClientMessages;
import dimensionalflux.register.RegistryItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.BarChart;
import steelframe.api.widget.Button;

/**
 * Statistics. On every device except the Dimensional Controller: that device's own figures and its transfer over the
 * last 30 seconds (the Tesla Broadcaster also lists the machines it powers, each with its own history). On the
 * Controller and the Configurator: the network summary (input and output now, over a minute and an hour, and their
 * balance), its devices, its stored energy, the transfer of the last 60 seconds and the two ranking windows.
 */
final class StatisticsWindow {

    private static final int W = 232, X = 6, CONTENT_W = W - 12;
    private static final int CHART_Y = 118, CHART_H = 92, CHART_MIN = 40;
    private static final int SUMMARY_Y = 18, SUMMARY_H = 46, DEVICES_Y = 68, STORAGE_Y = 88, CHART_Y_NETWORK = 104, CHART_H_NETWORK = 80;
    private static final int SWITCH_H = 16, MACHINE_GAP = 4, MACHINE_HEADER = 16, MACHINE_ROW = 26, MACHINE_BOTTOM = 2;
    private static final int[] MACHINE_COLORS = {0xFF68B8CC, 0xFFB19AE0, 0xFF82BE6C, 0xFFDEA260, 0xFFDB87A3, 0xFF6CC8AC};

    private final DeviceScreen screen;
    private int machineScroll;

    private StatisticsWindow(DeviceScreen screen) {
        this.screen = screen;
        screen.whileOpen("statistics", 20, () -> {
            if (device() == null && network().isValid()) ClientMessages.updateNetwork(screen.token(), network(), NetworkView.STATISTICS);
            if (tesla() != null) ClientMessages.teslaMachines(screen.token(), tesla(), true);
        });
    }

    static Window create(DeviceScreen screen) {
        StatisticsWindow window = new StatisticsWindow(screen);
        return Window.of("statistics", Component.literal(EnumNavigationTab.TAB_STATISTICS.getTranslatedName()), W, window.panelHeight() - 2)
                .opensAtTop(DeviceScreen.TAB_WINDOW_TOP)
                .content(window::content)
                .sizeWhen((w, h) -> window.empty() ? Prompt.size(EnumNavigationTab.TAB_SELECTION)
                        : new Window.Size(W, window.panelHeight() - 2))
                .refreshWhen(() -> window.empty() + "/" + window.chartHeight() + "/" + window.panelHeight())
                .pinnable();
    }

    private DimensionalNetwork network() {
        return screen.network();
    }

    /** The device whose own figures are shown: every device but the Controller; null for it and the configurator. */
    private @Nullable TileDimensionalDevice device() {
        return screen.device() instanceof TileDimensionalDevice d && !d.getDeviceType().isController() ? d : null;
    }

    private @Nullable TileTeslaBroadcaster tesla() {
        return screen.device() instanceof TileTeslaBroadcaster t ? t : null;
    }

    private boolean empty() {
        return device() == null && !network().isValid();
    }

    private static int screenHeight() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    /** On a short screen the chart gets shorter first, so the summary and the ranking buttons stay on the screen. */
    private int panelHeight() {
        if (tesla() != null) return Math.clamp(screenHeight() - 16 - 2 * DfStyle.BAND, 0, 314);
        if (device() != null) return CHART_Y + 4 + chartHeight() + 4;
        return rankingY() + 4 + SWITCH_H + 4;
    }

    private int chartY() {
        return device() == null ? CHART_Y_NETWORK : tesla() == null ? CHART_Y : CHART_Y + 6;
    }

    private int rankingY() {
        return CHART_Y_NETWORK + chartHeight() + 4;
    }

    private int chartHeight() {
        int available = screenHeight() - 32;
        if (tesla() != null) {
            int room = panelHeight() - (chartY() + 4) - MACHINE_GAP - MACHINE_HEADER - MACHINE_ROW - MACHINE_BOTTOM;
            return room < CHART_MIN ? 0 : Math.min(CHART_H, room);
        }
        if (device() != null) return Math.clamp(available - CHART_Y - 4 - 4, CHART_MIN, CHART_H);
        return Math.clamp(available - CHART_Y_NETWORK - 4 - SWITCH_H - 8, CHART_MIN, CHART_H_NETWORK);
    }

    // ---- layout ----

    private void content(Panel panel) {
        if (empty()) {
            Prompt.build(screen, panel, DimensionalTranslate.ERROR_NO_SELECTED, EnumNavigationTab.TAB_SELECTION);
            return;
        }
        TileDimensionalDevice device = device();
        if (device != null) {
            panel.paint(c -> deviceFigures(c, device));
        } else {
            panel.add(new Area(CONTENT_W, 84, (area, c, mx, my) -> networkFigures(area, c, mx, my)), X, 4);
            int half = CONTENT_W / 2 - 1;
            panel.add(Button.text(DimensionalTranslate.TOP_GENERATION.getComponent(), () -> openRanking(true))
                    .size(half, SWITCH_H), X, rankingY());
            panel.add(Button.text(DimensionalTranslate.TOP_CONSUMPTION.getComponent(), () -> openRanking(false))
                    .size(half, SWITCH_H), X + CONTENT_W / 2 + 1, rankingY());
        }
        int chartHeight = chartHeight();
        if (chartHeight > 0) panel.add(chart(device).size(CONTENT_W, chartHeight), X, chartY());
        if (tesla() != null) {
            int top = chartY() + chartHeight + MACHINE_GAP;
            int room = panelHeight() - 2 - top - MACHINE_BOTTOM;
            if (room >= MACHINE_HEADER) {
                panel.add(new Area(CONTENT_W, room, this::machines)
                        .onScroll((mx, my, amount) -> {
                            machineScroll = Math.clamp(machineScroll - (int) Math.signum(amount), 0,
                                    Math.max(0, machineList().size() - visibleMachines(room)));
                            return true;
                        }), X, top);
            }
        }
    }

    private BarChart chart(@Nullable TileDimensionalDevice device) {
        int capacity = device == null ? 60 : 30;
        TransferBars.Direction direction = device == null || device.getDeviceType().isStorage() || tesla() != null
                ? TransferBars.Direction.BOTH : device.getDeviceType().isEmitter() ? TransferBars.Direction.INPUT : TransferBars.Direction.OUTPUT;
        return BarChart.of(capacity, () -> {
                    TransferHistory history = device == null ? network().getStatistics().history : device.getTransferHistory();
                    List<BarChart.Series> series = new ArrayList<>(2);
                    if (direction != TransferBars.Direction.OUTPUT) {
                        series.add(new BarChart.Series(DimensionalTranslate.INPUT.getComponent(), TransferBars.INPUT, history.input()));
                    }
                    if (direction != TransferBars.Direction.INPUT) {
                        series.add(new BarChart.Series(DimensionalTranslate.OUTPUT.getComponent(), TransferBars.OUTPUT, history.output()));
                    }
                    return series;
                }).values(value -> Component.literal(EnergyFormat.rate(value)))
                .scaleLabel(value -> Component.translatable(direction == TransferBars.Direction.BOTH
                        ? "gui.dimensionalflux.stat.scale" : "gui.dimensionalflux.stat.single_scale", EnergyFormat.rate(value)))
                .age(age -> Component.literal(age + " s"));
    }

    // ---- one device ----

    private void deviceFigures(Canvas c, TileDimensionalDevice device) {
        String name = device.getCustomName().isEmpty() ? device.getDisplayStack().getHoverName().getString() : device.getCustomName();
        c.slot(X, 4, CONTENT_W, 12);
        c.fill(X + 1, 5, X + 5, 15, 0xFF000000 | network().getNetworkColor());
        c.scrollingPanelText(name, X + 8, 6, CONTENT_W - 12, DfStyle.TEXT);
        var g = c.graphics();
        var font = c.font();
        int y = 18;
        DfStyle.statHeading(g, font, DimensionalTranslate.STAT_DEVICE.get(), X, y, CONTENT_W);
        y += DfStyle.STAT_HEADING;
        var type = device.getDeviceType();
        DfStyle.statRow(g, font, DimensionalTranslate.STAT_NETWORK.get(), network().isValid() ? network().getNetworkName() : "-", X, y, CONTENT_W, false);
        y += DfStyle.STAT_ROW;
        var history = device.getTransferHistory();
        if (tesla() != null) {
            y = flow(c, y, DimensionalTranslate.INPUT.get(), history.input(), DfStyle.statInputColor());
            y = flow(c, y, DimensionalTranslate.OUTPUT.get(), history.output(), DfStyle.statOutputColor());
        } else if (!type.isStorage()) {
            boolean input = type.isEmitter();
            y = flow(c, y, (input ? DimensionalTranslate.INPUT : DimensionalTranslate.OUTPUT).get(),
                    input ? history.input() : history.output(), input ? DfStyle.statInputColor() : DfStyle.statOutputColor());
        } else {
            DfStyle.statRow(g, font, DimensionalTranslate.CHANGE.get(), signed(device.getTransferChange()), X, y, CONTENT_W, true);
            y += DfStyle.STAT_ROW;
            DfStyle.statRow(g, font, DimensionalTranslate.STAT_AVERAGE.get(), signed(TransferHistory.average(device.getHistory())), X, y, CONTENT_W, false);
            y += DfStyle.STAT_ROW;
        }
        String[][] rows = {
                {type.isStorage() ? DimensionalTranslate.ENERGY_STORED.get() : DimensionalTranslate.INTERNAL_BUFFER.get(),
                        EnergyFormat.stored(device.getTransferBuffer())},
                {DimensionalTranslate.TRANSFER_LIMIT.get(), device.getDisableLimit() ? DimensionalTranslate.UNLIMITED.get()
                        : EnergyFormat.rate(device.getRawLimit())},
                {DimensionalTranslate.PRIORITY.get(), String.valueOf(device.getRawPriority())}};
        for (int i = 0; i < rows.length; i++) {
            DfStyle.statRow(g, font, rows[i][0], rows[i][1], X, y, CONTENT_W, i % 2 == 0);
            y += DfStyle.STAT_ROW;
        }
    }

    private int flow(Canvas c, int y, String label, long[] samples, int color) {
        long latest = samples.length == 0 ? 0 : samples[samples.length - 1];
        DfStyle.statRow(c.graphics(), c.font(), label, EnergyFormat.rate(latest), X, y, CONTENT_W, true, color);
        DfStyle.statRow(c.graphics(), c.font(), DimensionalTranslate.STAT_AVERAGE.get() + " · " + label,
                EnergyFormat.rate(TransferHistory.average(samples)), X, y + DfStyle.STAT_ROW, CONTENT_W, false, color);
        return y + 2 * DfStyle.STAT_ROW;
    }

    private static String signed(long change) {
        return (change > 0 ? "+" : "") + EnergyFormat.rate(change);
    }

    // ---- the network ----

    /** The network bar, the summary with the balance strip, the device wells and the storage gauge (from y 4). */
    private void networkFigures(Area area, Canvas c, int mouseX, int mouseY) {
        var network = network();
        var stats = network.getStatistics();
        var g = c.graphics();
        var font = c.font();
        int x = area.x(), top = area.y();
        c.slot(x, top, CONTENT_W, 12);
        c.fill(x + 1, top + 1, x + 5, top + 11, 0xFF000000 | network.getNetworkColor());
        c.scrollingPanelText(network.getNetworkName(), x + 8, top + 2, CONTENT_W - 12, DfStyle.TEXT);
        // summary
        int y = SUMMARY_Y, half = CONTENT_W / 2;
        c.glass(x, y, CONTENT_W, SUMMARY_H);
        c.fill(x + half, y + 4, x + half + 1, y + SUMMARY_H - 15, c.theme().accent().displayLine());
        String[] labels = {"▲ " + DimensionalTranslate.INPUT.get(), "▼ " + DimensionalTranslate.OUTPUT.get()};
        long[][] values = {{stats.energyInput, stats.minuteInput, stats.hourInput}, {stats.energyOutput, stats.minuteOutput, stats.hourOutput}};
        int[] colors = {0xFF69D18A, 0xFFE77B70};
        for (int i = 0; i < 2; i++) {
            int cx = x + 6 + i * half;
            c.text(labels[i], cx, y + 4, c.theme().accent().displayLabel());
            c.scrollingText(EnergyFormat.rate(values[i][0]), cx, y + 14, half - 12, colors[i]);
            c.scrollingText("1m " + EnergyFormat.rate(values[i][1]) + "  1h " + EnergyFormat.rate(values[i][2]), cx, y + 24,
                    half - 12, c.theme().accent().displayText());
        }
        int by = y + SUMMARY_H - 12;
        var balance = BalanceBadge.of(stats);
        c.fill(x + 3, by, x + CONTENT_W - 3, by + 10, 0x90000000 | balance.background());
        balance.draw(g, font, x + 5, by + 1, CONTENT_W - 10, true);
        // devices
        y = DEVICES_Y;
        ItemStack[] icons = {new ItemStack(RegistryItems.DIMENSIONAL_EMITTER.get()), new ItemStack(RegistryItems.DIMENSIONAL_RECEIVER.get()),
                new ItemStack(RegistryItems.DIMENSIONAL_BATTERY.get()), new ItemStack(RegistryItems.DIMENSIONAL_CONTROLLER.get())};
        int[] counts = {stats.emitterCount, stats.receiverCount, stats.batteryCount, stats.controllerCount};
        String[] names = {DimensionalTranslate.EMITTERS.get(), DimensionalTranslate.RECEIVERS.get(),
                DimensionalTranslate.STORAGES.get(), DimensionalTranslate.CONTROLLERS.get()};
        int gap = 4, cell = (CONTENT_W - 3 * gap) / 4, groupLeft = x + (CONTENT_W - (4 * cell + 3 * gap)) / 2;
        for (int i = 0; i < 4; i++) {
            int cx = groupLeft + i * (cell + gap);
            c.slot(cx, y, cell, 18);
            g.item(icons[i], cx + 1, y + 1);
            c.panelText("× " + counts[i], cx + 20, y + 5, DfStyle.TEXT);
            if (mouseX >= cx && mouseX < cx + cell && mouseY >= y && mouseY < y + 18) {
                area.tip(List.of(Component.literal(names[i] + ": " + counts[i])));
            }
        }
        // storage
        y = STORAGE_Y;
        long capacity = stats.batteryCount > 0 && DimensionalConfig.batteryCapacity > Long.MAX_VALUE / stats.batteryCount
                ? Long.MAX_VALUE : DimensionalConfig.batteryCapacity * stats.batteryCount;
        c.slot(x, y, CONTENT_W, 12);
        if (capacity > 0) {
            DfStyle.segmentedGauge(g, x + 1, y + 1, CONTENT_W - 2, 10, stats.totalEnergy / (double) capacity,
                    (c.theme().headingColor() & 0x00FFFFFF) | 0x70000000, 0x18000000);
        }
        String text = (stats.batteryCount > 0
                ? DimensionalTranslate.HUD_BATTERIES.get() + " " + EnergyFormat.stored(stats.totalEnergy) + " / " + EnergyFormat.stored(capacity)
                : DimensionalTranslate.STAT_NO_BATTERIES.get())
                + " · " + DimensionalTranslate.BUFFER.get() + " " + EnergyFormat.stored(stats.totalBuffer)
                + " / " + EnergyFormat.stored(stats.bufferCapacity);
        int textWidth = font.width(text), cellW = CONTENT_W - 8;
        c.scrollingText(text, x + 4 + Math.max(0, (cellW - textWidth) / 2), y + 2, Math.min(cellW, textWidth),
                0xFF000000 | c.theme().ink(network.getNetworkColor()));
    }

    private void openRanking(boolean generating) {
        screen.openWindow(Ranking.window(screen, network().getNetworkID(), generating));
    }

    // ---- the machines of a Tesla Broadcaster ----

    private List<TeslaViewportCache.Machine> machineList() {
        if (tesla() == null) return List.of();
        return TeslaViewportCache.statistics(tesla().getBlockPos()).stream()
                .sorted(Comparator.comparingLong(m -> m.offset().asLong())).toList();
    }

    private static int visibleMachines(int room) {
        return Math.max(0, (room - MACHINE_HEADER) / MACHINE_ROW);
    }

    private void machines(Area area, Canvas c, int mouseX, int mouseY) {
        var list = machineList();
        var g = c.graphics();
        var font = c.font();
        int x = area.x(), y = area.y(), w = CONTENT_W, visible = visibleMachines(area.height());
        machineScroll = Math.clamp(machineScroll, 0, Math.max(0, list.size() - visible));
        DfStyle.statHeading(g, font, Component.translatable("gui.dimensionalflux.stat.machine_consumption", list.size()).getString(), x, y, w);
        long maximum = 1;
        for (var machine : list) maximum = Math.max(maximum, machine.delivered());
        if (visible == 0) return;
        if (list.isEmpty()) c.scrollingPanelText(DimensionalTranslate.TESLA_TARGETS_NONE.get(), x + 2, y + MACHINE_HEADER + 1, w - 4, 0xFF808080);
        for (int i = 0; i < visible && i + machineScroll < list.size(); i++) {
            var m = list.get(i + machineScroll);
            int ry = y + MACHINE_HEADER + i * MACHINE_ROW;
            int color = MACHINE_COLORS[Math.floorMod(Long.hashCode(m.offset().asLong()), MACHINE_COLORS.length)];
            String name = m.name().isEmpty() ? dimensionalflux.common.util.NetworkNames.withRole(
                    dimensionalflux.common.integration.MultiblockCompat.displayName(m.state()), true) : m.name();
            g.item(new ItemStack(m.state().getBlock()), x + 1, ry + 2);
            String value = EnergyFormat.rate(m.delivered());
            int valueWidth = Math.min(font.width(value), 82);
            c.scrollingPanelText(name, x + 21, ry + 1, w - valueWidth - 31, DfStyle.TEXT);
            c.scrollingPanelText(value, x + w - valueWidth - 6, ry + 1, valueWidth, color);
            int barWidth = (w - 32) / 2;
            c.fill(x + 21, ry + 13, x + 21 + barWidth, ry + 21, 0x28000000);
            int fill = TransferBars.barHeight(m.delivered(), maximum, barWidth);
            if (fill > 0) c.fill(x + 21, ry + 14, x + 21 + fill, ry + 20, color);
            int hx = x + 25 + barWidth, hw = w - (hx - x) - 6;
            BarChart.history(c, m.history(), 30, hx, ry + 13, hw, 9, color & 0xFFFFFF);
            if (mouseX >= x && mouseX < x + w && mouseY >= ry && mouseY < ry + MACHINE_ROW) {
                var pos = tesla().getBlockPos().offset(m.offset());
                List<Component> lines = new ArrayList<>();
                for (Component text : List.of(Component.literal(name),
                        Component.literal("X: " + pos.getX() + " Y: " + pos.getY() + " Z: " + pos.getZ()),
                        Component.literal(DimensionalTranslate.OUTPUT.get() + ": " + value),
                        Component.literal(DimensionalTranslate.STAT_AVERAGE.get() + ": " + EnergyFormat.rate(TransferHistory.average(m.history()))),
                        Component.translatable("gui.dimensionalflux.stat.machine_history"))) {
                    lines.add(text);
                }
                area.tip(lines);
            }
        }
        if (list.size() > visible) {
            int h = visible * MACHINE_ROW, thumb = Math.max(5, h * visible / list.size());
            int sy = y + MACHINE_HEADER + (h - thumb) * machineScroll / (list.size() - visible);
            c.fill(x + w - 2, sy, x + w, sy + thumb, c.theme().headingColor());
        }
    }

    /** A ranking window: the ten machines (or players' inventories) that give or take the most, over a chosen period. */
    static final class Ranking {

        private static final int W = 232, INSET = 8, ROW_Y = 61, ROW_H = 15;

        private Ranking() {
        }

        static Window window(DeviceScreen screen, int networkID, boolean generating) {
            int[] selected = {0}, scroll = {0};
            String key = "ranking." + (generating ? "generation" : "consumption");
            Runnable request = () -> {
                var network = screen.network();
                if (network.isValid() && network.getNetworkID() == networkID) {
                    ClientMessages.updateNetwork(screen.token(), network, NetworkView.RANKING);
                }
            };
            screen.whileOpenReplacing(key, 40, () -> {
                if (screen.network().getNetworkID() != networkID) screen.closeWindow(key);
                else request.run();
            });
            java.util.function.IntSupplier minutes = () -> selected[0] == 0 ? 0 : NetworkStatistics.RANKING_MINUTES[selected[0] - 1];
            java.util.function.IntSupplier visible = () -> Math.clamp((Minecraft.getInstance().getWindow().getGuiScaledHeight() - ROW_Y - 16 - 24) / ROW_H, 1, 6);
            java.util.function.Supplier<List<NetworkStatistics.RankEntry>> entries = () -> screen.network().getNetworkID() == networkID
                    ? screen.network().getStatistics().ranking(generating, minutes.getAsInt()) : List.of();
            Component title = (generating ? DimensionalTranslate.TOP_GENERATION : DimensionalTranslate.TOP_CONSUMPTION).getComponent();
            return Window.of(key, title, W, ROW_Y + visible.getAsInt() * ROW_H + INSET)
                    .opensAt(0, DeviceScreen.POPUP_TOP)
                    .sizeWhen((gw, gh) -> new Window.Size(W, ROW_Y + visible.getAsInt() * ROW_H + INSET))
                    .content(panel -> {
                        int x = INSET, w = W - 2 * INSET;
                        panel.add(new Area(w + 2, visible.getAsInt() * ROW_H + DfStyle.STAT_HEADING + 40, (area, c, mx, my) -> {
                            var g = c.graphics();
                            var font = c.font();
                            int period = minutes.getAsInt();
                            int seconds = Math.min(period * 60, screen.network().getStatistics().recordedRankingSeconds());
                            String caption = period == 0 ? Component.translatable("gui.dimensionalflux.stat.ranking_rate").getString()
                                    : Component.translatable("gui.dimensionalflux.stat.ranking_total",
                                    String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)).getString();
                            int cardY = 6;
                            c.glass(x, cardY, w, 34);
                            c.icon(DfStyle.Icon.STATISTICS.icon, x + 7, cardY + 9, 0xFFFFFFFF);
                            c.scrollingText(Component.translatable("gui.dimensionalflux.stat.ranking_period").getString(),
                                    x + 29, cardY + 7, w - 116, c.theme().accent().displayText());
                            c.scrollingText(caption, x + 29, cardY + 21, w - 35, c.theme().accent().displayLabel());
                            int y = ROW_Y;
                            DfStyle.statHeading(g, font, Component.translatable("gui.dimensionalflux.stat.ranking_entries").getString(),
                                    x, y - DfStyle.STAT_HEADING, w);
                            var list = entries.get();
                            if (list.isEmpty()) {
                                c.scrollingPanelText(DimensionalTranslate.RANKING_EMPTY.get(), x, y, w, DfStyle.TEXT_MUTED);
                                return;
                            }
                            int color = generating ? DfStyle.statInputColor() : DfStyle.statOutputColor();
                            int shown = visible.getAsInt();
                            scroll[0] = Math.clamp(scroll[0], 0, Math.max(0, list.size() - shown));
                            for (int i = 0; i < shown && i + scroll[0] < list.size(); i++) {
                                int index = i + scroll[0];
                                var entry = list.get(index);
                                String name = rankName(entry, generating);
                                String value = period == 0 ? EnergyFormat.rate(entry.rate()) : EnergyFormat.stored(entry.rate());
                                int bar = Math.max(1, (int) ((w - 2) * (entry.rate() / (double) list.getFirst().rate())));
                                c.fill(x + 1, y + 1, x + 1 + bar, y + ROW_H - 1, 0x22000000 | (color & 0xFFFFFF));
                                entryIcon(c, entry, x + 3, y + 1);
                                DfStyle.statRow(g, font, (index + 1) + ". " + name, value, x + 16, y + 2, w - 16, false, color);
                                if (mx >= x && mx < x + w && my >= y && my < y + ROW_H) {
                                    area.tip(List.of(Component.literal(name), Component.literal(value)));
                                }
                                y += ROW_H;
                            }
                            if (list.size() > shown) {
                                int h = shown * ROW_H, thumb = Math.max(5, h * shown / list.size());
                                int sy = y - h + (h - thumb) * scroll[0] / (list.size() - shown);
                                c.fill(x + w, sy, x + w + 2, sy + thumb, c.theme().headingColor());
                            }
                        }).onScroll((mx, my, amount) -> {
                            scroll[0] = Math.clamp(scroll[0] - (int) Math.signum(amount), 0, Math.max(0, entries.get().size() - visible.getAsInt()));
                            return true;
                        }), 0, 0);
                        // the period button as the mod drew it, over the card: the period on the left, a "›" on the right
                        int bx = W - INSET - 4 - 72, byy = 9;
                        panel.add(new Area(72, 16, (area, c, mx, my) -> {
                            boolean hovered = mx >= 0;
                            int press = DfStyle.button(c.graphics(), bx, byy, 72, 16, hovered, false, false);
                            c.scrollingText(period(minutes.getAsInt()).getString(), bx + 7, byy + 5 + press, 72 - 23, 0xFFFFFFFF);
                            c.text("\u203A", bx + 72 - 12, byy + 5 + press, 0xFFFFFFFF);
                            if (hovered) area.tip(List.of(Component.translatable("gui.dimensionalflux.stat.ranking_cycle")));
                        }).onClick((mx, my, button) -> {
                            int step = button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT ? 1
                                    : button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT ? -1 : 0;
                            if (step == 0) return false;
                            DfStyle.playClick();
                            selected[0] = Math.floorMod(selected[0] + step, NetworkStatistics.RANKING_MINUTES.length + 1);
                            scroll[0] = 0;
                            request.run();
                            return true;
                        }), bx, byy);
                    });
        }

        private static Component period(int minutes) {
            return minutes == 0 ? Component.translatable("gui.dimensionalflux.stat.ranking_now")
                    : Component.translatable("gui.dimensionalflux.stat.ranking_minutes", minutes);
        }

        private static void entryIcon(Canvas c, NetworkStatistics.RankEntry entry, int x, int y) {
            if (entry.player().isPresent()) {
                DfStyle.playerFace(c.graphics(), entry.player().get(), x, y, 12);
                return;
            }
            if (entry.item().isEmpty()) return;
            var id = Identifier.tryParse(entry.item());
            if (id == null) return;
            var item = BuiltInRegistries.ITEM.getOptional(id);
            if (item.isEmpty()) return;
            var pose = c.graphics().pose();
            pose.pushMatrix();
            pose.translate(x, y).scale(0.75f, 0.75f);
            c.graphics().item(new ItemStack(item.get()), 0, 0);
            pose.popMatrix();
        }

        private static String rankName(NetworkStatistics.RankEntry entry, boolean generating) {
            if (entry.player().isPresent()) {
                return Component.translatable("gui.dimensionalflux.stats.player_inventory", entry.custom()).getString();
            }
            if (!entry.custom().isEmpty()) return entry.custom();
            return dimensionalflux.common.util.NetworkNames.withRole(Language.getInstance().getOrDefault(entry.name()), !generating);
        }
    }
}
