package dimensionalflux.client.gui.tab;

import dimensionalflux.client.ClientCompat;
import dimensionalflux.client.gui.SteelframePaint;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import dimensionalflux.api.DimensionalConstants;
import dimensionalflux.api.DimensionalDataComponents;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.AccessLevel;
import dimensionalflux.api.network.SecurityLevel;
import dimensionalflux.api.network.WirelessType;
import dimensionalflux.client.ClientCache;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.ResponseNotice;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.client.gui.basic.GuiButtonCore;
import dimensionalflux.client.gui.list.GuiListTab;
import dimensionalflux.client.gui.list.ListSort;
import dimensionalflux.client.gui.list.RowGrid;
import dimensionalflux.client.gui.list.PageBar;
import dimensionalflux.client.gui.button.SimpleButton;
import com.mojang.blaze3d.platform.InputConstants;
import dimensionalflux.client.gui.button.EditButton;
import dimensionalflux.client.gui.popup.PopupNetworkPassword;
import dimensionalflux.common.connection.DimensionalMenu;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.data.DimensionalDeviceConfigComponent;
import dimensionalflux.common.item.ItemDimensionalConfigurator;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Network Selection: every network the client knows, each in its own color, with the linked one marked. A click
 * links the device (or the configurator) to a network, asking for its password when needed; the button at the top
 * unlinks it. Row actions edit or delete a network without changing the device's link.
 */
public class GuiTabSelection extends GuiListTab<DimensionalNetwork> {

    private static final int DELETE_BUTTON_SIZE = 14;
    private static final int BACKUP_EXTRA_HEIGHT = 4;
    private static final int PANEL_HEIGHT = 183;
    private static final int LIST_WIDTH = 184;
    private static final int NOTICE_Y = 178;
    private final ResponseNotice mLinkNotice = new ResponseNotice();
    private EditButton mDisconnect;
    private SimpleButton mSortButton;
    private int mRowMouseX, mRowMouseY;
    /** The network a link was asked for, until the server answers. */
    @Nullable
    public DimensionalNetwork mSelectedNetwork;

    public GuiTabSelection(@Nonnull DimensionalMenu menu, @Nonnull Player player) {
        super(menu, player);
    }

    @Override
    public EnumNavigationTab getNavigationTab() {
        return EnumNavigationTab.TAB_SELECTION;
    }

    @Override
    public int panelWidth() {
        return 208;
    }

    @Override
    public int panelHeight() {
        int noticeHeight = mLinkNotice.height(font, LIST_WIDTH);
        return noticeHeight == 0 ? PANEL_HEIGHT : NOTICE_Y + noticeHeight + 6;
    }

    @Override
    public void init() {
        super.init();
        mGrid = new RowGrid(contentLeft(12), topPos + 54, 22, 5, LIST_WIDTH, 21);
        mPageBar = new PageBar(this, mGrid.x(), topPos + 169, mGrid.width(), getNetwork().getNetworkColor());
        setRows(ClientCache.getAllNetworks());
        mDisconnect = null;
        mSortButton = null;
        if (!mRows.isEmpty()) {
            mDisconnect = new EditButton(this, contentLeft(178), topPos + 15, 8, 8, DfStyle.Icon.DISCONNECT, DfStyle.Icon.DISCONNECT,
                    DimensionalTranslate.BATCH_DISCONNECT_BUTTON.get(), DimensionalTranslate.BATCH_DISCONNECT_BUTTON.get());
            mDisconnect.setClickable(getNetwork().isValid());
            mButtons.add(mDisconnect);
            updateSortButton();
        }
    }

    private void updateSortButton() {
        if (mSortButton != null) mButtons.remove(mSortButton);
        mSortButton = new SimpleButton(this, contentLeft(94), topPos + 33, 102, 17,
                DimensionalTranslate.SORT_BY.get() + ": " + mSort.getTranslatedName());
        mButtons.add(mSortButton);
    }

    @Override
    @Nullable
    protected EnumNavigationTab emptyStateTab() {
        return dimensionalflux.client.ClientCache.getAllNetworks().isEmpty() ? EnumNavigationTab.TAB_CREATE : null;
    }

