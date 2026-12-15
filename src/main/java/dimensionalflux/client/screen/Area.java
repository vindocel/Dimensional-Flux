package dimensionalflux.client.screen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import steelframe.api.paint.Canvas;
import steelframe.api.style.Style;
import steelframe.api.widget.Widget;
import steelframe.api.widget.WidgetState;

/**
 * A region of a window the mod paints itself (read-outs, rankings, machine histories), with the mouse position in the
 * window's coordinates, a tooltip the painter sets while it paints, and optional wheel and click handling.
 */
final class Area extends Widget<Area> {

    /** Paints the area; {@code mouseX}/{@code mouseY} are in the window's coordinates, -1 when the mouse is elsewhere. */
    interface Painter {
        void paint(Area area, Canvas canvas, int mouseX, int mouseY);
    }

    interface Wheel {
        boolean scroll(double mouseX, double mouseY, double amount);
    }

    interface Click {
        boolean press(double mouseX, double mouseY, int button);
    }

    private final Painter painter;
    private final List<Component> tip = new ArrayList<>();
    private Wheel wheel = (x, y, amount) -> false;
    private Click click = (x, y, button) -> false;

    Area(int width, int height, Painter painter) {
        super(width, height);
        this.painter = painter;
        tooltip(() -> List.copyOf(tip));
    }

    Area onScroll(Wheel value) {
        wheel = value;
        return this;
    }

    Area onClick(Click value) {
        click = value;
        return this;
    }

    /** Sets the tooltip shown this frame. */
    void tip(List<Component> lines) {
        tip.clear();
        tip.addAll(lines);
    }

    @Override
    protected void paint(Canvas c, Style style, WidgetState state, int mouseX, int mouseY) {
        tip.clear();
        painter.paint(this, c, state.hovered() ? mouseX : -1, state.hovered() ? mouseY : -1);
    }

    @Override
    protected boolean focusable() {
        return false;
    }

    @Override
    protected boolean onScroll(double mouseX, double mouseY, double amount) {
        return wheel.scroll(mouseX, mouseY, amount);
    }

    @Override
    protected boolean onPress(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        return click.press(event.x(), event.y(), event.button());
    }
}
