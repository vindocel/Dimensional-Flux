package dimensionalflux.client.screen;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.common.connection.TransferHandler;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import steelframe.api.bind.Bind;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;
import steelframe.api.widget.Field;
import steelframe.api.widget.Toggle;

/**
 * The edit window of one connection, opened from the pencil of a row: name, priority, transfer limit, Ignore Limit,
 * chunk loading where the row has its own (a machine of a Tesla Broadcaster does not), and whether the broadcaster
 * powers it. Apply sends everything at once; Cancel drops the draft.
 */
final class MachineEditWindow {

    /**
     * What the window edits.
     *
     * @param title    name shown at the top (the machine as listed)
     * @param position where it is, shown under the title
     * @param icon     item shown beside the title
     * @param nameKey  key the name is sent with: the device name or the machine name
     * @param chunk    the chunk loading switch, or null when the row has none
     * @param enabled  whether a broadcaster powers the machine, or null when the row is not a broadcaster machine
     * @param apply    sends the settings
     */
    record Spec(String key, String title, String position, ItemStack icon, String nameKey, String name, int priority,
                long limit, boolean bypass, @Nullable Boolean chunk, @Nullable Boolean enabled, Consumer<CompoundTag> apply) {
    }

    private static final int W = 200, FIELD_X = 10, FIELD_W = W - 2 * FIELD_X, SWITCHES_Y = 88, SWITCH_STEP = 17;

    private MachineEditWindow() {
    }

    static Window create(DeviceScreen screen, Spec spec) {
        Bind<String> name = Bind.holder(spec.name());
        Bind<String> priority = Bind.holder(Integer.toString(spec.priority()));
        Bind<String> limit = Bind.holder(Long.toString(spec.limit()));
        boolean[] bypass = {spec.bypass()}, chunk = {Boolean.TRUE.equals(spec.chunk())}, enabled = {Boolean.TRUE.equals(spec.enabled())};
        java.util.function.BooleanSupplier hasChunk = () -> spec.chunk() != null && DimensionalConfig.enableChunkLoading;
        java.util.function.IntSupplier rows = () -> 1 + (hasChunk.getAsBoolean() ? 1 : 0) + (spec.enabled() != null ? 1 : 0);
        java.util.function.IntSupplier height = () -> SWITCHES_Y + rows.getAsInt() * SWITCH_STEP + 24;
        String key = "edit." + spec.key();
        return Window.of(key, DimensionalTranslate.EDIT_CONNECTION.getComponent(), W, height.getAsInt())
                .opensAtTop(0)
                .sizeWhen((gw, gh) -> new Window.Size(W, height.getAsInt()))
                .refreshWhen(hasChunk::getAsBoolean)
                .content(panel -> {
                    int x = FIELD_X;
                    panel.paint(c -> {
                        c.graphics().item(spec.icon(), x, 4);
                        c.scrollingPanelText(spec.title(), x + 20, 4, FIELD_W - 22, DfStyle.TEXT);
                        c.scrollingPanelText(spec.position(), x + 20, 14, FIELD_W - 22, DfStyle.TEXT_MUTED);
                        c.fill(x, 25, x + FIELD_W, 26, (c.theme().headingColor() & 0x00FFFFFF) | 0x80000000);
                    });
                    panel.reuse("name", () -> Field.text(name).maxLength(TileDimensionalDevice.MAX_MACHINE_NAME_LENGTH)
                            .label(Component.literal(DimensionalTranslate.NAME.get() + ": ")).size(FIELD_W, 12), x, 30);
                    panel.reuse("priority", () -> Field.text(priority).filter(t -> t.matches("-?\\d*")).maxLength(5)
                            .label(Component.literal(DimensionalTranslate.PRIORITY.get() + ": ")).size(FIELD_W, 12), x, 48);
                    panel.reuse("limit", () -> Field.text(limit).digits().maxLength(15)
                            .label(Component.literal(DimensionalTranslate.TRANSFER_LIMIT.get() + ": ")).size(FIELD_W, 12), x, 66);
                    int sx = W - FIELD_X - DfStyle.SWITCH_WIDTH, row = 0;
                    row(panel, DimensionalTranslate.DISABLE_LIMIT, row++, sx, Bind.of(() -> bypass[0], on -> bypass[0] = on));
                    if (hasChunk.getAsBoolean()) {
                        row(panel, DimensionalTranslate.CHUNK_LOADING, row++, sx, Bind.of(() -> chunk[0], on -> chunk[0] = on));
                    }
                    if (spec.enabled() != null) {
                        row(panel, DimensionalTranslate.TESLA_TARGET_POWERED, row, sx, Bind.of(() -> enabled[0], on -> enabled[0] = on));
                    }
                    int by = height.getAsInt() - 18;
                    panel.add(Button.text(DimensionalTranslate.CANCEL.getComponent(), () -> screen.closeWindow(key)).size(48, 12), W / 2 - 52, by);
                    panel.add(Button.text(DimensionalTranslate.APPLY.getComponent(), () -> {
                        CompoundTag tag = new CompoundTag();
                        tag.putString(spec.nameKey(), name.get().strip());
                        tag.putInt(DimensionalConstants.PRIORITY, Math.clamp((int) Math.max(Integer.MIN_VALUE,
                                Math.min(parse(priority.get(), true), Integer.MAX_VALUE)), TransferHandler.PRI_USER_MIN, TransferHandler.PRI_USER_MAX));
                        tag.putLong(DimensionalConstants.LIMIT, parse(limit.get(), false));
                        tag.putBoolean(DimensionalConstants.DISABLE_LIMIT, bypass[0]);
                        if (hasChunk.getAsBoolean()) tag.putBoolean(DimensionalConstants.FORCED_LOADING, chunk[0]);
                        if (spec.enabled() != null) tag.putBoolean(TileTeslaBroadcaster.TARGET_ENABLED, enabled[0]);
                        spec.apply().accept(tag);
                        screen.closeWindow(key);
                    }).size(48, 12), W / 2 + 4, by);
                });
    }

    private static void row(steelframe.api.screen.Panel panel, DimensionalTranslate label, int row, int switchX, Bind<Boolean> value) {
        int y = SWITCHES_Y + row * SWITCH_STEP;
        panel.paint(c -> c.scrollingPanelText(label.get(), FIELD_X, y, FIELD_W - DfStyle.SWITCH_WIDTH - 6, DfStyle.TEXT));
        panel.add(Toggle.of(value), switchX, y - 3);
    }

    private static long parse(String text, boolean negatives) {
        try {
            long value = Long.parseLong(text);
            return negatives ? value : Math.max(value, 0);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
