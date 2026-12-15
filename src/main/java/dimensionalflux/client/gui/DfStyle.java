package dimensionalflux.client.gui;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;
import steelframe.api.icon.Icons;
import steelframe.api.paint.Canvas;
import steelframe.api.style.Style;
import steelframe.api.style.Styles;
import steelframe.api.theme.Accent;
import steelframe.api.theme.Theme;
import steelframe.api.widget.WidgetState;

/**
 * The Dimensional Flux side of the Steelframe screen style, which Steelframe Lib draws: the screens keep one
 * {@link Theme} (the light or dark look, the accent of the linked network and, while a backup network helps, the backup
 * color on the right half of each window) and every panel, ear, glass display, button, switch, selector, field, row,
 * text and icon is painted by the library's {@link Canvas} and {@link Styles#STEELFRAME}, through its own render
 * pipelines. The sizes below are the Dimensional Flux layout; the library supplies the look.
 */
public final class DfStyle {

    /** Width of the metal band outside the panel. */
    public static final int BAND = Canvas.BAND;
    /** Width of a side tab ear, band included, and of the square button it holds. */
    public static final int TAB_SIZE = Canvas.EAR;
    public static final int TAB_BUTTON = 20;
    /** Left edge of a left tab button inside its ear (a right tab mirrors it). */
    public static final int TAB_BUTTON_LEFT = 5;
    /** Vertical distance between stacked tab buttons. */
    public static final int TAB_STEP = 24;

    public static final int SWITCH_WIDTH = 31;
    public static final int SWITCH_HEIGHT = 14;

    /** Standard for every highlight and edit button: native artwork with room for the button frame. */
    public static final int ACTION_BUTTON_SIZE = 12;
    public static final int ACTION_ICON_SIZE = 8;
    public static final int ACTION_ICON_INSET = (ACTION_BUTTON_SIZE - ACTION_ICON_SIZE) / 2;

    /** Text on the light panel. */
    public static final int TEXT = Theme.TEXT;
    public static final int TEXT_MUTED = Theme.TEXT_MUTED;
    /** Text on the dark panel. */
    public static final int TEXT_DARK = Theme.TEXT_DARK;
    public static final int PANEL = Theme.PANEL;

    /** Text of the glass displays in the default accent. */
    public static final int SCREEN_TEXT = 0xFF52D9DB;
    public static final int SCREEN_LABEL = 0xFF5E9CA8;

    private static final Style STYLE = Styles.STEELFRAME;
    private static final int TOGGLE_OUTLINE = 0xFF303B42, TOGGLE_TRACK = 0xFF29363D;
    private static final int KNOB_EDGE = 0xFF3E4A50, KNOB_SHINE = 0xFFD3DDE0, KNOB_TOP = 0xFFF2F5F4, KNOB_FILL = 0xFFB2BFC5;

    private DfStyle() {
    }

    // ---- theme -----------------------------------------------------------------------------------------------------

    /** Accents are derived once per color and kept: the screens set their accent every frame. */
    private static final Map<Integer, Accent> ACCENTS = new HashMap<>();
    private static Theme sTheme = Theme.LIGHT;
    // the canvas of the frame being drawn, kept while the graphics, font and theme stay the same
    private static @Nullable Canvas sCanvas;
    private static @Nullable GuiGraphicsExtractor sCanvasGraphics;
    private static @Nullable Font sCanvasFont;

    private static Accent accent(int rgb) {
        if (rgb < 0) {
            return Accent.DEFAULT;
        }
        return ACCENTS.computeIfAbsent(rgb & 0xFFFFFF, Accent::of);
    }

    private static void setTheme(Theme theme) {
        if (!theme.equals(sTheme)) {
            sTheme = theme;
            sCanvas = null;
        }
    }

    /** The theme the screens are drawn in now. */
    public static Theme theme() {
        return sTheme;
    }

    /**
     * Follows the network color ({@code 0xRRGGBB}), or the default teal when {@code rgb} is negative; clears the backup
     * split, so call {@link #setBackupBand} after it.
     */
    public static void setAccent(int rgb) {
        setTheme(sTheme.withAccent(accent(rgb)).withSplit(null));
    }

