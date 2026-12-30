package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.gui.EnumNetworkColor;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.client.ClientCache;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.util.NetworkNames;
import dimensionalflux.register.ClientMessages;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import steelframe.api.bind.Bind;
import steelframe.api.screen.ColorPicker;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;
import steelframe.api.widget.ColorSwatches;
import steelframe.api.widget.Cycle;
import steelframe.api.widget.Field;

/**
 * The network form, used to create a network, to change the linked one (Network Options) and to edit another network
 * from Network Selection: name, security (with a password for a password-protected network) and color, from the palette
 * or the color picker. Create starts with a private white network named after the player and opens Network Selection
 * once the network exists. Network Options sends the changes with Apply and deletes with the trash button, armed by
 * pressing Shift twice; its Distribution button switches between priority and sharing by demand.
 */
final class NetworkFormWindow {

    private enum Purpose { CREATE, EDIT, EDITOR }

    private static final int W = 224, H = 173, X = 12, CONTENT_W = W - 24, ACTION_Y = 147, ACTION_H = 16;
    private static final int PALETTE_Y = 107, PALETTE_W = EnumNetworkColor.PER_ROW * ColorSwatches.STEP_X - 1;
    private static final SecurityLevel[] SECURITY_CHOICES = {SecurityLevel.PUBLIC, SecurityLevel.PRIVATE, SecurityLevel.ENCRYPTED};

    private final DeviceScreen screen;
    private final Purpose purpose;
    private final @Nullable Integer target;
    private final String key;
    // the draft
    private final Bind<String> name, password = Bind.holder("");
    private SecurityLevel security;
    private int color;
    private boolean shareByDemand;
    /** Apply waits for a change; Create can be sent with its starting values. */
    private boolean changed;
    private boolean sent;

    private NetworkFormWindow(DeviceScreen screen, Purpose purpose, @Nullable Integer target) {
        this.screen = screen;
        this.purpose = purpose;
        this.target = target;
        this.key = switch (purpose) {
            case CREATE -> "create";
            case EDIT -> "setting";
            case EDITOR -> "network_editor." + target;
        };
        if (purpose == Purpose.CREATE) {
            security = SecurityLevel.PRIVATE;
            color = EnumNetworkColor.WHITE.getRGB();
            name = Bind.holder(DimensionalTranslate.PLAYERS_NETWORK.format(screen.player().getGameProfile().name()));
            changed = true;
        } else {
            DimensionalNetwork network = network();
            security = network.getSecurityLevel();
            color = network.getNetworkColor() & 0xFFFFFF;
            shareByDemand = network.isShareByDemand();
            name = Bind.holder(network.getNetworkName());
        }
        name.set(name.get());
        screen.onResponse(DimensionalConstants.REQUEST_CREATE_NETWORK, key, this::onCreateAnswer);
        screen.onResponse(DimensionalConstants.REQUEST_EDIT_NETWORK, key, code -> {
            sent = false;
            if (code == DimensionalConstants.RESPONSE_REJECT) screen.closeWindow(key);
        });
        screen.onResponse(DimensionalConstants.REQUEST_DELETE_NETWORK, key, code -> {
            if (purpose != Purpose.CREATE && !ClientCache.getNetwork(network().getNetworkID()).isValid()) screen.closeWindow(key);
        });
    }

    static Window create(DeviceScreen screen) {
        return new NetworkFormWindow(screen, Purpose.CREATE, null).window(EnumNavigationTab.TAB_CREATE);
    }

    static Window edit(DeviceScreen screen) {
        return new NetworkFormWindow(screen, Purpose.EDIT, null).window(EnumNavigationTab.TAB_SETTING);
    }

    /** Another network's options, opened from its row in Network Selection. */
    static Window editor(DeviceScreen screen, int networkId) {
        return new NetworkFormWindow(screen, Purpose.EDITOR, networkId).window(EnumNavigationTab.TAB_SETTING);
    }

    private DimensionalNetwork network() {
        return target != null ? ClientCache.getNetwork(target) : screen.network();
    }

    /** Network Options has nothing to show without a linked network. */
    private boolean hasForm() {
        return purpose == Purpose.CREATE || network().isValid();
    }