    @Override
    protected void drawBackgroundLayer(GuiGraphicsExtractor gr, int mouseX, int mouseY, float deltaTicks) {
        super.drawBackgroundLayer(gr, mouseX, mouseY, deltaTicks);
        if (mRows.isEmpty()) {
            renderNavigationPrompt(gr, DimensionalTranslate.ERROR_NO_NETWORK, EnumNavigationTab.TAB_CREATE, mouseX, mouseY);
            return;
        }
        String total = DimensionalTranslate.TOTAL.get() + ": " + mRows.size();
        DfStyle.scrollingPanelText(gr, font, total, mGrid.x(), topPos + 38, 78, DfStyle.TEXT);
        DfStyle.glass(gr, mGrid.x(), topPos + 10, mGrid.width(), 19);
        SteelframePaint.fill(gr, mGrid.x() + 3, topPos + 13, mGrid.x() + 6, topPos + 26,
                0xFF000000 | getNetwork().getNetworkColor());
        String linkedName = getNetwork().isValid() ? getNetwork().getNetworkName() : DimensionalTranslate.ERROR_NO_SELECTED.get();
        DfStyle.scrollingText(gr, font, linkedName, mGrid.x() + 12, topPos + 16, mGrid.width() - 38,
                DfStyle.screenTextColor());
    }

    /**
     * A network row in its own color, with its name, a lock for a network that is not public, and side bars
     * marking the linked one.
     */
    @Override
    protected void drawForegroundLayer(GuiGraphicsExtractor gr, int mouseX, int mouseY, float deltaTicks) {
        mRowMouseX = mouseX;
        mRowMouseY = mouseY;
        super.drawForegroundLayer(gr, mouseX, mouseY, deltaTicks);
        mLinkNotice.drawOnPanel(gr, font, mGrid.x(), topPos + NOTICE_Y, LIST_WIDTH);
    }

    @Override
    public void drawRow(GuiGraphicsExtractor gr, DimensionalNetwork network, int x, int y) {
        boolean linked = getNetwork() == network;
        int height = rowHeight(network);
        DfStyle.networkRow(gr, x, y, mGrid.width(), height, network);
        var device = backupDevice();
        boolean backup = isBackup(network);
        boolean canDelete = network.getPlayerAccess(mPlayer).canDelete();
        int textWidth = mGrid.width() - 26 - (canDelete ? 20 : 0) - (canEditRow(network) ? 20 : 0);
        DfStyle.scrollingPanelText(gr, font, network.getNetworkName(), x + 19, y + (backup ? 2 : 3), textWidth, DfStyle.TEXT);
        if (backup) {
            var primary = ClientCache.getNetwork(device.getPrimaryNetworkID());
            int primaryColor = primary.isValid() ? primary.getNetworkColor() : 0x798488;
            // the device stays on its own network: the backup row shows whether the backup helps or feeds it alone
            boolean active = device.isOnBackup();
            String status = !active ? DimensionalTranslate.BACKUP.get()
                    : Component.translatable(device.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_ONLY
                    ? "gui.dimensionalflux.network.backup.in_use" : "gui.dimensionalflux.network.backup.helping").getString();
            int labelWidth = Math.min(font.width(status), Math.max(1, textWidth - 24));
            int iconX = x + 19 + labelWidth + 3;
            int ink = DfStyle.networkInk(primaryColor);
            DfStyle.scrollingPanelText(gr, font, status, x + 19, y + 11, labelWidth,
                    active ? 0xFFFFD966 : DfStyle.TEXT);
            DfStyle.icon(gr, DfStyle.Icon.BACKUP_LINK, iconX, y + 12,
                    DfStyle.onPanel(DfStyle.mixNetworkColors(network.getNetworkColor(), primaryColor)));
            DfStyle.scrollingPanelText(gr, font, primary.isValid() ? primary.getNetworkName() : DimensionalTranslate.ERROR_NO_SELECTED.get(),
                    iconX + 9, y + 11, textWidth - labelWidth - 12, ink);
            int left = x + 5, right = x + mGrid.width() - 4, middle = (left + right) / 2;
            SteelframePaint.fill(gr, left, y + height - 4, middle, y + height - 2,
                    0xFF000000 | network.getNetworkColor());
            SteelframePaint.fill(gr, middle, y + height - 4, right, y + height - 2,
                    0xFF000000 | primaryColor);
        } else {
            String details = network.getSecurityLevel().getName() + " · " + network.getPlayerAccess(mPlayer).getName();
            DfStyle.scrollingPanelText(gr, font, details, x + 19, y + 12, textWidth, DfStyle.TEXT);
        }
        // Keep each network's hue with enough contrast against either panel theme.
        DfStyle.icon(gr, network.getSecurityLevel() == SecurityLevel.PUBLIC ? DfStyle.Icon.LOCK_OPEN : DfStyle.Icon.LOCK,
                x + 6, y + (height - 8) / 2, 8, DfStyle.networkInk(network.getNetworkColor()));
        if (canEditRow(network)) {
            int editY = y + deleteInsetY(network);
            boolean armed = shiftHeld();
            DfStyle.button(gr, editX(network), editY, DELETE_BUTTON_SIZE, DELETE_BUTTON_SIZE,
                    armed && overEdit(network, mRowMouseX, mRowMouseY), false, !armed);
            int inset = (DELETE_BUTTON_SIZE - DfStyle.ACTION_ICON_SIZE) / 2;
            DfStyle.icon(gr, DfStyle.Icon.EDIT, editX(network) + inset, editY + inset,
                    DfStyle.ACTION_ICON_SIZE, armed ? 0xFFFFFFFF : 0xFF8A9499);
        }
        if (canDelete) {
            int deleteX = deleteX(), deleteY = y + deleteInsetY(network);
            boolean armed = shiftHeld();
            DfStyle.button(gr, deleteX, deleteY, DELETE_BUTTON_SIZE, DELETE_BUTTON_SIZE,
                    armed && overDelete(deleteX, deleteY, mRowMouseX, mRowMouseY), false, !armed);
            int inset = (DELETE_BUTTON_SIZE - DfStyle.ACTION_ICON_SIZE) / 2;
            DfStyle.icon(gr, DfStyle.Icon.TRASH, deleteX + inset, deleteY + inset,
                    DfStyle.ACTION_ICON_SIZE, armed ? 0xFFFF5555 : 0xFF8A9499);
        }
        if (linked) {
            int marker = 0xFF000000 | ((network.getNetworkColor() & 0xFEFEFE) >>> 1);
            SteelframePaint.fill(gr, x - 3, y, x - 1, y + height, marker);
            SteelframePaint.fill(gr, x + mGrid.width() + 1, y, x + mGrid.width() + 3, y + height, marker);
        }
    }

