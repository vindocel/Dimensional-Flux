package dimensionalflux.client.gui.popup;

import com.mojang.blaze3d.platform.InputConstants;
import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.NetworkMember;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.ResponseNotice;
import dimensionalflux.client.gui.SteelframePaint;
import dimensionalflux.client.gui.basic.GuiButtonCore;
import dimensionalflux.client.gui.basic.GuiPopupCore;
import dimensionalflux.client.gui.basic.GuiTabCore;
import dimensionalflux.client.gui.button.SimpleButton;
import dimensionalflux.client.gui.button.SwitchButton;
import dimensionalflux.client.gui.tab.GuiTabMembers;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.register.ClientMessages;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Player Access: what one player may do on the network, as three switches (allow access, block access, Admin) and two
 * actions (inventory charging, make owner). The block outranks everything: while it is on the other controls freeze.
 * Admin, block, ownership and inventory charging need a Dimensional Controller on the network. The server checks
 * every change again; the window only shows what it would accept, and why not: a frozen control explains itself in
 * its tooltip, and a change the server refuses writes the reason at the foot of the window, never in a toast.
 */
public class PopupMemberEdit extends GuiPopupCore<GuiTabCore> {

    private static final int WIDTH = 224;
    private static final int INSET = 12;
    private static final int BUTTON_HEIGHT = 18;
    private static final int ALLOW_ROW = 68;
    private static final int BLOCK_ROW = 87;
    private static final int ADMIN_ROW = 106;
    private static final int DIVIDER_ROW = 124;
    private static final int BUTTON_ROW = 130;
    /** Each action button has a full-width row of its own, so long labels fit in every language. */
    private static final int BUTTON_STEP = BUTTON_HEIGHT + 5;
    /** Ticks a sent change keeps its switch waiting for the refreshed member list. */
    private static final int PENDING_TICKS = 40;

    private final GuiTabMembers membersTab;
    private final NetworkMember snapshot;
    private final UUID player;
    private final int networkID;
    private SwitchButton mAllow;
    private SwitchButton mBlock;
    private SwitchButton mAdmin;
    private SimpleButton mInventory;
    private SimpleButton mTransferOwnership;
    private int transferShiftPresses;
    private int pendingTicks;
    /** A transfer of ownership was sent: the window closes once the server accepts it. */
    private boolean transferPending;
    private final ResponseNotice notice = new ResponseNotice();

    public PopupMemberEdit(GuiTabCore host, GuiTabMembers membersTab, NetworkMember member) {
        super(host);
        this.membersTab = membersTab;
        this.snapshot = member;
        this.player = member.getPlayerUUID();
        networkID = membersTab.getNetwork().getNetworkID();
    }

    public boolean isFor(int networkId, UUID target) {
        return networkID == networkId && player.equals(target);
    }

    @Override
    protected boolean cascadeOnOpen() {
        return true;
    }

    @Override
    protected String windowTitle() {
        return DimensionalTranslate.MEMBER_EDIT_TITLE.get();
    }

    @Override
    protected int windowWidth() {
        return WIDTH;
    }

    @Override
    protected int windowHeight() {
        int notice = this.notice.height(font, WIDTH - 2 * INSET);
        return noticeRow() + (notice > 0 ? notice + 8 : 5);
    }

    /** Below the last action button: where a refusal of the server is written. */
    private int noticeRow() {
        return BUTTON_ROW + BUTTON_HEIGHT + (mHost.getAccessLevel().canDelete() ? BUTTON_STEP : 0) + 5;
    }

    // ---- the state of the player, refreshed with every member list ----

    private DimensionalNetwork network() {
        return membersTab.getNetwork();
    }

    /** The newest entry of the player; null once they hold nothing on the network and are offline. */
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

    /** Access apart from a block: an individual role, the shared team or a public network. */
    private boolean hasAccess() {
        return role() != null || hasTeamAccess() || isPublic();
    }

    private AccessLevel viewer() {
        return mHost.getAccessLevel();
    }

