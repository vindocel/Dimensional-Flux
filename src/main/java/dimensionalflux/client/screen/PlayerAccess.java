package dimensionalflux.client.screen;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.NetworkMember;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.ResponseNotice;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.register.ClientMessages;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import steelframe.api.bind.Bind;
import steelframe.api.screen.Panel;
import steelframe.api.screen.Window;
import steelframe.api.widget.Button;
import steelframe.api.widget.Field;
import steelframe.api.widget.Toggle;

/**
 * Player Access: what one player may do on the network, as three switches (allow access, block access, Admin) and two
 * actions (inventory charging, make owner, armed by pressing Shift twice). The block outranks everything: while it is on
 * the other controls freeze. Admin, block, ownership and inventory charging need a Dimensional Controller on the
 * network. A frozen control explains itself in its tooltip, and a change the server refuses writes the reason at the
 * foot of the window, never in a toast. Inventory charging opens its own window for the player.
 */
final class PlayerAccess {

    private static final int W = 224, X = 12, CONTENT_W = W - 24;
    private static final int ALLOW_ROW = 52, BLOCK_ROW = 71, ADMIN_ROW = 90, DIVIDER_ROW = 108, BUTTON_ROW = 114, BUTTON_H = 18;
    private static final int BUTTON_STEP = BUTTON_H + 5, PENDING_TICKS = 40;

    private final MembersWindow members;
    private final DeviceScreen screen;
    private final NetworkMember snapshot;
    private final UUID player;
    private final int networkID;
    private final String key;
    private final ResponseNotice notice = new ResponseNotice();
    private int pendingTicks;
    private boolean transferPending;
    private String lastState = "";
    // the switches show what was sent until the refreshed member list arrives
    private boolean shownAllow, shownBlock, shownAdmin;

    private PlayerAccess(MembersWindow members, NetworkMember member) {
        this.members = members;
        this.screen = members.screen();
        this.snapshot = member;
        this.player = member.getPlayerUUID();
        this.networkID = members.currentNetwork().getNetworkID();
        this.key = "member_access." + player;
        members.accessWindows.add(key);
        screen.whileOpenReplacing(key, 1, this::tick);
    }

    static Window window(MembersWindow members, NetworkMember member) {
        PlayerAccess access = new PlayerAccess(members, member);
        return Window.of(access.key, DimensionalTranslate.MEMBER_EDIT_TITLE.getComponent(), W, access.height())
                .opensAt(0, DeviceScreen.POPUP_TOP)
                .content(access::content)
                .sizeWhen((w, h) -> new Window.Size(W, access.height()));
    }

    private int noticeRow() {
        return BUTTON_ROW + BUTTON_H + (viewer().canDelete() ? BUTTON_STEP : 0) + 5;
    }

    private int height() {
        int lines = notice.height(Minecraft.getInstance().font, CONTENT_W);
        return noticeRow() + (lines > 0 ? lines + 8 : 5);
    }

    // ---- the state of the player ----

    private DimensionalNetwork network() {
        return members.currentNetwork();
    }

    @Nullable
    private NetworkMember member() {
        return network().getMemberByUUID(player);
    }

    private boolean isBlocked() {
        NetworkMember m = member();
        return m != null && m.isBlocked();
    }

    @Nullable
    private AccessLevel role() {
        NetworkMember m = member();
        return m != null && m.hasRole() ? m.getRole() : null;
    }

    private boolean hasTeamAccess() {
        NetworkMember m = member();
        return m != null ? m.hasTeamAccess() : snapshot.hasTeamAccess();
    }

    private boolean isPublic() {
        return network().getSecurityLevel() == SecurityLevel.PUBLIC;
    }

    private boolean hasAccess() {
        return role() != null || hasTeamAccess() || isPublic();
    }

    private AccessLevel viewer() {
        return network().getPlayerAccess(screen.player());
    }

    private boolean canManage() {
        AccessLevel viewer = viewer();
        if (viewer.canDelete()) return true;
        return viewer.canEdit() && role() != AccessLevel.ADMIN && role() != AccessLevel.OWNER;
    }

    private boolean hasController() {
        return network().hasController();
    }

    private boolean waiting() {
        return pendingTicks > 0;
    }

    private boolean canToggleAllow() {
        return !waiting() && canManage() && !isBlocked() && !hasTeamAccess() && !isPublic() && (role() != AccessLevel.ADMIN || hasController());
    }

    private boolean canToggleBlock() {
        return !waiting() && canManage() && (hasController() || isBlocked());
    }