    private Window window(EnumNavigationTab tab) {
        Window window = Window.of(key, Component.literal(tab.getTranslatedName()), W, H)
                .opensAtTop(DeviceScreen.TAB_WINDOW_TOP)
                .content(this::content)
                .sizeWhen((w, h) -> hasForm() ? new Window.Size(W, H) : Prompt.size(EnumNavigationTab.TAB_SELECTION))
                .refreshWhen(this::hasForm)
                .onClose(() -> screen.closeWindow(key + ".color"));
        // the forms are filled and closed: no pin button (the author, 2026-12-13)
        return window;
    }

    private void content(Panel panel) {
        if (!hasForm()) {
            Prompt.build(screen, panel, DimensionalTranslate.ERROR_NO_SELECTED, EnumNavigationTab.TAB_SELECTION);
            return;
        }
        panel.reuse("name", () -> Field.text(Bind.of(name::get, text -> {
                    name.set(text);
                    changed = true;
                })).maxLength(DimensionalNetwork.MAX_NETWORK_NAME_LENGTH)
                .label(Component.literal(DimensionalTranslate.NETWORK_NAME.get() + ": ")).size(CONTENT_W, 15), X, 7);
        int choiceW = (CONTENT_W - 8) / SECURITY_CHOICES.length;
        for (int i = 0; i < SECURITY_CHOICES.length; i++) {
            SecurityLevel level = SECURITY_CHOICES[i];
            Component label = level == SecurityLevel.ENCRYPTED ? DimensionalTranslate.NETWORK_WITH_PASSWORD.getComponent()
                    : Component.literal(level.getName());
            panel.add(Button.text(label, () -> {
                security = level;
                changed = true;
            }).activeWhen(() -> security == level).size(choiceW, 18), X + i * (choiceW + 4), 40);
        }
        panel.reuse("password", () -> Field.text(Bind.of(password::get, text -> {
                    password.set(text);
                    changed = true;
                })).masked().filter(text -> text.isEmpty() || !NetworkNames.isBadPassword(text))
                .maxLength(DimensionalNetwork.MAX_PASSWORD_LENGTH)
                .label(Component.literal(DimensionalTranslate.NETWORK_PASSWORD.get() + ": "))
                .visibleWhen(() -> security == SecurityLevel.ENCRYPTED).size(CONTENT_W, 15), X, 75);
        panel.paint(c -> {
            c.scrollingPanelText(DimensionalTranslate.NETWORK_SECURITY.get(), X, 28, CONTENT_W, DfStyle.TEXT);
            DimensionalTranslate hint = switch (security) {
                case PUBLIC -> DimensionalTranslate.NETWORK_PUBLIC_HINT;
                case PRIVATE -> DimensionalTranslate.NETWORK_PRIVATE_HINT;
                case ENCRYPTED -> purpose != Purpose.CREATE && network().getSecurityLevel() == SecurityLevel.ENCRYPTED
                        ? DimensionalTranslate.NETWORK_KEEP_PASSWORD_HINT : DimensionalTranslate.NETWORK_PASSWORD_HINT;
            };
            c.scrollingPanelText(hint.get(), X, 62, CONTENT_W, DfStyle.TEXT);
            c.scrollingPanelText(DimensionalTranslate.NETWORK_COLOR.get(), X, 95, CONTENT_W, DfStyle.TEXT);
            // the chosen color and its hex code beside the palette
            int previewX = X + PALETTE_W + 6, previewW = X + CONTENT_W - previewX;
            c.glass(previewX, PALETTE_Y, previewW, 14);
            c.fill(previewX + 3, PALETTE_Y + 3, previewX + 11, PALETTE_Y + 11, 0xFF000000 | color);
            c.scrollingText(String.format(Locale.ROOT, "#%06X", color), previewX + 15, PALETTE_Y + 3, previewW - 18,
                    c.theme().accent().displayText());
        });
        Bind<Integer> chosen = Bind.of(() -> color, this::setColor);
        panel.add(ColorSwatches.of(chosen).onRightClick(rgb -> openPicker()), X, PALETTE_Y);
        panel.add(Button.text(DimensionalTranslate.NETWORK_CUSTOMIZE_COLOR.getComponent(), this::openPicker)
                .size(CONTENT_W - PALETTE_W - 6, 17), X + PALETTE_W + 6, PALETTE_Y + 16);
        Button submit;
        if (purpose == Purpose.CREATE) {
            submit = Button.text(DimensionalTranslate.CREATE.getComponent(), this::submit);
        } else {
            panel.add(Button.icon(DfStyle.Icon.TRASH.icon, () -> screen.requestNetworkDeletion(network()))
                    .armWithShift().iconColor(0xFFFF5555)
                    .tooltip(DimensionalTranslate.DELETE_NETWORK.makeComponent().withStyle(ChatFormatting.RED),
                            DimensionalTranslate.DOUBLE_SHIFT.makeComponent().withStyle(ChatFormatting.GRAY))
                    .size(ACTION_H, ACTION_H), X, ACTION_Y);
            int from = X + ACTION_H + 4, to = X + CONTENT_W - 76 - 4;
            // the distribution button as the mod drew it: the mode on the left, a "›" on the right; both clicks switch
            int bw = to - from;
            panel.add(new Area(bw, ACTION_H, (area, c, mx, my) -> {
                boolean hovered = mx >= 0;
                int press = DfStyle.button(c.graphics(), from, ACTION_Y, bw, ACTION_H, hovered, false, false);
                String mode = (shareByDemand ? DimensionalTranslate.DISTRIBUTION_SHARE : DimensionalTranslate.DISTRIBUTION_PRIORITY).get();
                c.scrollingText(mode, from + 5, ACTION_Y + (ACTION_H - 8) / 2 + press, bw - 16, 0xFFFFFFFF);
                c.text("\u203A", from + bw - 9, ACTION_Y + (ACTION_H - 8) / 2 + press, 0xFFFFFFFF);
                if (hovered) area.tip(c.font().split(DimensionalTranslate.DISTRIBUTION.makeComponent().append(": ")
                        .append(DimensionalTranslate.DISTRIBUTION_HELP.makeComponent()), 200).stream()
                        .map(line -> (Component) Component.literal(toPlain(line))).toList());
            }).onClick((mx, my, button) -> {
                if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT
                        && button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) return false;
                DfStyle.playClick();
                shareByDemand = !shareByDemand;
                changed = true;
                return true;
            }), from, ACTION_Y);
            submit = Button.text(DimensionalTranslate.APPLY.getComponent(), this::submit);
        }
        panel.add(submit.disabledWhen(() -> !canSubmit(), Component.empty()).size(76, ACTION_H), X + CONTENT_W - 76, ACTION_Y);
    }

    private static String toPlain(net.minecraft.util.FormattedCharSequence line) {
        StringBuilder text = new StringBuilder();
        line.accept((index, style, codePoint) -> {
            text.appendCodePoint(codePoint);
            return true;
        });
        return text.toString();
    }

    private void setColor(int rgb) {
        if ((rgb & 0xFFFFFF) != color) {
            color = rgb & 0xFFFFFF;
            changed = true;
        }
    }

    private void openPicker() {
        screen.openWindow(ColorPicker.window(key + ".color", () -> color, this::setColor).opensAt(0, DeviceScreen.POPUP_TOP));
    }

    /**
     * The form can be sent with a name, and with a password when the network becomes password-protected (Network
     * Options keeps the old password when the network already had one).
     */
    private boolean canSubmit() {
        if (sent || !changed || name.get().isEmpty()) return false;
        boolean needsPassword = security == SecurityLevel.ENCRYPTED
                && (purpose == Purpose.CREATE || network().getSecurityLevel() != SecurityLevel.ENCRYPTED);
        return !needsPassword || !password.get().isEmpty();
    }

    private void submit() {
        if (purpose == Purpose.CREATE) {
            ClientMessages.createNetwork(screen.token(), name.get(), color, security, password.get());
        } else {
            ClientMessages.editNetwork(screen.token(), network(), name.get(), color, security, password.get(), shareByDemand);
            changed = false;
        }
        sent = true;
    }

    private void onCreateAnswer(int code) {
        if (purpose != Purpose.CREATE) return;
        sent = false;
        if (code == DimensionalConstants.RESPONSE_SUCCESS) {
            // the new network: close the form and its picker, and show the networks
            screen.closeWindow(key + ".color");
            screen.closeWindow(key);
            screen.open(EnumNavigationTab.TAB_SELECTION);
        }
    }
}
