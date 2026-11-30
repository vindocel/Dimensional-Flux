package dimensionalflux.client.gui.popup;

import com.mojang.blaze3d.platform.InputConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.basic.GuiButtonCore;
import dimensionalflux.client.gui.basic.GuiDimensionalCore;
import dimensionalflux.client.gui.basic.GuiPopupCore;
import dimensionalflux.client.gui.button.SimpleButton;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.register.ClientMessages;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.CommonComponents;

/** Confirms which network to delete while leaving the device screen and its other windows open. */
public final class PopupConfirmNetworkDeletion extends GuiPopupCore<GuiDimensionalCore> {
    private final DimensionalNetwork mNetwork;
    private final int mConfirmation;
    private SimpleButton mDelete;

    public PopupConfirmNetworkDeletion(GuiDimensionalCore host, DimensionalNetwork network, int confirmation) {
        super(host);
        mNetwork = network;
        mConfirmation = confirmation;
    }

    @Override
    protected String windowTitle() {
        return DimensionalTranslate.DELETE_NETWORK.get();
    }

    @Override
    protected int windowHeight() {
        return 62;
    }

    @Override
    public void init() {
        super.init();
        int center = winLeft() + windowWidth() / 2;
        int buttonY = winTop() + 42;
        mButtons.add(new SimpleButton(this, center - 70, buttonY, 66, 12, CommonComponents.GUI_CANCEL.getString()));
        mDelete = new SimpleButton(this, center + 4, buttonY, 66, 12, CommonComponents.GUI_YES.getString());
        mButtons.add(mDelete);
    }

    @Override
    public void drawForegroundLayer(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.drawForegroundLayer(graphics, mouseX, mouseY, partialTick);
        DfStyle.scrollingPanelText(graphics, font, mNetwork.getNetworkName(),
                winLeft() + 10, winTop() + 25, windowWidth() - 20, DfStyle.TEXT);
    }

    @Override
    public void onButtonClicked(GuiButtonCore button, int mouseX, int mouseY, int mouseButton) {
        super.onButtonClicked(button, mouseX, mouseY, mouseButton);
        if (mouseButton == InputConstants.MOUSE_BUTTON_LEFT) {
            if (button == mDelete) ClientMessages.deleteNetwork(mHost.getToken(), mNetwork, mConfirmation);
            mHost.closePopup(this);
        }
    }
}