    private boolean canToggleAdmin() {
        return !waiting() && viewer().canDelete() && hasController() && !isBlocked() && hasAccess();
    }

    private boolean canOpenCharging() {
        return canManage() && hasController() && !isBlocked();
    }

    private boolean canTransfer() {
        return !waiting() && !transferPending && viewer().canDelete() && hasController() && !isBlocked() && hasAccess();
    }

    private void tick() {
        String state = role() + "/" + isBlocked() + "/" + hasTeamAccess() + "/" + isPublic() + "/" + hasController();
        if (!state.equals(lastState)) {
            // the refreshed member list arrived: show what the server kept
            lastState = state;
            pendingTicks = 0;
        } else if (pendingTicks > 0 && --pendingTicks == 0) {
            transferPending = false;
        }
        if (!waiting()) {
            shownAllow = hasAccess();
            shownBlock = isBlocked();
            shownAdmin = role() == AccessLevel.ADMIN;
        }
    }

    // ---- why a control is frozen ----

    @Nullable
    private String commonReason(boolean blockFreezes) {
        if (!viewer().canEdit()) return "gui.dimensionalflux.response.no_permission";
        if (!canManage()) return "gui.dimensionalflux.members.frozen_protected";
        if (!hasController()) return "gui.dimensionalflux.members.frozen_controller";
        if (blockFreezes && isBlocked()) return "gui.dimensionalflux.members.frozen_blocked";
        return null;
    }

    private Component reason(@Nullable String key) {
        return key == null ? Component.empty() : Component.translatable(key);
    }

    private String allowReason() {
        if (!viewer().canEdit()) return "gui.dimensionalflux.response.no_permission";
        if (isBlocked()) return "gui.dimensionalflux.members.frozen_blocked";
        if (hasTeamAccess()) return "gui.dimensionalflux.members.frozen_team";
        if (isPublic()) return "gui.dimensionalflux.members.frozen_public";
        if (!canManage()) return "gui.dimensionalflux.members.frozen_protected";
        if (!hasController()) return "gui.dimensionalflux.members.frozen_controller";
        return null;
    }

    private String adminReason() {
        String common = commonReason(true);
        if (common != null) return common;
        if (!viewer().canDelete()) return "gui.dimensionalflux.members.frozen_owner_only";
        if (!hasAccess()) return "gui.dimensionalflux.members.frozen_no_access";
        return null;
    }

    private String transferReason() {
        String common = commonReason(true);
        if (common != null) return common;
        if (!hasAccess()) return "gui.dimensionalflux.members.frozen_no_access";
        return "gui.dimensionalflux.members.transfer_hint";
    }

    // ---- layout ----

    private void content(Panel panel) {
        tick();
        panel.paint(c -> {
            NetworkMember shown = member() != null ? member() : snapshot;
            int identityY = 9;
            c.glass(X, identityY, CONTENT_W, 35);
            c.icon(DfStyle.Icon.MEMBERS.icon, X + 7, identityY + 10, 0xFFFFFFFF);
            String role = members.roleName(shown);
            int roleWidth = Math.min(c.font().width(role), 75);
            c.scrollingText(shown.getCachedName(), X + 30, identityY + 7, CONTENT_W - roleWidth - 48, c.theme().accent().displayText());
            c.scrollingText(role, X + CONTENT_W - 8 - roleWidth, identityY + 7, roleWidth, c.theme().accent().displayLabel());
            c.scrollingText(members.status(shown), X + 30, identityY + 21, CONTENT_W - 38, c.theme().accent().displayLabel());
            c.fill(X, DIVIDER_ROW, X + CONTENT_W, DIVIDER_ROW + 1, 0x80000000 | (c.theme().headingColor() & 0xFFFFFF));
            int y = noticeRow() + 2;
            for (String line : notice.lines(c.font(), CONTENT_W)) {
                c.panelText(line, X + Math.max(0, (CONTENT_W - c.font().width(line)) / 2), y, 0xFFA82020);
                y += ResponseNotice.LINE;
            }
        });
        int switchX = X + CONTENT_W - DfStyle.SWITCH_WIDTH;
        row(panel, "gui.dimensionalflux.members.allow_access", ALLOW_ROW, switchX, () -> shownAllow, this::canToggleAllow,
                () -> reason(allowReason()), () -> role() != null ? DimensionalConstants.MEMBERSHIP_CANCEL_MEMBERSHIP
                        : DimensionalConstants.MEMBERSHIP_SET_USER, on -> shownAllow = on);
        row(panel, "gui.dimensionalflux.members.block_access", BLOCK_ROW, switchX, () -> shownBlock, this::canToggleBlock,
                () -> reason(commonReason(false)), () -> isBlocked() ? DimensionalConstants.MEMBERSHIP_UNBLOCK
                        : DimensionalConstants.MEMBERSHIP_BLOCK, on -> shownBlock = on);
        row(panel, "gui.dimensionalflux.members.admin", ADMIN_ROW, switchX, () -> shownAdmin, this::canToggleAdmin,
                () -> reason(adminReason()), () -> role() == AccessLevel.ADMIN ? DimensionalConstants.MEMBERSHIP_SET_USER
                        : DimensionalConstants.MEMBERSHIP_SET_ADMIN, on -> shownAdmin = on);
        panel.add(Button.text(Component.translatable("gui.dimensionalflux.wireless.member_title"), () -> {
                    notice.clear();
                    screen.openWindow(PlayerAccess.MemberCharging.window(screen, network(), member() != null ? member() : snapshot));
                }).disabledWhen(() -> !canOpenCharging(), () -> reason(commonReason(true))).size(CONTENT_W, BUTTON_H),
                X, BUTTON_ROW);
        if (viewer().canDelete()) {
            panel.add(Button.text(DimensionalTranslate.TRANSFER_OWNERSHIP.getComponent(), () ->
                    send(DimensionalConstants.MEMBERSHIP_TRANSFER_OWNERSHIP, true))
                    .armWithShift().labelColor(0xFFFF5555)
                    .disabledWhen(() -> !canTransfer(), () -> reason(transferReason()))
                    .size(CONTENT_W, BUTTON_H), X, BUTTON_ROW + BUTTON_STEP);
        }
    }

