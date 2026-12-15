package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.ClientCache;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;

/**
 * What a window shows when it has no network to work on: a glass card with the icon of the tab that solves it, what is
 * missing and what to do, and right under it, as wide as the card, a button that opens that tab. With no network at
 * all the way out is always New Network. The window then takes the standard 180 width and only the height it needs.
 */
final class Prompt {

    static final int X = 12, Y = 18, W = 148, TEXT_W = W - 10, BUTTON_H = 20, GAP = 4;

    private Prompt() {
    }

    /** The tab that solves the empty state: Choose Network when there are networks, New Network otherwise. */
    static EnumNavigationTab tab(EnumNavigationTab wanted) {
        return wanted == EnumNavigationTab.TAB_SELECTION && ClientCache.getAllNetworks().isEmpty()
                ? EnumNavigationTab.TAB_CREATE : wanted;
    }

    private static List<FormattedCharSequence> hint(EnumNavigationTab tab) {
        DimensionalTranslate hint = tab == EnumNavigationTab.TAB_CREATE ? DimensionalTranslate.PROMPT_CREATE_HINT
                : DimensionalTranslate.PROMPT_SELECT_HINT;
        var lines = Minecraft.getInstance().font.split(hint.makeComponent(), TEXT_W);
        return lines.size() > 2 ? lines.subList(0, 2) : lines;
    }

    private static int cardHeight(EnumNavigationTab tab) {
        return 38 + hint(tab).size() * 10;
    }

    /** The window size in the empty state, the bar excluded. */
    static Window.Size size(EnumNavigationTab wanted) {
        return new Window.Size(DfStyle.PANEL_W, Y + cardHeight(tab(wanted)) + GAP + BUTTON_H + 10 - 4);
    }

    /** The card and its button. */
    static void build(DeviceScreen screen, Panel panel, DimensionalTranslate error, EnumNavigationTab wanted) {
        EnumNavigationTab tab = tab(wanted);
        DimensionalTranslate message = tab != wanted ? DimensionalTranslate.ERROR_NO_NETWORK : error;
        var icon = DfStyle.Icon.values()[tab.ordinal()];
        int h = cardHeight(tab);
        panel.paint(c -> {
            var font = c.font();
            c.glass(X, Y, W, h);
            int text = c.theme().accent().displayText(), label = c.theme().accent().displayLabel();
            var lines = hint(tab);
            int contentHeight = (lines.isEmpty() ? 20 : 32 + (lines.size() - 1) * 10) + font.lineHeight;
            int contentY = Y + (h - contentHeight) / 2, centerX = X + W / 2;
            c.icon(icon.icon, centerX - 8, contentY, text);
            String title = message.get();
            int titleWidth = Math.min(font.width(title), TEXT_W);
            c.scrollingText(title, centerX - titleWidth / 2, contentY + 20, titleWidth, text);
            int lineY = contentY + 32;
            for (var line : lines) {
                c.text(line, centerX - font.width(line) / 2, lineY, label);
                lineY += 10;
            }
        });
        panel.add(Button.text(Component.literal(tab.getTranslatedName()), () -> screen.open(tab))
                .withIcon(icon.icon).size(W, BUTTON_H), X, Y + h + GAP);
    }
}
