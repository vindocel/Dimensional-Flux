package dimensionalflux.client.screen;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import steelframe.api.paint.Canvas;
import steelframe.api.style.Style;
import steelframe.api.widget.Widget;
import steelframe.api.widget.WidgetState;

/**
 * The label of a settings row in panel text that scrolls inside its cell; hovering anywhere on the row shows its help,
 * wrapped, as the Dimensional Flux settings rows do.
 */
final class RowLabel extends Widget<RowLabel> {

    private final Supplier<String> text;
    private final IntSupplier color;
    private final int textWidth;

    RowLabel(Supplier<String> text, IntSupplier color, int textWidth, int rowWidth, int rowHeight) {
        super(rowWidth, rowHeight);
        this.text = text;
        this.color = color;
        this.textWidth = textWidth;
    }

    /** The help shown over the row, wrapped to 180 pixels. */
    RowLabel help(Supplier<Component> help) {
        return tooltip(() -> {
            var font = Minecraft.getInstance().font;
            return font.getSplitter().splitLines(help.get(), 180, net.minecraft.network.chat.Style.EMPTY).stream()
                    //? if >=26.4.1 {
                    /*.map(line -> (Component) Component.literal(line.getString(Integer.MAX_VALUE))).toList();
                    *///?} else {
                    .map(line -> (Component) Component.literal(line.getString())).toList();
                    //?}
        });
    }

    @Override
    protected void paint(Canvas c, Style style, WidgetState state, int mouseX, int mouseY) {
        c.scrollingPanelText(text.get(), x, y + 4, textWidth, color.getAsInt());
    }

    @Override
    protected boolean focusable() {
        return false;
    }
}
