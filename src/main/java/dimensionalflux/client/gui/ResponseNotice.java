package dimensionalflux.client.gui;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if <26.4.1 {
import net.minecraft.network.chat.FormattedText;
//?}
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Why the server refused the last request of a screen, written inside that screen for a few seconds instead of a
 * toast. It clears on the next action of the screen or when its time runs out.
 */
public final class ResponseNotice {
    /** How long a refusal stays written. */
    private static final long SHOW_MILLIS = 6000;
    /** Line height of the wrapped text on a panel. */
    public static final int LINE = 10;
    /** A deep red on the light panel; {@link DfStyle#onPanel} brightens it on the dark panel. */
    private static final int PANEL_COLOR = 0xFFA82020;
    /** A light red that reads on every glass hue. */
    public static final int GLASS_COLOR = 0xFFFFB4AA;

    @Nullable
    private String text;
    private long until;

    /** The text of a refusal, or null for an answer that is not one. */
    @Nullable
    public static String reason(int code) {
        if (code < DimensionalConstants.RESPONSE_REJECT) return null;
        if (code == DimensionalConstants.RESPONSE_NO_PERMISSION) return DimensionalTranslate.NO_PERMISSION.get();
        DimensionalTranslate message = DimensionalTranslate.fromResponseCode(code);
        return (message != null ? message : DimensionalTranslate.REJECT).get();
    }

    /** Shows the reason of {@code code}; returns false, leaving the notice as it was, when the answer is no refusal. */
    public boolean show(int code) {
        String reason = reason(code);
        if (reason == null) return false;
        text = "⚠ " + reason;
        until = Util.getMillis() + SHOW_MILLIS;
        return true;
    }

    public void clear() {
        text = null;
    }

    /** The shown text, or null once it is cleared or its time ran out. */
    @Nullable
    public String text() {
        if (text != null && Util.getMillis() > until) text = null;
        return text;
    }

    /** The shown text wrapped to {@code width}; empty while nothing is shown. */
    public List<String> lines(@Nullable Font font, int width) {
        String shown = text();
        if (shown == null || font == null) return List.of();
        //? if >=26.4.1 {
        /*return font.getSplitter().splitLines(shown, width, Style.EMPTY).stream().map(t -> t.getString(Integer.MAX_VALUE)).toList();
        *///?} else {
        return font.getSplitter().splitLines(shown, width, Style.EMPTY).stream().map(FormattedText::getString).toList();
        //?}
    }

    /** The height the wrapped text takes on a panel, 0 while nothing is shown. */
    public int height(@Nullable Font font, int width) {
        int lines = lines(font, width).size();
        return lines == 0 ? 0 : lines * LINE;
    }

    /** Draws the wrapped text on a light or dark panel, centered in {@code width}. */
    public void drawOnPanel(GuiGraphicsExtractor gr, Font font, int x, int y, int width) {
        for (String line : lines(font, width)) {
            DfStyle.text(gr, font, line, x + Math.max(0, (width - font.width(line)) / 2), y, PANEL_COLOR);
            y += LINE;
        }
    }
}
