package dimensionalflux.client.screen;

import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import steelframe.api.icon.Icon;
import steelframe.api.paint.Canvas;
import steelframe.api.style.Style;
import steelframe.api.widget.Widget;
import steelframe.api.widget.WidgetState;

/**
 * A bare icon that acts as a button, without a frame (the unlink icon of Network Selection): light grey, white under the
 * mouse, dark grey while disabled; its hint shows above it.
 */
final class IconLink extends Widget<IconLink> {

    private final Icon icon;
    private final Component hint;
    private final Runnable action;

    IconLink(Icon icon, Component hint, Runnable action) {
        super(icon.width(), icon.height());
        this.icon = icon;
        this.hint = hint;
        this.action = action;
    }

    @Override
    protected void paint(Canvas c, Style style, WidgetState state, int mouseX, int mouseY) {
        int tint = state.disabled() ? 0xFF595959 : state.showsHover() ? 0xFFFFFFFF : 0xFFB3B3B3;
        c.icon(icon, x, y + (state.showsPress() ? 1 : 0), tint);
        if (state.showsHover()) {
            String text = hint.getString();
            c.shadowedText(text, x + width / 2 - c.font().width(text) / 2, y - 9, 0xFFFFFFFF);
        }
    }

    @Override
    protected boolean onPress(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
        dimensionalflux.client.gui.DfStyle.playClick();
        action.run();
        return true;
    }

    @Override
    protected boolean onActivate() {
        action.run();
        return true;
    }
}
