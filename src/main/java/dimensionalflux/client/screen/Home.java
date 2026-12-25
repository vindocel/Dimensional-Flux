package dimensionalflux.client.screen;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.device.RedstoneMode;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.client.gui.TextColors;
import dimensionalflux.common.connection.TransferHandler;
import dimensionalflux.common.device.TileDimensionalConnector;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.device.TileDimensionalReceiver;
import dimensionalflux.common.item.ItemDimensionalConfigurator;
import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.common.util.EnergyFormat;
import dimensionalflux.register.ClientMessages;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import steelframe.api.bind.Bind;
import steelframe.api.icon.Icon;
import steelframe.api.paint.Canvas;
import steelframe.api.screen.Panel;
import steelframe.api.widget.Field;
import steelframe.api.widget.Toggle;

/**
 * Home, the panel of a device screen: the linked network (a click opens Network Selection), the name, priority and
 * limit fields, the last transfer, and the Ignore Limit and Load Chunk switches. Every change goes to the server as soon
 * as it is made. The configurator's Home shows its stored network and settings instead.
 */
final class Home {

    static final int X = 8, W = DeviceScreen.PANEL_W - 16, FIELD_H = 12;
    private static final int SWITCH_GAP = 8, ROW_STEP = 16, FIRST_ROW = 116;

    private Home() {
    }

    static void build(DeviceScreen screen, Panel panel) {
        panel.add(new NetworkBar(screen), X, 6);
        if (screen.device() instanceof TileDimensionalDevice device) {
            device(screen, panel, device);
        } else {
            configurator(screen, panel);
        }
    }

    // ---- a device ----

    private static void device(DeviceScreen screen, Panel panel, TileDimensionalDevice device) {
        BlockState machine = mountedMachine(device);
        Field name;
        if (machine != null) {
            // on a machine, the name is the machine's: the connector keeps its own name, and an old custom name of the
            // connector is cleared the first time the machine is renamed
            var connector = (TileDimensionalConnector) device;
            name = Field.text(Bind.of(connector::getMachineName, text -> send(screen, device, tag -> {
                        tag.putString(TileDimensionalDevice.MACHINE_NAME_KEY, text);
                        tag.putString(DimensionalConstants.CUSTOM_NAME, "");
                    }))).maxLength(TileDimensionalDevice.MAX_MACHINE_NAME_LENGTH)
                    .placeholder(machine.getBlock().getName());
        } else {
            name = Field.text(Bind.of(device::getCustomName,
                            text -> send(screen, device, tag -> tag.putString(DimensionalConstants.CUSTOM_NAME, text))))
                    .maxLength(TileDimensionalDevice.MAX_CUSTOM_NAME_LENGTH)
                    .placeholder(Component.literal(Language.getInstance().getOrDefault(device.getBlockState().getBlock().getDescriptionId())));
        }
        panel.reuse("name", () -> name.label(label(DimensionalTranslate.NAME)).size(W, FIELD_H), X, 26);
        panel.reuse("priority", () -> Field.text(Bind.of(() -> String.valueOf(device.getRawPriority()),
                                text -> send(screen, device, tag -> tag.putInt(DimensionalConstants.PRIORITY,
                                        Math.clamp((int) Math.max(Integer.MIN_VALUE, Math.min(parse(text, true), Integer.MAX_VALUE)),
                                                TransferHandler.PRI_USER_MIN, TransferHandler.PRI_USER_MAX)))))
                        .filter(text -> text.matches("-?\\d*")).maxLength(5)
                        .label(label(DimensionalTranslate.PRIORITY)).size(W, FIELD_H),
                X, 43);
        panel.reuse("limit", () -> Field.text(Bind.of(() -> String.valueOf(device.getRawLimit()),
                                text -> send(screen, device, tag -> tag.putLong(DimensionalConstants.LIMIT, parse(text, false)))))
                        .digits().maxLength(15)
                        .label(label(DimensionalTranslate.TRANSFER_LIMIT)).size(W, FIELD_H),
                X, 60);
        panel.paint(canvas -> transfer(canvas, device, 83));

        int row = 0;
        switchRow(panel, row++, DimensionalTranslate.DISABLE_LIMIT, screen, Bind.of(device::getDisableLimit,
                on -> send(screen, device, tag -> tag.putBoolean(DimensionalConstants.DISABLE_LIMIT, on))));
        if (!device.getDeviceType().isStorage()) {
            // the switch follows the server, which may refuse chunk loading; it is gone while the rule is off
            int r = row++;
            switchRow(panel, r, DimensionalTranslate.CHUNK_LOADING, screen, Bind.of(device::isForcedLoading,
                    on -> {
                        if (DimensionalConfig.enableChunkLoading) {
                            send(screen, device, tag -> tag.putBoolean(DimensionalConstants.FORCED_LOADING, on));
                        }
                    })).visibleWhen(() -> DimensionalConfig.enableChunkLoading);
        }
    }