    private void row(Panel panel, String label, int rowY, int switchX, BooleanSupplier shown, BooleanSupplier enabled,
                     Supplier<Component> frozen, java.util.function.IntSupplier action, java.util.function.Consumer<Boolean> show) {
        int y = rowY;
        panel.add(new RowLabel(() -> Component.translatable(label).getString(),
                () -> enabled.getAsBoolean() ? DfStyle.TEXT : DfStyle.TEXT_MUTED, switchX - X - 6, CONTENT_W, 16)
                .help(() -> enabled.getAsBoolean() ? Component.empty() : frozen.get()), X, y - 4);
        panel.add(Toggle.of(Bind.of(shown::getAsBoolean, on -> {
            show.accept(on);
            send((byte) action.getAsInt());
        })).disabledWhen(() -> !enabled.getAsBoolean(), frozen), switchX, y - 3);
    }

    private void send(int type) {
        send(type, false);
    }

    private void send(int type, boolean transfer) {
        if (screen.network().getNetworkID() != networkID) return;
        transferPending = transfer;
        notice.clear();
        pendingTicks = PENDING_TICKS;
        screen.expect(DimensionalConstants.REQUEST_EDIT_MEMBER, key, this::onAnswer);
        ClientMessages.editMember(screen.token(), network(), player, (byte) type);
    }

    /** A refusal is written at the foot of the window and the switches go back to what the server kept at once. */
    private void onAnswer(int code) {
        boolean transfer = transferPending;
        transferPending = false;
        if (code == DimensionalConstants.RESPONSE_SUCCESS) {
            if (transfer) screen.closeWindow(key);
            return;
        }
        notice.show(code);
        pendingTicks = 0;
        lastState = "";
        tick();
    }

    /** One player's Controller inventory charging; see the window's own description. */
    static final class MemberCharging {

        private static final int TOGGLE_ROW = 46, LIMIT_ROW = 66, APPLY_ROW = 97;
        private static final long DEFAULT_LIMIT = 2000;

        private MemberCharging() {
        }