    /** Whether the viewer may manage this player at all: Admins only manage players without an Admin role. */
    private boolean canManage() {
        AccessLevel viewer = viewer();
        if (viewer.canDelete()) return true;
        return viewer.canEdit() && role() != AccessLevel.ADMIN && role() != AccessLevel.OWNER;
    }

    private boolean hasController() {
        return network().hasController();
    }

    // ---- what each control accepts ----

    private boolean canToggleAllow() {
        return canManage() && !isBlocked() && !hasTeamAccess() && !isPublic()
                && (role() != AccessLevel.ADMIN || hasController());
    }

    /** Blocking needs a Controller; lifting a block does not, so nobody stays locked out. */
    private boolean canToggleBlock() {
        return canManage() && (hasController() || isBlocked());
    }

    private boolean canToggleAdmin() {
        return viewer().canDelete() && hasController() && !isBlocked() && hasAccess();
    }

    private boolean canOpenCharging() {
        return canManage() && hasController() && !isBlocked();
    }

    private boolean canTransfer() {
        return viewer().canDelete() && hasController() && !isBlocked() && hasAccess();
    }

    @Override
    public void init() {
        super.init();
        int x = winLeft() + INSET;
        int y = winTop();
        int switchX = winLeft() + WIDTH - INSET - DfStyle.SWITCH_WIDTH;
        mAllow = new SwitchButton(this, switchX, y + ALLOW_ROW - 3, false);
        mBlock = new SwitchButton(this, switchX, y + BLOCK_ROW - 3, false);
        mAdmin = new SwitchButton(this, switchX, y + ADMIN_ROW - 3, false);
        mButtons.add(mAllow);
        mButtons.add(mBlock);
        mButtons.add(mAdmin);
        int buttonWidth = WIDTH - 2 * INSET;
        mInventory = button(x, y + BUTTON_ROW, buttonWidth,
                Component.translatable("gui.dimensionalflux.wireless.member_title").getString(), 0xFFFFFFFF);
        mTransferOwnership = viewer().canDelete() ? button(x, y + BUTTON_ROW + BUTTON_STEP, buttonWidth,
                DimensionalTranslate.TRANSFER_OWNERSHIP.get(), 0xFFFF5555) : null;
        syncControls();
    }

    private SimpleButton button(int x, int y, int width, String label, int color) {
        var button = new SimpleButton(this, x, y, width, BUTTON_HEIGHT, label, color);
        mButtons.add(button);
        return button;
    }

    private void syncControls() {
        if (mAllow == null) return;
        String state = stateKey();
        if (!state.equals(lastState)) {
            // the refreshed member list arrived: show what the server kept
            lastState = state;
            pendingTicks = 0;
        }
        boolean waiting = pendingTicks > 0;
        if (!waiting) {
            mAllow.setChecked(hasAccess());
            mBlock.setChecked(isBlocked());
            mAdmin.setChecked(role() == AccessLevel.ADMIN);
        }
        mAllow.setClickable(!waiting && canToggleAllow());
        mBlock.setClickable(!waiting && canToggleBlock());
        mAdmin.setClickable(!waiting && canToggleAdmin());
        mInventory.setClickable(canOpenCharging());
        if (mTransferOwnership != null) {
            mTransferOwnership.setClickable(!waiting && !transferPending && transferShiftPresses >= 2 && canTransfer());
        }
    }

    private String lastState = "";

    private String stateKey() {
        return role() + "/" + isBlocked() + "/" + hasTeamAccess() + "/" + isPublic() + "/" + hasController();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (pendingTicks > 0 && --pendingTicks == 0) transferPending = false;
        syncControls();
    }

    // ---- drawing ----