    /**
     * While a backup network helps the device of the open screen, every window is split down the middle: the left half
     * keeps the network color and the right half takes the backup color ({@code rgb}), with its band, its side tab
     * ears and the buttons, switches and fields drawn on it. Call after {@link #setAccent}; a negative {@code rgb}
     * draws everything in the network color.
     */
    public static void setBackupBand(int rgb) {
        setTheme(sTheme.withSplit(rgb < 0 ? null : accent(rgb)));
    }

    /** Sets the look of the screen being drawn; the device screens set it every frame from the player's settings. */
    public static void setDark(boolean dark) {
        setTheme(sTheme.withDark(dark));
    }

    public static boolean isDark() {
        return sTheme.dark();
    }

    /** The library canvas for {@code g} in the current theme, with the game's font. */
    public static Canvas canvas(GuiGraphicsExtractor g) {
        return canvas(g, Minecraft.getInstance().font);
    }

    /** The library canvas for {@code g} in the current theme, writing with {@code font}. */
    public static Canvas canvas(GuiGraphicsExtractor g, Font font) {
        Canvas canvas = sCanvas;
        if (canvas == null || sCanvasGraphics != g || sCanvasFont != font) {
            canvas = Canvas.of(g, font, sTheme);
            sCanvas = canvas;
            sCanvasGraphics = g;
            sCanvasFont = font;
        }
        return canvas;
    }

    // ---- colors ----------------------------------------------------------------------------------------------------

    /** Text of the glass displays, in the network hue. */
    public static int screenTextColor() {
        return sTheme.accent().displayText();
    }

    /** Labels of the glass displays, in the network hue. */
    public static int screenLabelColor() {
        return sTheme.accent().displayLabel();
    }

    /** Axis lines on the glass displays, in the network hue. */
    public static int screenLineColor() {
        return sTheme.accent().displayLine();
    }

    /** Darkest color of the glass, for dark wells such as the 3D preview. */
    public static int glassRim() {
        return 0xFF000000 | sTheme.accent().glassRim();
    }

    /** Accent of the hover outline and of selected list rows. */
    public static int accentHover() {
        return sTheme.accent().hover();
    }

    /** Accent for lines and highlights inside a glass display. */
    public static int screenAccent() {
        return sTheme.accent().displayAccent();
    }

    /**
     * Ink in the network color for text drawn over a gauge on the panel: a deep shade of the color in the light look and
     * a bright one in the dark look. Grey, black and white networks keep the panel text color.
     */
    public static int networkInk(int rgb) {
        return 0xFF000000 | sTheme.ink(rgb);
    }

    /** Equal RGB mixture, with an opaque result and each channel rounded to the nearest integer. */
    public static int mixNetworkColors(int first, int second) {
        int red = ((first >> 16 & 255) + (second >> 16 & 255) + 1) / 2;
        int green = ((first >> 8 & 255) + (second >> 8 & 255) + 1) / 2;
        int blue = ((first & 255) + (second & 255) + 1) / 2;
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    /** A chrome color in the current look: neutral colors darken in the dark look, saturated ones keep their color. */
    public static int chrome(int argb) {
        return sTheme.chrome(argb);
    }

    /** Text color that stays readable on the panel of the current look. */
    public static int onPanel(int color) {
        return sTheme.readable(color);
    }

    /** Swaps light formatting colors for darker ones that read on the light panel. */
    public static String forPanel(String text) {
        return sTheme.readable(text);
    }

    // ---- primitives ------------------------------------------------------------------------------------------------

    /** A filled rectangle from (x0, y0) to (x1, y1) in exactly {@code color}, through the library's pipelines. */
    public static void fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color) {
        canvas(g).fill(x0, y0, x1, y1, color);
    }

    /** One line of text at native size in exactly {@code color}, with or without the game's drop shadow. */
    public static void paintText(GuiGraphicsExtractor g, Font font, @Nullable String text, int x, int y, int color, boolean shadow) {
        if (shadow) {
            canvas(g, font).shadowedText(text, x, y, color);
        } else {
            canvas(g, font).text(text, x, y, color);
        }
    }