    @Override
    public void drawRowTooltip(GuiGraphicsExtractor gr, DimensionalNetwork network, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (canEditRow(network) && overEdit(network, mouseX, mouseY)) {
            lines.add(DimensionalTranslate.EDIT_NETWORK.makeComponent());
            lines.add(Component.literal(network.getNetworkName()));
            lines.add(DimensionalTranslate.HOLD_SHIFT_EDIT.makeComponent().withStyle(ChatFormatting.GRAY));
            gr.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY, ItemStack.EMPTY);
            return;
        }
        if (network.getPlayerAccess(mPlayer).canDelete() && overDelete(deleteX(), rowY(network) + deleteInsetY(network), mouseX, mouseY)) {
            lines.add(DimensionalTranslate.DELETE_NETWORK.makeComponent().withStyle(ChatFormatting.RED));
            lines.add(Component.literal(network.getNetworkName()));
            lines.add(DimensionalTranslate.HOLD_SHIFT_DELETE.makeComponent().withStyle(ChatFormatting.GRAY));
            gr.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY, ItemStack.EMPTY);
            return;
        }
        lines.add(Component.literal("ID: " + network.getNetworkID()));
        lines.add(DimensionalTranslate.NETWORK_NAME.makeComponent().append(": " + ChatFormatting.AQUA + network.getNetworkName()));
        lines.add(DimensionalTranslate.NETWORK_SECURITY.makeComponent()
                .append(": " + ChatFormatting.GOLD + network.getSecurityLevel().getName()));
        AccessLevel access = network.getPlayerAccess(mPlayer);
        if (access != AccessLevel.BLOCKED) {
            lines.add(DimensionalTranslate.ACCESS.makeComponent().append(": " + access.getFormattedName()));
        }
        if (WirelessType.ENABLE_WIRELESS.isActivated(network.getControllerWirelessMode())) {
            lines.add(DimensionalTranslate.EFFECTIVE_WIRELESS_NETWORK.makeComponent().withStyle(ChatFormatting.YELLOW));
        }
        var device = backupDevice();
        if (device != null) {
            if (isBackup(network)) {
                var primary = ClientCache.getNetwork(device.getPrimaryNetworkID());
                lines.add(Component.translatable("gui.dimensionalflux.network.backup.primary",
                        primary.isValid() ? primary.getNetworkName() : DimensionalTranslate.ERROR_NO_SELECTED.get()));
                lines.add(Component.translatable(!device.isOnBackup() ? "gui.dimensionalflux.network.backup.standby"
                        : device.getBackupState() == dimensionalflux.common.device.TileDimensionalDevice.BACKUP_ONLY
                        ? "gui.dimensionalflux.network.backup.running" : "gui.dimensionalflux.network.backup.helping_tip")
                        .withStyle(ChatFormatting.GOLD));
            }
            lines.add((device.getBackupNetworkID() == network.getNetworkID() ? DimensionalTranslate.BACKUP_CLEAR
                    : DimensionalTranslate.BACKUP_SET).makeComponent().withStyle(ChatFormatting.GRAY));
        }
        gr.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY, ItemStack.EMPTY);
    }

    /** The device of this screen when it may fall back to a backup network, or null. */
    @Nullable
    private dimensionalflux.common.device.TileDimensionalDevice backupDevice() {
        return menu.mProvider instanceof dimensionalflux.common.device.TileDimensionalDevice device && device.usesBackup() ? device : null;
    }

    private boolean isBackup(DimensionalNetwork network) {
        var device = backupDevice();
        return device != null && device.getBackupNetworkID() == network.getNetworkID();
    }

    private int rowHeight(DimensionalNetwork network) {
        return mGrid.height() + (isBackup(network) ? BACKUP_EXTRA_HEIGHT : 0);
    }

    @Override
    protected int rowTop(int slot) {
        int extra = 0;
        for (int i = 0; i < slot && i < mPageRows.size(); i++) {
            if (isBackup(mPageRows.get(i))) extra += BACKUP_EXTRA_HEIGHT;
        }
        return super.rowTop(slot) + extra;
    }

    @Override
    @Nullable
    protected DimensionalNetwork rowAt(double mouseX, double mouseY) {
        if (mouseX < mGrid.x() || mouseX >= mGrid.x() + mGrid.width()) return null;
        for (int slot = 0; slot < mPageRows.size(); slot++) {
            var network = mPageRows.get(slot);
            int top = rowTop(slot);
            if (mouseY >= top && mouseY < top + rowHeight(network)) return network;
        }
        return null;
    }

    @Override
    protected void onRowClicked(DimensionalNetwork network, int mouseButton) {
        var device = backupDevice();
        if (mouseButton == InputConstants.MOUSE_BUTTON_RIGHT && device != null) {
            // a right click makes the network the backup, or clears it when it already is
            int backup = device.getBackupNetworkID() == network.getNetworkID() ? DimensionalConstants.INVALID_NETWORK_ID
                    : network.getNetworkID();
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putInt(DimensionalConstants.BACKUP_NETWORK, backup);
            dimensionalflux.register.ClientMessages.editTile(getToken(), device, tag);
            return;
        }
        if (mouseButton == InputConstants.MOUSE_BUTTON_LEFT) {
            mLinkNotice.clear();
            mSelectedNetwork = network;
            setConnectedNetwork(network, ClientCache.getRecentPassword(network.getNetworkID()));
        }
    }

    @Override
    public boolean onMouseClicked(double mouseX, double mouseY, int mouseButton) {
        DimensionalNetwork row = rowAt(mouseX, mouseY);
        if (row != null && canEditRow(row) && overEdit(row, mouseX, mouseY)) {
            if (mouseButton == InputConstants.MOUSE_BUTTON_LEFT && shiftHeld()) {
                DfStyle.playClick();
                windowHost().openNetworkEditor(row);
            }
            return true;
        }
        if (row != null && row.getPlayerAccess(mPlayer).canDelete()
                && overDelete(deleteX(), rowY(row) + deleteInsetY(row), mouseX, mouseY)) {
            if (mouseButton == InputConstants.MOUSE_BUTTON_LEFT && shiftHeld()) {
                DfStyle.playClick();
                windowHost().requestNetworkDeletion(row);
            }
            // An unarmed trash click must never fall through to linking or selecting a backup network.
            return true;
        }
        if (super.onMouseClicked(mouseX, mouseY, mouseButton)) {
            return true;
        }
        if (mouseButton != InputConstants.MOUSE_BUTTON_LEFT) {
            return false;
        }
        return mRows.isEmpty() && redirectNavigationPrompt(mouseX, mouseY, mouseButton, EnumNavigationTab.TAB_CREATE);
    }

    @Override
    public void onButtonClicked(GuiButtonCore button, float mouseX, float mouseY, int mouseButton) {
        super.onButtonClicked(button, mouseX, mouseY, mouseButton);
        if (mouseButton == InputConstants.MOUSE_BUTTON_LEFT && button == mDisconnect) {
            mLinkNotice.clear();
            setConnectedNetwork(DimensionalNetwork.INVALID, "");
        } else if (button == mSortButton && (mouseButton == InputConstants.MOUSE_BUTTON_LEFT || mouseButton == InputConstants.MOUSE_BUTTON_RIGHT)) {
            if (mouseButton == InputConstants.MOUSE_BUTTON_RIGHT) DfStyle.playClick();
            cycleSort(mouseButton == InputConstants.MOUSE_BUTTON_RIGHT);
            updateSortButton();
        }
    }

    @Override
    protected void onResponseAction(int key, int code) {
        super.onResponseAction(key, code);
        if (key == DimensionalConstants.REQUEST_DELETE_NETWORK) {
            setRows(ClientCache.getAllNetworks());
        } else if (code == DimensionalConstants.RESPONSE_REJECT) {
            closeTabWindow();
        } else if (key == DimensionalConstants.REQUEST_TILE_NETWORK) {
            if (code == DimensionalConstants.RESPONSE_REQUIRE_PASSWORD) {
                openPopup(new PopupNetworkPassword(this));
            } else if (code == DimensionalConstants.RESPONSE_SUCCESS) {
                onLinked();
            } else if (code == DimensionalConstants.RESPONSE_HAS_CONTROLLER) {
                closePopup(findPopup(popup -> popup instanceof PopupNetworkPassword));
                mSelectedNetwork = null;
                mLinkNotice.show(code);
            }
        } else if (key == DimensionalConstants.REQUEST_UPDATE_NETWORK) {
            setRows(ClientCache.getAllNetworks());
        }
    }

    private int deleteX() {
        return mGrid.x() + mGrid.width() - DELETE_BUTTON_SIZE - 4;
    }

    private boolean canEditRow(DimensionalNetwork network) {
        return network.getNetworkID() != menu.mProvider.getNetworkID() && network.getPlayerAccess(mPlayer).canEdit();
    }

    private int editX(DimensionalNetwork network) {
        return network.getPlayerAccess(mPlayer).canDelete() ? deleteX() - DELETE_BUTTON_SIZE - 4 : deleteX();
    }

    private boolean overEdit(DimensionalNetwork network, double mouseX, double mouseY) {
        int x = editX(network), y = rowY(network) + deleteInsetY(network);
        return mouseX >= x && mouseX < x + DELETE_BUTTON_SIZE
                && mouseY >= y && mouseY < y + DELETE_BUTTON_SIZE;
    }

    private int deleteInsetY(DimensionalNetwork network) {
        return (rowHeight(network) - DELETE_BUTTON_SIZE) / 2;
    }

    private int rowY(DimensionalNetwork network) {
        return rowTop(mPageRows.indexOf(network));
    }

    private static boolean overDelete(int x, int y, double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + DELETE_BUTTON_SIZE
                && mouseY >= y && mouseY < y + DELETE_BUTTON_SIZE;
    }

    protected boolean shiftHeld() {
        return ClientCompat.shiftDown();
    }

    /** The link was accepted: remember the password and, for the configurator, show the stored network at once. */
    private void onLinked() {
        mLinkNotice.clear();
        var passwordWindow = findPopup(popup -> popup instanceof PopupNetworkPassword);
        if (mSelectedNetwork != null) {
            if (passwordWindow instanceof PopupNetworkPassword window) {
                ClientCache.updateRecentPassword(mSelectedNetwork.getNetworkID(), window.mPassword.getValue());
            }
            if (menu.mProvider instanceof ItemDimensionalConfigurator.Provider wand) {
                var config = wand.stack().getOrDefault(DimensionalDataComponents.DIMENSIONAL_CONFIG, DimensionalDeviceConfigComponent.EMPTY);
                wand.stack().set(DimensionalDataComponents.DIMENSIONAL_CONFIG, config.withNetwork(mSelectedNetwork.getNetworkID()));
            }
        }
        closePopup(passwordWindow);
        mSelectedNetwork = null;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (mDisconnect != null) {
            mDisconnect.setClickable(getNetwork().isValid());
        }
    }

    @Override
    protected void sortRows(ListSort sortType) {
        mRows.sort(sortType == ListSort.NAME ? Comparator.comparing(DimensionalNetwork::getNetworkName)
                : Comparator.comparingInt(DimensionalNetwork::getNetworkID));
    }
}
