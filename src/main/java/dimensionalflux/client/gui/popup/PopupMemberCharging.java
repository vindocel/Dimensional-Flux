package dimensionalflux.client.gui.popup;

import com.mojang.blaze3d.platform.InputConstants;
import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.NetworkMember;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.ResponseNotice;
import dimensionalflux.client.gui.basic.GuiButtonCore;
import dimensionalflux.client.gui.basic.GuiPopupCore;
import dimensionalflux.client.gui.basic.GuiTabCore;
import dimensionalflux.client.gui.button.DimensionalEditBox;
import dimensionalflux.client.gui.button.SimpleButton;
import dimensionalflux.client.gui.button.SwitchButton;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.register.ClientMessages;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/**
 * One player's Controller inventory charging, apart from their network role: a switch that allows it and, while on,
 * the FE/t limit with an unlimited button, laid out like the Charge Items tab. A player without a rule of their own
 * opens with what they would inherit: the team limit while team inventory charging is on and they are on the shared
 * team, off otherwise. Applying the inherited values keeps no rule, so the player follows the team again; any other
 * value is saved as the player's own rule (off is 0 FE/t). The window closes once the server accepts the rule; a
 * refusal is written at its foot instead of a toast and the window stays open with the draft.
 */
final class PopupMemberCharging extends GuiPopupCore<GuiTabCore> {
    private static final int TOGGLE_ROW = 46;
    private static final int LIMIT_ROW = 66;
    private static final int APPLY_ROW = 97;
    private static final long DEFAULT_LIMIT = 2000;
    /** Ticks Apply waits for the answer of the server before it can be pressed again. */
    private static final int PENDING_TICKS = 40;

    private final DimensionalNetwork network;
    private final UUID player;
    private final String name;
    private final boolean teamAccess;
    private SwitchButton allow;
    private DimensionalEditBox limit;
    private GuiButtonCore unlimitedButton;
    private SimpleButton apply;
    private boolean allowed;
    private boolean unlimited;
    private String draftLimit;
    private int pendingTicks;
    private final ResponseNotice notice = new ResponseNotice();

    PopupMemberCharging(GuiTabCore host, NetworkMember member) {
        super(host);
        network = host.getNetwork();
        player = member.getPlayerUUID();
        name = member.getCachedName();
        teamAccess = member.hasTeamAccess();
        var saved = network.getMemberByUUID(player);
        long rule = saved == null ? member.getInventoryLimit() : saved.getInventoryLimit();
        long effective = rule == NetworkMember.INHERIT_INVENTORY_LIMIT ? inheritedLimit() : rule;
        allowed = effective > 0;
        unlimited = effective == Long.MAX_VALUE;
        draftLimit = allowed && !unlimited ? Long.toString(effective) : Long.toString(DEFAULT_LIMIT);
    }

    boolean isFor(int networkId, UUID target) {
        return network.getNetworkID() == networkId && player.equals(target);
    }

    @Override
    protected boolean cascadeOnOpen() {
        return true;
    }

    /** What the player gets without a rule of their own: the team limit through team inventory charging, or nothing. */
    private long inheritedLimit() {
        boolean teamCharging = WirelessType.isSharing(network.getControllerWirelessMode()) && network.isSharingWithTeam();
        return teamCharging && teamAccess ? network.getControllerWirelessLimit() : 0;
    }

    @Override
    protected String windowTitle() {
        return Component.translatable("gui.dimensionalflux.wireless.member_title").getString();
    }

    /** As wide as Player Access, so the labels fit in every language. */
    @Override
    protected int windowWidth() {
        return 224;
    }

    @Override
    protected int windowHeight() {
        int notice = this.notice.height(font, windowWidth() - 24);
        return notice > 0 ? APPLY_ROW + 21 + notice + 8 : 125;
    }