    /** One line of text at native size in exactly {@code color}, with or without the game's drop shadow. */
    public static void paintText(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, boolean shadow) {
        if (shadow) {
            canvas(g, font).shadowedText(text, x, y, color);
        } else {
            canvas(g, font).text(text, x, y, color);
        }
    }

    /** One laid-out line of text at native size in exactly {@code color}, without shadow. */
    public static void paintText(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        canvas(g, font).text(text, x, y, color);
    }

    /** Text with the game's drop shadow, centered on {@code centerX}. */
    public static void centeredPaintText(GuiGraphicsExtractor g, Font font, String text, int centerX, int y, int color) {
        canvas(g, font).shadowedText(text, centerX - font.width(text) / 2, y, color);
    }

    // ---- glass displays --------------------------------------------------------------------------------------------

    /** A glass display sunk into the panel, in the hue of the network. */
    public static void glass(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        canvas(g).glass(x, y, w, h);
    }

    /** A glass display whose inset edge is drawn in shades of the glass itself (the configurator HUD). */
    public static void glassInOwnHue(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        canvas(g).glassInOwnHue(x, y, w, h);
    }

    /** Text inside a glass display, without shadow. */
    public static void screenText(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        canvas(g, font).text(text, x, y, color);
    }

    // ---- icons -----------------------------------------------------------------------------------------------------

    /** The library icons the Dimensional Flux screens use, by their Dimensional Flux names. */
    public enum Icon {
        HOME(Icons.HOME), SELECTION(Icons.LIST_SELECT), WIRELESS(Icons.WIRELESS), CONNECTIONS(Icons.CONNECTIONS),
        STATISTICS(Icons.STATISTICS), MEMBERS(Icons.MEMBERS), SETTINGS(Icons.SETTINGS), CREATE(Icons.CREATE),
        AREA(Icons.AREA), CLOSE(Icons.CLOSE), EDIT(Icons.EDIT), SELECT_OFF(Icons.SELECT_OFF), SELECT_ON(Icons.SELECT_ON),
        DISCONNECT(Icons.DISCONNECT), LOCK(Icons.LOCK), LOCK_OPEN(Icons.LOCK_OPEN), TRASH(Icons.TRASH),
        NETWORK_SETTINGS(Icons.SETTINGS_SLIDERS), HIGHLIGHT(Icons.HIGHLIGHT), MACHINES(Icons.MACHINES), USER(Icons.USER),
        INFINITY(Icons.INFINITY), BACKUP_LINK(Icons.BACKUP_LINK), REDSTONE_IGNORE(Icons.REDSTONE_IGNORE),
        REDSTONE_WITH_SIGNAL(Icons.REDSTONE_WITH_SIGNAL), REDSTONE_WITHOUT_SIGNAL(Icons.REDSTONE_WITHOUT_SIGNAL);

        public final steelframe.api.icon.Icon icon;
        public final int size;

        Icon(steelframe.api.icon.Icon icon) {
            this.icon = icon;
            this.size = icon.width();
        }
    }