    /** A switch row: its label on the left, the switch at the right end. */
    private static Toggle switchRow(Panel panel, int row, DimensionalTranslate label, DeviceScreen screen, Bind<Boolean> value) {
        int y = FIRST_ROW + row * ROW_STEP;
        int switchX = X + W - DfStyle.SWITCH_WIDTH;
        boolean chunk = label == DimensionalTranslate.CHUNK_LOADING;
        // the label takes the network color, live
        panel.paint(c -> {
            if (!chunk || DimensionalConfig.enableChunkLoading) {
                c.scrollingPanelText(label.get(), X, y + 3, W - SWITCH_GAP - DfStyle.SWITCH_WIDTH,
                        TextColors.opaque(screen.network().getNetworkColor()));
            }
        });
        return panel.add(Toggle.of(value), switchX, y);
    }

    private static Component label(DimensionalTranslate label) {
        return Component.literal(label.get() + ": ");
    }

    private static long parse(String text, boolean negatives) {
        long value;
        try {
            value = Long.parseLong(text);
        } catch (NumberFormatException e) {
            value = 0;
        }
        return negatives ? value : Math.max(value, 0);
    }

    /** Sends one changed setting of the device. */
    static void send(DeviceScreen screen, TileDimensionalDevice device, Consumer<CompoundTag> setting) {
        CompoundTag tag = new CompoundTag();
        setting.accept(tag);
        ClientMessages.editTile(screen.token(), device, tag);
    }

    static void setRedstone(DeviceScreen screen, TileDimensionalDevice device, RedstoneMode mode) {
        send(screen, device, tag -> tag.putInt(DimensionalConstants.REDSTONE, mode.ordinal()));
    }

    static Icon redstoneIcon(RedstoneMode mode) {
        return switch (mode) {
            case IGNORE -> DfStyle.Icon.REDSTONE_IGNORE.icon;
            case WITH_SIGNAL -> DfStyle.Icon.REDSTONE_WITH_SIGNAL.icon;
            case WITHOUT_SIGNAL -> DfStyle.Icon.REDSTONE_WITHOUT_SIGNAL.icon;
        };
    }

    /** The machine a Receiver or Emitter is mounted on, when it has energy; null otherwise. */
    static @Nullable BlockState mountedMachine(TileDimensionalDevice device) {
        if (device instanceof TileDimensionalConnector connector && connector.hasMachine() && connector.getLevel() != null) {
            return connector.getLevel().getBlockState(connector.getBlockPos().relative(connector.getMountingSide()));
        }
        return null;
    }

    /** A glass display with the device item, its last transfer and its buffer or stored energy. */
    static void transfer(Canvas c, dimensionalflux.api.device.IDimensionalDevice device, int y) {
        c.glass(X, y, W, 29);
        int itemX = X + 4, textX = itemX + 20, textW = X + W - 4 - textX, textY = y + 5;
        int color = c.theme().accent().displayLabel();
        c.scrollingText(EnergyFormat.transferInfo(device), textX, textY, textW, color);
        DimensionalTranslate label = device.getDeviceType().isStorage() ? DimensionalTranslate.ENERGY : DimensionalTranslate.BUFFER;
        c.scrollingText(label.get() + ": " + ChatFormatting.AQUA + EnergyFormat.stored(device.getTransferBuffer()),
                textX, textY + 10, textW, color);
        if (device.getDeviceType().isStorage() && device.getMaxTransferLimit() > 0) {
            // the battery charge as a segmented gauge along the bottom of the display
            DfStyle.segmentedGauge(c.graphics(), textX, textY + 20, textW - 4, 2,
                    device.getTransferBuffer() / (double) device.getMaxTransferLimit(),
                    0xFF000000 | c.theme().accent().displayText(), 0x40000000 | (color & 0x00FFFFFF));
        }
        var stack = device.getDisplayStack();
        c.graphics().item(stack, itemX, textY + 1);
    }

