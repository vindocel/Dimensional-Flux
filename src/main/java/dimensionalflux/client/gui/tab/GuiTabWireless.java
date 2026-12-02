package dimensionalflux.client.gui.tab;

import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.client.gui.basic.GuiButtonCore;
import dimensionalflux.client.gui.basic.GuiTabCore;
import dimensionalflux.client.gui.button.DimensionalEditBox;
import dimensionalflux.client.gui.button.InventoryButton;
import dimensionalflux.client.gui.button.SimpleButton;
import dimensionalflux.client.gui.button.SwitchButton;
import dimensionalflux.common.connection.DimensionalMenu;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import dimensionalflux.register.ClientMessages;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import com.mojang.blaze3d.platform.InputConstants;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class GuiTabWireless extends GuiTabCore {
    private static final int SHARE_ROW_HEIGHT = 18;
    /** Panel height for a player who may not configure charging: only the denial text is shown. */
    private static final int DENIED_HEIGHT = 56;
    private static final int DENIED_TEXT_WIDTH = 148;

    public SimpleButton mApply;
    public int mWirelessMode;
    private DimensionalEditBox mLimit;
    private GuiButtonCore mUnlimited;
    private SwitchButton mShare;
    private Object teamScope;
    private boolean unlimited;
    private boolean dirty;
    private boolean loading;
    private int pendingTicks;
    private int modeNetworkID;

    public GuiTabWireless(@Nonnull DimensionalMenu menu, @Nonnull Player player) {
        super(menu, player);
    }

    @Override
    public EnumNavigationTab getNavigationTab() {
        return EnumNavigationTab.TAB_WIRELESS;
    }

    @Override
    public int panelWidth() { return DfStyle.PANEL_W; }

    @Override
    public int panelHeight() {
        return isDenied() ? DENIED_HEIGHT : DfStyle.PANEL_H + (showsShare() ? SHARE_ROW_HEIGHT : 0);
    }

    /**
     * Whether the viewer may not configure charging here (a plain User): the tab then shows none of its controls,
     * only the denial text. A change of size lays the window out again, so the controls return when access changes.
     */
    private boolean isDenied() {
        return getNetwork().isValid() && !getAccessLevel().canEdit();
    }

    private boolean isTesla() {
        return menu.mProvider instanceof TileTeslaBroadcaster;
    }

    private boolean showsShare() {
        return getNetwork().isValid() && (isTesla() || isController() && getNetwork().isSharingWithTeam());
    }

    private int shareRowOffset() {
        return mShare == null ? 0 : SHARE_ROW_HEIGHT;
    }

    private boolean isController() {
        return menu.mProvider instanceof TileDimensionalDevice device && device.getDeviceType().isController();
    }

    private boolean canChangeShare() {
        return isTesla() ? getAccessLevel().canEdit() : isController() && getAccessLevel().canEdit();
    }

    private Object currentTeamScope() {
        var network = getNetwork();
        return network.getSharedTeam() != null ? network.getSharedTeam() : network.getScoreboardTeam();
    }

    @Override
    @Nullable
    protected EnumNavigationTab emptyStateTab() {
        return getNetwork().isValid() ? null : EnumNavigationTab.TAB_SELECTION;
    }

    @Override
    protected void drawForegroundLayer(GuiGraphicsExtractor gr, int mouseX, int mouseY, float deltaTicks) {
        if (isDenied() || mApply == null && getNetwork().isValid()) {
            // a User sees nothing of the settings, only that the function is not theirs
            var lines = font.split(DimensionalTranslate.NO_PERMISSION.makeComponent(), DENIED_TEXT_WIDTH);
            int lineHeight = font.lineHeight + 1;
            int y = topPos + (DENIED_HEIGHT - lines.size() * lineHeight) / 2 + 1;
            for (var line : lines) {
                var text = new StringBuilder();
                line.accept((index, style, codePoint) -> {
                    text.appendCodePoint(codePoint);
                    return true;
                });
                DfStyle.centered(gr, font, text.toString(), contentLeft(DfStyle.PANEL_W / 2), y, DfStyle.TEXT);
                y += lineHeight;
            }
        } else if (getNetwork().isValid()) {
            renderNetwork(gr, getNetwork().getNetworkName(), getNetwork().getNetworkColor(),
                    contentLeft(12), topPos + 8, 148);
            var scope = menu.mProvider instanceof TileTeslaBroadcaster
                    ? DimensionalTranslate.WIRELESS_LOCAL : DimensionalTranslate.WIRELESS_GLOBAL;
            int shareOffset = shareRowOffset();
            DfStyle.scrollingPanelText(gr, font, scope.get(), contentLeft(12), topPos + 25 + shareOffset,
                    148, DfStyle.statAccent());
            DfStyle.statHeading(gr, font, Component.translatable(isTesla() ? "gui.dimensionalflux.wireless.limit_heading"
                            : "gui.dimensionalflux.wireless.per_player_limit").getString(),
                    contentLeft(12), topPos + 113 + shareOffset, 148);
            if (unlimited) mLimit.drawPlaceholder(gr, DimensionalTranslate.UNLIMITED.get(), DfStyle.screenLabelColor());
            if (mShare != null) {
                var label = Component.translatable(isTesla() ? "gui.dimensionalflux.wireless.share_visitors"
                        : "gui.dimensionalflux.wireless.share_team");
                int labelX = contentLeft(12);
                int labelWidth = mShare.x - labelX - 4;
                DfStyle.scrollingPanelText(gr, font, label.getString(), labelX, mShare.y + 2, labelWidth, DfStyle.TEXT);
                if (mShare.isMouseHovered(mouseX, mouseY)) {
                    gr.setTooltipForNextFrame(font, Component.translatable(isTesla()
                            ? "gui.dimensionalflux.wireless.share_visitors_hint"
                            : "gui.dimensionalflux.wireless.share_team_hint"), mouseX, mouseY);
                }
            }
        } else {
            renderNavigationPrompt(gr, DimensionalTranslate.ERROR_NO_SELECTED, EnumNavigationTab.TAB_SELECTION, mouseX, mouseY);
        }
        super.drawForegroundLayer(gr, mouseX, mouseY, deltaTicks);
    }

    @Override
    public void init() {
        super.init();
        mShare = null;
        mApply = null;
        mLimit = null;
        mUnlimited = null;
        if (!getNetwork().isValid() || isDenied()) return;
        if (showsShare()) {
            mShare = new SwitchButton(this, contentLeft(160 - DfStyle.SWITCH_WIDTH), topPos + 23, false);
            mButtons.add(mShare);
        }
        int shareOffset = shareRowOffset();
        InventoryButton.reloadIcons();
        mButtons.add(new InventoryButton(this, contentLeft(30), topPos + 37 + shareOffset, 16, 52, WirelessType.CURIOS));
        mButtons.add(new InventoryButton(this, contentLeft(78), topPos + 37 + shareOffset, 16, 52, WirelessType.ARMOR));
        mButtons.add(new InventoryButton(this, contentLeft(60), topPos + 73 + shareOffset, 16, 16, WirelessType.MAIN_HAND));
        mButtons.add(new InventoryButton(this, contentLeft(96), topPos + 73 + shareOffset, 16, 16, WirelessType.OFF_HAND));
        mButtons.add(new InventoryButton(this, contentLeft(30), topPos + 91 + shareOffset, 112, 16, WirelessType.HOT_BAR));

        int limitY = topPos + 129 + shareOffset;
        mLimit = DimensionalEditBox.create("FE/t: ", font, contentLeft(12), limitY, 128, 16)
                .setDigitsOnly();
        mLimit.setMaxLength(19);
        mLimit.setMaxValue(Long.MAX_VALUE);
        mLimit.setResponder(value -> {
            if (!loading) dirty = true;
            syncControls();
        });
        addRenderableWidget(mLimit);
        mUnlimited = new GuiButtonCore(this, contentLeft(144), limitY, 16, 16) {
            @Override
            protected void drawButton(GuiGraphicsExtractor gr, int mouseX, int mouseY, float deltaTicks) {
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
        int applyY = topPos + 151 + shareOffset;
        mApply = new SimpleButton(this, contentLeft(44), applyY, 84, 16, DimensionalTranslate.APPLY.get());
        mButtons.add(mUnlimited);
        mButtons.add(mApply);
        if (!dirty && pendingTicks == 0) loadSaved();
        else {
            loading = true;
            mLimit.setValue(unlimited ? "" : Long.toString(draftLimit));
            loading = false;
        }
        syncControls();
    }

    private long draftLimit = Long.MAX_VALUE;

    private int savedMode() {
        return menu.mProvider instanceof TileTeslaBroadcaster tesla
                ? tesla.getWirelessMode() : getNetwork().getControllerWirelessMode();
    }

    private long savedLimit() {
        return menu.mProvider instanceof TileTeslaBroadcaster tesla
                ? tesla.getWirelessLimit() : getNetwork().getControllerWirelessLimit();
    }

    private void loadSaved() {
        loading = true;
        modeNetworkID = getNetwork().getNetworkID();
        teamScope = currentTeamScope();
        mWirelessMode = savedMode();
        draftLimit = savedLimit();
        unlimited = draftLimit == Long.MAX_VALUE;
        mLimit.setValue(unlimited ? "" : Long.toString(draftLimit));
        loading = false;
    }

    private long limitValue() {
        if (unlimited) return Long.MAX_VALUE;
        try {
            return mLimit.getValidLong();
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private void syncControls() {
        if (mApply == null) return;
        boolean canEdit = getNetwork().isValid() && getAccessLevel().canEdit() && pendingTicks == 0;
        Object scope = currentTeamScope();
        if (!isTesla() && (!java.util.Objects.equals(teamScope, scope) || !canChangeShare())) {
            mWirelessMode = WirelessType.withSharing(mWirelessMode, WirelessType.isSharing(savedMode()));
        }
        teamScope = scope;
        if (mShare != null) {
            mShare.setChecked(WirelessType.isSharing(mWirelessMode));
            mShare.setClickable(canEdit && canChangeShare());
        }
        for (var button : mButtons) {
            if (button instanceof InventoryButton) button.setClickable(canEdit);
        }
        mUnlimited.setClickable(canEdit);
        mLimit.setEditable(canEdit && !unlimited);
        mLimit.active = canEdit && !unlimited;
        long limit = limitValue();
        mApply.setClickable(canEdit && limit >= 0 &&
                (WirelessType.fromSelection(mWirelessMode) != savedMode() || limit != savedLimit()));
        if (limit >= 0) draftLimit = limit;
    }

    public boolean isHandHovered(int mouseX, int mouseY) {
        for (var button : mButtons) {
            if (button instanceof InventoryButton inv && inv.isHand() && inv.isMouseHovered(mouseX, mouseY)) return true;
        }
        return false;
    }

    @Override
    public void onButtonClicked(GuiButtonCore button, float mouseX, float mouseY, int mouseButton) {
        // a User never sends a wireless request: the tab shows only the denial text
        if (mouseButton != InputConstants.MOUSE_BUTTON_LEFT || !button.isClickable() || isDenied()) return;
        if (button instanceof InventoryButton slot) {
            int mask = slot.isHand() ? 1 << WirelessType.MAIN_HAND.ordinal() | 1 << WirelessType.OFF_HAND.ordinal()
                    : 1 << slot.mType.ordinal();
            mWirelessMode = (mWirelessMode & mask) == 0 ? mWirelessMode | mask : mWirelessMode & ~mask;
            dirty = true;
        } else if (button == mUnlimited) {
            unlimited = !unlimited;
            loading = true;
            mLimit.setValue(unlimited ? "" : "2000");
            loading = false;
            dirty = true;
        } else if (button == mShare) {
            mWirelessMode = WirelessType.withSharing(mWirelessMode, !WirelessType.isSharing(mWirelessMode));
            dirty = true;
        } else if (button == mApply) {
            mWirelessMode = WirelessType.fromSelection(mWirelessMode);
            draftLimit = limitValue();
            ClientMessages.wirelessMode(getToken(), mWirelessMode, getNetwork().getNetworkID(), draftLimit);
            pendingTicks = 100;
            dirty = false;
        }
        syncControls();
    }

    @Override
    public boolean onMouseClicked(double mouseX, double mouseY, int mouseButton) {
        return super.onMouseClicked(mouseX, mouseY, mouseButton) ||
                !getNetwork().isValid() && redirectNavigationPrompt(mouseX, mouseY, mouseButton, EnumNavigationTab.TAB_SELECTION);
    }

    @Override
    protected void onResponseAction(int key, int code) {
        super.onResponseAction(key, code);
        if (key == DimensionalConstants.REQUEST_WIRELESS && code != DimensionalConstants.RESPONSE_SUCCESS) {
            pendingTicks = 0;
            dirty = true;
            syncControls();
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (mApply == null) return;
        if (modeNetworkID != getNetwork().getNetworkID()) {
            pendingTicks = 0;
            dirty = false;
        }
        if (pendingTicks > 0 && (savedMode() == mWirelessMode && savedLimit() == draftLimit || --pendingTicks == 0)) {
            pendingTicks = 0;
        }
        if (!dirty && pendingTicks == 0) loadSaved();
        syncControls();
    }
}
