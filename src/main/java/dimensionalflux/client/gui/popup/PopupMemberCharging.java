package dimensionalflux.client.gui.popup;

import com.mojang.blaze3d.platform.InputConstants;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.api.network.NetworkMember;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.basic.GuiButtonCore;
import dimensionalflux.client.gui.basic.GuiPopupCore;
import dimensionalflux.client.gui.basic.GuiTabCore;
import dimensionalflux.client.gui.button.DimensionalEditBox;
import dimensionalflux.client.gui.button.SimpleButton;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.register.ClientMessages;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/** Edits a Controller charging override independently of the player's network role. */
final class PopupMemberCharging extends GuiPopupCore<GuiTabCore> {
    private enum Mode {
        INHERIT("inherit"), BLOCK("block"), LIMITED("limited"), UNLIMITED("unlimited");

        final String label;

        Mode(String id) {
            label = "gui.dimensionalflux.wireless.member_" + id;
        }
    }

    private final DimensionalNetwork network;
    private final UUID player;
    private final String name;
    private Mode mode;
    private SimpleButton modeButton;
    private SimpleButton apply;
    private DimensionalEditBox limit;
    private String draftLimit;

    PopupMemberCharging(GuiTabCore host, NetworkMember member) {
        super(host);
        network = host.getNetwork();
        player = member.getPlayerUUID();
        name = member.getCachedName();
        var saved = network.getMemberByUUID(player);
        long rate = saved == null ? member.getInventoryLimit() : saved.getInventoryLimit();
        mode = rate < 0 ? Mode.INHERIT : rate == 0 ? Mode.BLOCK : rate == Long.MAX_VALUE ? Mode.UNLIMITED : Mode.LIMITED;
        draftLimit = mode == Mode.LIMITED ? Long.toString(rate) : "2000";
    }

    boolean isFor(int networkId, UUID target) {
        return network.getNetworkID() == networkId && player.equals(target);
    }

    @Override
    protected String windowTitle() {
        return Component.translatable("gui.dimensionalflux.wireless.member_title").getString();
    }

    @Override
    protected int windowHeight() {
        return 125;
    }

    @Override
    public void init() {
        super.init();
        int x = winLeft() + 12;
        int width = windowWidth() - 24;
        int y = winTop();
        modeButton = new SimpleButton(this, x, y + 46, width, 16, "");
        apply = new SimpleButton(this, x + (width - 70) / 2, y + 97, 70, 16, DimensionalTranslate.APPLY.get());
        mButtons.add(modeButton);
        mButtons.add(apply);
        limit = DimensionalEditBox.create("FE/t: ", font, x, y + 72, width, 16).setDigitsOnly();
        limit.setMaxLength(19);
        limit.setMaxValue(Long.MAX_VALUE - 1);
        limit.setValue(draftLimit);
        limit.setResponder(value -> {
            draftLimit = value;
            syncControls();
        });
        addRenderableWidget(limit);
        syncControls();
    }

    private long value() {
        return switch (mode) {
            case INHERIT -> NetworkMember.INHERIT_INVENTORY_LIMIT;
            case BLOCK -> 0;
            case UNLIMITED -> Long.MAX_VALUE;
            case LIMITED -> {
                try {
                    long number = limit.getValidLong();
                    yield number > 0 ? number : Long.MIN_VALUE;
                } catch (NumberFormatException e) {
                    yield Long.MIN_VALUE;
                }
            }
        };
    }

    private void syncControls() {
        modeButton.setText(Component.translatable(mode.label).getString());
        limit.visible = mode == Mode.LIMITED;
        limit.setEditable(limit.visible);
        apply.setClickable(value() >= NetworkMember.INHERIT_INVENTORY_LIMIT);
    }

    @Override
    public void drawForegroundLayer(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.drawForegroundLayer(graphics, mouseX, mouseY, partialTick);
        DfStyle.playerFace(graphics, player, winLeft() + 12, winTop() + 24, 12);
        DfStyle.scrollingPanelText(graphics, font, name, winLeft() + 29, winTop() + 26, windowWidth() - 41, DfStyle.TEXT);
    }

    @Override
    public void onButtonClicked(GuiButtonCore button, int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != InputConstants.MOUSE_BUTTON_LEFT || !button.isClickable()) return;
        super.onButtonClicked(button, mouseX, mouseY, mouseButton);
        if (button == modeButton) {
            var modes = Mode.values();
            mode = modes[(mode.ordinal() + 1) % modes.length];
            syncControls();
        } else if (button == apply && mHost.getNetwork().getNetworkID() == network.getNetworkID()) {
            ClientMessages.editMemberCharging(mHost.getToken(), network, player, value());
            mHost.closePopup(this);
        }
    }
}