    // ---- the configurator ----

    private static void configurator(DeviceScreen screen, Panel panel) {
        panel.paint(c -> {
            int color = TextColors.opaque(screen.network().getNetworkColor());
            List<String> lines = configuratorLines(screen);
            int y = 29;
            for (String line : lines) {
                c.scrollingPanelText(line, 18, y, 136, color);
                y += 14;
            }
            c.scrollingPanelText(DimensionalTranslate.CONFIGURATOR_HELP.get(), 18, 148, 136, c.theme().accent().displayLabel());
        });
    }

    private static List<String> configuratorLines(DeviceScreen screen) {
        List<String> lines = new ArrayList<>();
        if (!(screen.menu().mProvider instanceof ItemDimensionalConfigurator.Provider wand)) return lines;
        var config = wand.stack().get(dimensionalflux.api.DimensionalDataComponents.DIMENSIONAL_CONFIG);
        if (config == null) {
            lines.add(DimensionalTranslate.CONFIGURATOR_EMPTY.get());
            return lines;
        }
        String name = ItemDimensionalConfigurator.storedName(wand.stack());
        if (!name.isEmpty()) lines.add(DimensionalTranslate.NAME.get() + ": " + name);
        config.priority().ifPresent(priority -> lines.add(DimensionalTranslate.PRIORITY.get() + ": " + priority));
        config.limit().ifPresent(limit -> lines.add(DimensionalTranslate.TRANSFER_LIMIT.get() + ": " + EnergyFormat.stored(limit)));
        config.disableLimit().ifPresent(bypass -> lines.add(DimensionalTranslate.DISABLE_LIMIT.get() + ": "
                + CommonComponents.optionStatus(bypass).getString()));
        return lines;
    }

    // ---- the network bar ----

    /**
     * The linked network in a sunken well with a stripe in the network color (the backup color while the backup feeds
     * the device alone), with the backup and bridge states after the name; a click opens Network Selection.
     */
    private static final class NetworkBar extends steelframe.api.widget.Widget<NetworkBar> {
        private final DeviceScreen screen;

        NetworkBar(DeviceScreen screen) {
            super(W, 12);
            this.screen = screen;
        }

        @Override
        protected void paint(Canvas c, steelframe.api.style.Style style, steelframe.api.widget.WidgetState state, int mouseX, int mouseY) {
            var network = screen.network();
            String name = network.getNetworkName();
            if (screen.device() instanceof TileDimensionalDevice device) {
                if (device.isOnBackup()) {
                    name += " · " + (device.getBackupState() == TileDimensionalDevice.BACKUP_ONLY
                            ? DimensionalTranslate.BACKUP_ACTIVE : DimensionalTranslate.BACKUP_SHARED).get();
                }
                if (device instanceof TileDimensionalReceiver receiver) {
                    switch (receiver.getBridgeState()) {
                        case TileDimensionalReceiver.BRIDGE_LOOP -> name += " · " + DimensionalTranslate.BRIDGE_LOOP.get();
                        case TileDimensionalReceiver.BRIDGE_SAME_NETWORK -> name += " · " + DimensionalTranslate.BRIDGE_SAME_NETWORK.get();
                        default -> {
                        }
                    }
                }
            }
            c.slot(x, y, width, 12);
            int stripe = screen.backupColor() >= 0 && screen.backupOnly() ? screen.backupColor() : network.getNetworkColor();
            c.fill(x + 1, y + 1, x + 5, y + 11, 0xFF000000 | stripe);
            c.scrollingPanelText(name, x + 8, y + 2, width - 12, DfStyle.TEXT);
        }

        @Override
        protected boolean onPress(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (event.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
            screen.open(EnumNavigationTab.TAB_SELECTION);
            return true;
        }
    }
}