    @Override
    public void drawBackgroundLayer(@Nonnull GuiGraphicsExtractor gr, int mouseX, int mouseY, float deltaTicks) {
        super.drawBackgroundLayer(gr, mouseX, mouseY, deltaTicks);
        int x = winLeft() + INSET;
        int y = winTop();
        int width = WIDTH - 2 * INSET;
        int identityY = y + 25;
        NetworkMember shown = member() != null ? member() : snapshot;

        DfStyle.glass(gr, x, identityY, width, 35);
        DfStyle.icon(gr, DfStyle.Icon.MEMBERS, x + 7, identityY + 10, 16, 0xFFFFFFFF);
        String role = membersTab.memberRoleName(shown);
        int roleWidth = Math.min(font.width(role), 75);
        DfStyle.scrollingText(gr, font, shown.getCachedName(), x + 30, identityY + 7,
                width - roleWidth - 48, DfStyle.screenTextColor());
        DfStyle.scrollingText(gr, font, role, x + width - 8 - roleWidth, identityY + 7,
                roleWidth, DfStyle.screenLabelColor());
        DfStyle.scrollingText(gr, font, membersTab.memberStatus(shown), x + 30, identityY + 21,
                width - 38, DfStyle.screenLabelColor());

        int labelWidth = mAllow.x - x - 6;
        row(gr, "gui.dimensionalflux.members.allow_access", x, y + ALLOW_ROW, labelWidth, mAllow.isClickable());
        row(gr, "gui.dimensionalflux.members.block_access", x, y + BLOCK_ROW, labelWidth, mBlock.isClickable());
        row(gr, "gui.dimensionalflux.members.admin", x, y + ADMIN_ROW, labelWidth, mAdmin.isClickable());
        SteelframePaint.fill(gr, x, y + DIVIDER_ROW, x + width, y + DIVIDER_ROW + 1,
                0x80000000 | (DfStyle.statAccent() & 0xFFFFFF));
        notice.drawOnPanel(gr, font, x, y + noticeRow() + 2, width);
    }

    private void row(GuiGraphicsExtractor gr, String key, int x, int y, int width, boolean active) {
        DfStyle.scrollingPanelText(gr, font, Component.translatable(key).getString(), x, y, width,
                active ? DfStyle.TEXT : DfStyle.TEXT_MUTED);
    }

    @Override
    public void drawForegroundLayer(@Nonnull GuiGraphicsExtractor gr, int mouseX, int mouseY, float deltaTicks) {
        super.drawForegroundLayer(gr, mouseX, mouseY, deltaTicks);
        String reason = frozenReason(mouseX, mouseY);
        if (reason != null) {
            gr.setTooltipForNextFrame(font, font.split(Component.translatable(reason), 200), mouseX, mouseY);
        }
    }

    /** Over a frozen control or its label: the translation key that says why it is frozen. */
    @Nullable
    private String frozenReason(int mouseX, int mouseY) {
        int left = winLeft() + INSET;
        if (overRow(mAllow, left, mouseX, mouseY) && !mAllow.isClickable()) {
            if (!viewer().canEdit()) return "gui.dimensionalflux.response.no_permission";
            if (isBlocked()) return "gui.dimensionalflux.members.frozen_blocked";
            if (hasTeamAccess()) return "gui.dimensionalflux.members.frozen_team";
            if (isPublic()) return "gui.dimensionalflux.members.frozen_public";
            if (!canManage()) return "gui.dimensionalflux.members.frozen_protected";
            if (!hasController()) return "gui.dimensionalflux.members.frozen_controller";
            return null;
        }
        if (overRow(mBlock, left, mouseX, mouseY) && !mBlock.isClickable()) {
            return commonReason(false);
        }
        if (overRow(mAdmin, left, mouseX, mouseY) && !mAdmin.isClickable()) {
            String common = commonReason(true);
            if (common != null) return common;
            if (!viewer().canDelete()) return "gui.dimensionalflux.members.frozen_owner_only";
            if (!hasAccess()) return "gui.dimensionalflux.members.frozen_no_access";
            return null;
        }
        if (mInventory.isMouseHovered(mouseX, mouseY) && !mInventory.isClickable()) {
            return commonReason(true);
        }
        if (mTransferOwnership != null && mTransferOwnership.isMouseHovered(mouseX, mouseY)
                && !mTransferOwnership.isClickable()) {
            String common = commonReason(true);
            if (common != null) return common;
            if (!hasAccess()) return "gui.dimensionalflux.members.frozen_no_access";
            return "gui.dimensionalflux.members.transfer_hint";
        }
        return null;
    }