    @Override
    public void init() {
        super.init();
        int x = winLeft() + 12;
        int width = windowWidth() - 24;
        int y = winTop();
        allow = new SwitchButton(this, x + width - DfStyle.SWITCH_WIDTH, y + TOGGLE_ROW - 3, allowed);
        apply = new SimpleButton(this, x + (width - 70) / 2, y + APPLY_ROW, 70, 16, DimensionalTranslate.APPLY.get());
        mButtons.add(allow);
        limit = DimensionalEditBox.create("FE/t: ", font, x, y + LIMIT_ROW, width - 20, 16).setDigitsOnly();
        limit.setMaxLength(19);
        limit.setMaxValue(Long.MAX_VALUE - 1);
        limit.setValue(unlimited ? "" : draftLimit);
        limit.setResponder(value -> {
            if (!unlimited && !value.equals(draftLimit)) notice.clear();
            if (!unlimited) draftLimit = value;
            syncControls();
        });
        addRenderableWidget(limit);
        unlimitedButton = new GuiButtonCore(this, x + width - 16, y + LIMIT_ROW, 16, 16) {
            @Override
            protected void drawButton(GuiGraphicsExtractor gr, int mouseX, int mouseY, float deltaTicks) {
                if (!allowed) return;
                boolean hovered = isMouseHovered(mouseX, mouseY);
                DfStyle.button(gr, x, y, width, height, hovered && isClickable(), unlimited, !isClickable());
                DfStyle.icon(gr, DfStyle.Icon.INFINITY, x + 4, y + 4, isClickable() ? 0xFFFFFFFF : 0xFF8A9499);
                if (hovered) {
                    gr.setTooltipForNextFrame(font, Component.translatable(unlimited
                            ? "gui.dimensionalflux.wireless.set_limited" : "gui.dimensionalflux.wireless.set_unlimited"),
                            mouseX, mouseY);
                }
            }
        };
        mButtons.add(unlimitedButton);
        mButtons.add(apply);
        syncControls();
    }

    /** The rule to send: the inherited marker when the draft equals what the player would inherit. */
    private long value() {
        long chosen;
        if (!allowed) {
            chosen = 0;
        } else if (unlimited) {
            chosen = Long.MAX_VALUE;
        } else {
            try {
                chosen = limit.getValidLong();
            } catch (NumberFormatException e) {
                return Long.MIN_VALUE;
            }
            if (chosen <= 0) return Long.MIN_VALUE;
        }
        return chosen == inheritedLimit() ? NetworkMember.INHERIT_INVENTORY_LIMIT : chosen;
    }

    private void syncControls() {
        allow.setChecked(allowed);
        // the limit row shows only while charging is allowed
        limit.visible = allowed;
        limit.setEditable(allowed && !unlimited);
        limit.active = allowed && !unlimited;
        // the unlimited button belongs to the limit row: it is shown and clickable only with it
        unlimitedButton.setClickable(allowed);
        apply.setClickable(pendingTicks == 0 && value() >= NetworkMember.INHERIT_INVENTORY_LIMIT);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (pendingTicks > 0 && --pendingTicks == 0) syncControls();
    }

    /** The answer to Apply: accepted closes the window, a refusal is written below Apply. */
    private void onApplyResponse(int code) {
        if (pendingTicks == 0) return;
        pendingTicks = 0;
        if (code == DimensionalConstants.RESPONSE_SUCCESS) {
            mHost.closePopup(this);
            return;
        }
        notice.show(code);
        syncControls();
    }

    @Override
    public void drawForegroundLayer(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.drawForegroundLayer(graphics, mouseX, mouseY, partialTick);
        int x = winLeft() + 12;
        int width = windowWidth() - 24;
        DfStyle.playerFace(graphics, player, x, winTop() + 24, 12);
        DfStyle.scrollingPanelText(graphics, font, name, x + 17, winTop() + 26, width - 17, DfStyle.TEXT);
        DfStyle.scrollingPanelText(graphics, font,
                Component.translatable("gui.dimensionalflux.wireless.member_allow").getString(),
                x, winTop() + TOGGLE_ROW, allow.x - x - 4, DfStyle.TEXT);
        if (allowed && unlimited) {
            limit.drawPlaceholder(graphics, DimensionalTranslate.UNLIMITED.get(), DfStyle.screenLabelColor());
        }
        notice.drawOnPanel(graphics, font, x, winTop() + APPLY_ROW + 21, width);
    }

    @Override
    public void onButtonClicked(GuiButtonCore button, int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != InputConstants.MOUSE_BUTTON_LEFT || !button.isClickable()) return;
        super.onButtonClicked(button, mouseX, mouseY, mouseButton);
        notice.clear();
        if (button == allow) {
            allowed = !allowed;
        } else if (button == unlimitedButton) {
            unlimited = !unlimited;
            limit.setValue(unlimited ? "" : draftLimit);
        } else if (button == apply && mHost.getNetwork().getNetworkID() == network.getNetworkID()) {
            pendingTicks = PENDING_TICKS;
            expectResponse(DimensionalConstants.REQUEST_MEMBER_CHARGING, this::onApplyResponse);
            ClientMessages.editMemberCharging(mHost.getToken(), network, player, value());
        }
        syncControls();
    }
}