        /**
         * One player's Controller inventory charging, apart from their role: a switch that allows it and, while on, the
         * FE/t limit with an unlimited button. Applying the inherited values keeps no rule, so the player follows the
         * team again. The window closes once the server accepts the rule; a refusal is written at its foot.
         */
        static Window window(DeviceScreen screen, DimensionalNetwork network, NetworkMember member) {
            UUID player = member.getPlayerUUID();
            String key = "member_charging." + player;
            boolean teamAccess = member.hasTeamAccess();
            var saved = network.getMemberByUUID(player);
            long rule = saved == null ? member.getInventoryLimit() : saved.getInventoryLimit();
            long inherited = WirelessType.isSharing(network.getControllerWirelessMode()) && network.isSharingWithTeam() && teamAccess
                    ? network.getControllerWirelessLimit() : 0;
            long effective = rule == NetworkMember.INHERIT_INVENTORY_LIMIT ? inherited : rule;
            boolean[] allowed = {effective > 0}, unlimited = {effective == Long.MAX_VALUE}, pending = {false};
            Bind<String> limit = Bind.holder(allowed[0] && !unlimited[0] ? Long.toString(effective) : Long.toString(DEFAULT_LIMIT));
            ResponseNotice notice = new ResponseNotice();
            int w = 224, contentW = w - 24;
            java.util.function.LongSupplier value = () -> {
                long chosen;
                if (!allowed[0]) chosen = 0;
                else if (unlimited[0]) chosen = Long.MAX_VALUE;
                else {
                    try {
                        chosen = Long.parseLong(limit.get());
                    } catch (NumberFormatException e) {
                        return Long.MIN_VALUE;
                    }
                    if (chosen <= 0) return Long.MIN_VALUE;
                }
                return chosen == inherited ? NetworkMember.INHERIT_INVENTORY_LIMIT : chosen;
            };
            java.util.function.IntSupplier height = () -> {
                int lines = notice.height(Minecraft.getInstance().font, contentW);
                return (lines > 0 ? APPLY_ROW + 21 + lines + 8 : 125) - 16;
            };
            return Window.of(key, Component.translatable("gui.dimensionalflux.wireless.member_title"), w, height.getAsInt())
                    .opensAt(0, DeviceScreen.POPUP_TOP)
                    .sizeWhen((gw, gh) -> new Window.Size(w, height.getAsInt()))
                    .content(panel -> {
                        panel.paint(c -> {
                            DfStyle.playerFace(c.graphics(), player, X, 8, 12);
                            c.scrollingPanelText(member.getCachedName(), X + 17, 10, contentW - 17, DfStyle.TEXT);
                            c.scrollingPanelText(Component.translatable("gui.dimensionalflux.wireless.member_allow").getString(),
                                    X, TOGGLE_ROW - 16, contentW - DfStyle.SWITCH_WIDTH - 4, DfStyle.TEXT);
                            int y = APPLY_ROW + 21 - 16;
                            for (String line : notice.lines(c.font(), contentW)) {
                                c.panelText(line, X + Math.max(0, (contentW - c.font().width(line)) / 2), y, 0xFFA82020);
                                y += ResponseNotice.LINE;
                            }
                        });
                        panel.add(Toggle.of(Bind.of(() -> allowed[0], on -> {
                            notice.clear();
                            allowed[0] = on;
                        })), X + contentW - DfStyle.SWITCH_WIDTH, TOGGLE_ROW - 3 - 16);
                        panel.add(Field.text(Bind.of(() -> unlimited[0] ? "" : limit.get(), text -> {
                                    if (!unlimited[0]) {
                                        if (!text.equals(limit.get())) notice.clear();
                                        limit.set(text);
                                    }
                                })).digits().maxLength(19).label(Component.literal("FE/t: "))
                                .placeholder(DimensionalTranslate.UNLIMITED.getComponent())
                                .visibleWhen(() -> allowed[0])
                                .disabledWhen(() -> unlimited[0], DimensionalTranslate.UNLIMITED.getComponent())
                                .size(contentW - 20, 16), X, LIMIT_ROW - 16);
                        panel.add(Button.icon(DfStyle.Icon.INFINITY.icon, () -> {
                                    notice.clear();
                                    unlimited[0] = !unlimited[0];
                                }).activeWhen(() -> unlimited[0]).visibleWhen(() -> allowed[0])
                                .tooltip(() -> java.util.List.of(Component.translatable(unlimited[0]
                                        ? "gui.dimensionalflux.wireless.set_limited" : "gui.dimensionalflux.wireless.set_unlimited")))
                                .size(16, 16), X + contentW - 16, LIMIT_ROW - 16);
                        panel.add(Button.text(DimensionalTranslate.APPLY.getComponent(), () -> {
                                    if (screen.network().getNetworkID() != network.getNetworkID()) return;
                                    notice.clear();
                                    pending[0] = true;
                                    screen.expect(DimensionalConstants.REQUEST_MEMBER_CHARGING, key, code -> {
                                        pending[0] = false;
                                        if (code == DimensionalConstants.RESPONSE_SUCCESS) screen.closeWindow(key);
                                        else notice.show(code);
                                    });
                                    ClientMessages.editMemberCharging(screen.token(), network, player, value.getAsLong());
                                }).disabledWhen(() -> pending[0] || value.getAsLong() < NetworkMember.INHERIT_INVENTORY_LIMIT,
                                        Component.empty())
                                .size(70, 16), X + (contentW - 70) / 2, APPLY_ROW - 16);
                    });
        }
    }
}