    /** Draws an icon at its own size. */
    public static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int color) {
        canvas(g).icon(icon.icon, x, y, color);
    }

    /** Draws an icon in a {@code size} square: at native size, or a whole multiple of it, tinted with color. */
    public static void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int size, int color) {
        steelframe.api.icon.Icon art = icon.icon;
        if (size == art.width() && size == art.height()) {
            canvas(g).icon(art, x, y, color);
            return;
        }
        int scale = Math.max(1, size / Math.max(art.width(), art.height()));
        int width = art.width() * scale, height = art.height() * scale;
        canvas(g).texture(art.texture(), x + (size - width) / 2, y + (size - height) / 2, width, height, 0, 0,
                art.width(), art.height(), art.width(), art.height(), color);
    }

    public static boolean isActionIcon(Icon icon) {
        return icon == Icon.HIGHLIGHT || icon == Icon.EDIT;
    }

    /** Highlight/edit controls share their frame, native icon size, and padding across all device screens. */
    public static void actionButton(GuiGraphicsExtractor g, Icon icon, int x, int y,
                                    boolean hovered, boolean active, boolean disabled) {
        int press = button(g, x, y, ACTION_BUTTON_SIZE, ACTION_BUTTON_SIZE, hovered, active, disabled);
        icon(g, icon, x + ACTION_ICON_INSET, y + ACTION_ICON_INSET + press, ACTION_ICON_SIZE,
                disabled ? 0xFF8A9499 : 0xFFFFFFFF);
    }

    // ---- rows ------------------------------------------------------------------------------------------------------

    /** Row of a list (networks, connections, members): a thin outline in the row color over a faint wash of it. */
    public static void listRow(GuiGraphicsExtractor g, int x, int y, int width, int height, int color) {
        STYLE.listRow(canvas(g), x, y, width, height, color, WidgetState.NORMAL);
    }

    /** A network entry keeps its own color, independent of the linked network's screen accent. */
    public static void networkRow(GuiGraphicsExtractor g, int x, int y, int width, int height,
                                  dimensionalflux.common.connection.DimensionalNetwork network) {
        int color = network.getNetworkColor();
        listRow(g, x, y, width, height, color);
        // An opaque stripe keeps dark colors and small differences visible beside the faint row background.
        fill(g, x + 1, y + 1, x + 3, y + height - 1, 0xFF000000 | (color & 0xFFFFFF));
    }

    /** The vanilla button click, played for every Dimensional Flux button when button sounds are enabled. */
    public static void playClick() {
        if (dimensionalflux.DimensionalConfig.enableButtonSound) {
            Minecraft.getInstance().getSoundManager().play(
                    net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    // ---- frame -----------------------------------------------------------------------------------------------------

    /** The light panel at (x, y, width, height) with the riveted metal band around it. */
    public static void panel(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        canvas(g).panel(x, y, width, height);
    }

    /**
     * Metal ear {@link #TAB_SIZE} wide and {@code height} tall at (x, y) that holds stacked side tabs. Draw it after the
     * panel.
     */
    public static void ear(GuiGraphicsExtractor g, int x, int y, int height, boolean leftSide) {
        canvas(g).ear(x, y, height, leftSide);
    }

    /** Left edge of the button of a tab whose ear starts at {@code earX}. */
    public static int tabButtonX(int earX, boolean leftSide) {
        return earX + (leftSide ? TAB_BUTTON_LEFT : TAB_SIZE - TAB_BUTTON_LEFT - TAB_BUTTON);
    }

    // ---- controls --------------------------------------------------------------------------------------------------

    // The left mouse button held down on a screen, where it went down (screen pixels): a control under that point that
    // is still hovered is drawn pressed until the button is released, as the library's components are.
    private static boolean sPressing;
    private static double sPressX, sPressY;

    /** The left mouse button went down at (x, y) on a screen. */
    public static void mousePressed(double x, double y) {
        sPressing = true;
        sPressX = x;
        sPressY = y;
    }

    /** The left mouse button was released. */
    public static void mouseReleased() {
        sPressing = false;
    }

    /**
     * Whether a hovered control at (x, y, width, height) is being pressed: the mouse went down on it and is still held.
     * The rectangle is turned into screen pixels with the current pose, so it also works in moved windows.
     */
    public static boolean pressed(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean hovered) {
        if (!sPressing || !hovered) return false;
        var from = g.pose().transformPosition(x, y, new org.joml.Vector2f());
        var to = g.pose().transformPosition(x + width, y + height, new org.joml.Vector2f());
        return sPressX >= Math.min(from.x, to.x) && sPressX < Math.max(from.x, to.x)
                && sPressY >= Math.min(from.y, to.y) && sPressY < Math.max(from.y, to.y);
    }

    private static WidgetState state(GuiGraphicsExtractor g, int x, int y, int width, int height,
                                     boolean hovered, boolean active, boolean disabled) {
        return new WidgetState(hovered, !disabled && pressed(g, x, y, width, height, hovered), active, false, disabled);
    }

    /**
     * Every button: dark outline (accent when hovered), light border (grey when disabled), slate or accent fill; while
     * the mouse holds it down it looks pressed in.
     *
     * @return how many pixels the button's content moves down while it is pressed (0 or 1)
     */
    public static int button(GuiGraphicsExtractor g, int x, int y, int width, int height,
                             boolean hovered, boolean active, boolean disabled) {
        WidgetState state = state(g, x, y, width, height, hovered, active, disabled);
        STYLE.button(canvas(g), x, y, width, height, state);
        return STYLE.pressOffset(state);
    }

    /** On/off switch, 31x14: the knob sits on the left when off and on the right, after a lit block, when on. */
    public static void toggleSwitch(GuiGraphicsExtractor g, int x, int y, boolean on, boolean hovered, boolean disabled) {
        STYLE.toggle(canvas(g), x, y, state(g, x, y, SWITCH_WIDTH, SWITCH_HEIGHT, hovered, on, disabled), null);
    }

    /** Width of a selector of {@code cells} cells, as wide as the switches for two. */
    public static int cellsWidth(int cells) {
        return steelframe.api.style.Metrics.selectorWidth(cells, SWITCH_HEIGHT);
    }

    /** The neutral lit cell (a default choice): {top, left, fill}. */
    private static final int[] NEUTRAL_CELL = {0xFFB5C1C7, 0xFFAEBBC2, 0xFF9EADB5};

    /**
     * A selector of square cells in the switch frame: unlit cells are dark wells; the chosen cell is lit in the network
     * accent when {@code accent} marks it, otherwise in the neutral silver of a default choice.
     */
    public static void selectorCells(GuiGraphicsExtractor g, int x, int y, int selected, boolean[] accent, boolean hovered,
                                     boolean disabled) {
        boolean lit = selected >= 0 && selected < accent.length && accent[selected];
        STYLE.selector(canvas(g), x, y, accent.length, SWITCH_HEIGHT, selected, lit ? null : NEUTRAL_CELL, -1,
                state(g, x, y, cellsWidth(accent.length), SWITCH_HEIGHT, hovered, false, disabled));
    }

    /** Knob of a slider, 8 px wide and {@code height} tall, centered on {@code centerX}. */
    public static void sliderKnob(GuiGraphicsExtractor g, int centerX, int y, int height, boolean hovered) {
        Canvas c = canvas(g);
        int x = centerX - 4;
        c.fillChrome(x - 1, y - 1, x + 9, y + height + 1, hovered ? c.accentAt(x).hover() : TOGGLE_OUTLINE);
        c.fillChrome(x, y, x + 8, y + height, KNOB_FILL);
        c.fillChrome(x + 1, y, x + 7, y + 1, KNOB_TOP);
        c.fillChrome(x + 1, y + 1, x + 2, y + height - 2, KNOB_SHINE);
        c.fillChrome(x, y, x + 1, y + height, KNOB_EDGE);
        c.fillChrome(x, y + height - 1, x + 8, y + height, KNOB_EDGE);
    }

    /** Track of a slider: a dark sunken groove with a lit part up to {@code fillTo}. */
    public static void sliderTrack(GuiGraphicsExtractor g, int x, int y, int width, int fillTo) {
        Canvas c = canvas(g);
        c.fillChrome(x, y, x + width, y + 6, TOGGLE_OUTLINE);
        c.fillChrome(x + 1, y + 1, x + width - 1, y + 5, TOGGLE_TRACK);
        if (fillTo > x + 1) {
            Accent accent = c.accentAt(x);
            c.fillChrome(x + 1, y + 1, Math.min(fillTo, x + width - 1), y + 5, accent.fill());
            c.fillChrome(x + 1, y + 1, Math.min(fillTo, x + width - 1), y + 2, accent.litTop());
        }
    }

    /** Sunken dark field for text input, with light edges at the bottom and right like a Vanilla text box. */
    public static void field(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean focused) {
        canvas(g).field(x, y, width, height, focused);
    }

    /** Value well of a text input: a small glass display sunk into the panel; a focused field takes the accent outline. */
    public static void inputField(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean focused) {
        STYLE.field(canvas(g), x, y, width, height, new WidgetState(false, false, false, focused, false));
    }

    /** Segments of a gauge. */
    public static final int GAUGE_SEGMENTS = steelframe.api.style.Metrics.GAUGE_SEGMENTS;

    /** A gauge of ten segments split by 1 px gaps, the last partial one at half strength. */
    public static void segmentedGauge(GuiGraphicsExtractor g, int x, int y, int w, int h, double fraction, int color, int idle) {
        STYLE.gauge(canvas(g), x, y, w, h, fraction, color, idle);
    }

    /** Sunken inventory-style slot or display well. */
    public static void slot(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        canvas(g).slot(x, y, width, height);
    }

    // ---- text ------------------------------------------------------------------------------------------------------

    /** Native-size text that moves back and forth only when it exceeds its own clipped cell. */
    public static void scrollingText(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width, int color) {
        canvas(g, font).scrollingText(text, x, y, width, color);
    }

    public static int scrollingOffset(int contentWidth, int width) {
        return Canvas.scrollOffset(contentWidth, width);
    }

    public static void playerFace(GuiGraphicsExtractor graphics, java.util.UUID player, int x, int y, int size) {
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(player);
        var skin = info == null ? net.minecraft.client.resources.DefaultPlayerSkin.get(player) : info.getSkin();
        net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(graphics, skin, x, y, size);
    }

    public static void scrollingPanelText(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width, int color) {
        canvas(g, font).scrollingPanelText(text, x, y, width, color);
    }

    public static void scrollingCentered(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width, int color) {
        canvas(g, font).centeredPanelText(text, x, y, width, color);
    }

    /** Text without shadow in a panel-safe color. */
    public static void text(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        canvas(g, font).panelText(text, x, y, color);
    }

    /** Centered text confined to the standard panel's inner width. */
    public static void centered(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        scrollingCentered(g, font, text, x - 76, y, 152, color);
    }

    // ---- statistics lists ------------------------------------------------------------------------------------------
    /** Height of a section heading and of a row of a statistics list. */
    public static final int STAT_HEADING = 15, STAT_ROW = 11;

    /** Color of the section headings of a statistics list. */
    public static int statAccent() {
        return sTheme.headingColor();
    }

    /** A section heading: its name in the accent color over a thin accent line. */
    public static void statHeading(GuiGraphicsExtractor g, Font font, String text, int x, int y, int width) {
        scrollingText(g, font, text, x + 1, y + 4, width - 2, statAccent());
        fill(g, x, y + 13, x + width, y + 14, (statAccent() & 0x00FFFFFF) | 0x80000000);
    }

    /** A row of a statistics list: its label on the left and its value on the right, every second row striped. */
    public static void statRow(GuiGraphicsExtractor g, Font font, String label, String value, int x, int y, int width,
                               boolean stripe) {
        statRow(g, font, label, value, x, y, width, stripe, onPanel(TEXT));
    }

    /** Green of input and generation figures in statistics lists, readable on the light and the dark panel. */
    public static int statInputColor() {
        return sTheme.inputColor();
    }

    /** Red of output and consumption figures in statistics lists, readable on the light and the dark panel. */
    public static int statOutputColor() {
        return sTheme.outputColor();
    }

    /** A row of a statistics list whose value takes its own color, such as green input or red output. */
    public static void statRow(GuiGraphicsExtractor g, Font font, String label, String value, int x, int y, int width,
                               boolean stripe, int valueColor) {
        if (stripe) {
            fill(g, x, y, x + width, y + STAT_ROW, isDark() ? 0x14FFFFFF : 0x14000000);
        }
        int color = onPanel(TEXT);
        int valueWidth = Math.min(font.width(value), (width - 8) / 2);
        scrollingText(g, font, label, x + 3, y + 2, width - valueWidth - 9, color);
        scrollingText(g, font, value, x + width - 2 - valueWidth, y + 2, valueWidth, valueColor);
    }

    /** Panel rectangle of every Dimensional Flux screen, relative to the screen's leftPos and topPos. */
    public static final int PANEL_X = 2, PANEL_Y = 2, PANEL_W = 172, PANEL_H = 170;
}