    /** The reasons every control but Allow shares, in order of precedence. */
    @Nullable
    private String commonReason(boolean blockFreezes) {
        if (!viewer().canEdit()) return "gui.dimensionalflux.response.no_permission";
        if (!canManage()) return "gui.dimensionalflux.members.frozen_protected";
        if (!hasController()) return "gui.dimensionalflux.members.frozen_controller";
        if (blockFreezes && isBlocked()) return "gui.dimensionalflux.members.frozen_blocked";
        return null;
    }

    private static boolean overRow(SwitchButton button, int left, int mouseX, int mouseY) {
        return mouseX >= left && mouseX < button.x + button.width && mouseY >= button.y - 2
                && mouseY < button.y + button.height + 2;
    }

    // ---- actions ----

    @Override
    public void onButtonClicked(GuiButtonCore button, int mouseX, int mouseY, int mouseButton) {
        super.onButtonClicked(button, mouseX, mouseY, mouseButton);
        if (mouseButton != InputConstants.MOUSE_BUTTON_LEFT || !button.isClickable() ||
                mHost.getNetwork().getNetworkID() != networkID) return;
        notice.clear();

        if (button == mInventory) {
            var existing = mHost.findPopup(popup -> popup instanceof PopupMemberCharging charging
                    && charging.isFor(networkID, player));
            if (existing != null) mHost.focusPopup(existing);
            else mHost.openPopup(new PopupMemberCharging(mHost, member() != null ? member() : snapshot));
            return;
        }

        byte type;
        if (button == mAllow) {
            type = role() != null ? DimensionalConstants.MEMBERSHIP_CANCEL_MEMBERSHIP
                    : DimensionalConstants.MEMBERSHIP_SET_USER;
        } else if (button == mBlock) {
            type = isBlocked() ? DimensionalConstants.MEMBERSHIP_UNBLOCK : DimensionalConstants.MEMBERSHIP_BLOCK;
        } else if (button == mAdmin) {
            type = role() == AccessLevel.ADMIN ? DimensionalConstants.MEMBERSHIP_SET_USER
                    : DimensionalConstants.MEMBERSHIP_SET_ADMIN;
        } else if (button == mTransferOwnership) {
            type = DimensionalConstants.MEMBERSHIP_TRANSFER_OWNERSHIP;
        } else {
            return;
        }
        pendingTicks = PENDING_TICKS;
        expectResponse(DimensionalConstants.REQUEST_EDIT_MEMBER, this::onEditResponse);
        ClientMessages.editMember(mHost.getToken(), mHost.getNetwork(), player, type);
        if (button == mTransferOwnership) {
            // the window closes once the server accepts: the viewer is then no longer the owner
            transferPending = true;
            transferShiftPresses = 0;
            syncControls();
            return;
        }
        if (button instanceof SwitchButton toggle) {
            toggle.toggle();
        }
        mAllow.setClickable(false);
        mBlock.setClickable(false);
        mAdmin.setClickable(false);
    }

    /**
     * The answer to a change of this window. A refusal is written at the foot of the window and the switches go back
     * to what the server kept at once, so nothing stays waiting.
     */
    private void onEditResponse(int code) {
        if (pendingTicks == 0) return;
        boolean transfer = transferPending;
        transferPending = false;
        if (code == DimensionalConstants.RESPONSE_SUCCESS) {
            if (transfer) mHost.closePopup(this);
            return;
        }
        notice.show(code);
        pendingTicks = 0;
        syncControls();
    }

    @Override
    public boolean keyPressed(@Nonnull KeyEvent event) {
        if (mTransferOwnership != null) {
            if (event.key() == InputConstants.KEY_LSHIFT || event.key() == InputConstants.KEY_RSHIFT) {
                transferShiftPresses++;
            } else {
                transferShiftPresses = 0;
            }
            syncControls();
        }
        return super.keyPressed(event);
    }
}
