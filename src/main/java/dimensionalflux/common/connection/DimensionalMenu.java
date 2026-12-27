package dimensionalflux.common.connection;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import dimensionalflux.api.device.IDimensionalProvider;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.item.ItemDimensionalConfigurator;
import dimensionalflux.register.RegistryItems;
import dimensionalflux.register.RegistryMenuTypes;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * The open screen of a device or a configurator. It holds no slots: it ties the screen to what it was opened for,
 * gives every request of the screen its token (the container id), and on the client carries the server's answers
 * back to the screen.
 */
public class DimensionalMenu extends AbstractContainerMenu {

    private static final int DELETE_CONFIRMATION_TICKS = 600;
    private static final java.security.SecureRandom DELETE_RANDOM = new java.security.SecureRandom();

    @Nullable
    private DeleteConfirmation mDeleteConfirmation;

    private record DeleteConfirmation(DimensionalNetwork network, int code, long expires) {}

    /** The device or configurator the screen shows. */
    public final IDimensionalProvider mProvider;
    /** Client: the screen that takes the server's answers. */
    @Nullable
    public OnResultListener mOnResultListener;

    public DimensionalMenu(int containerId, @Nonnull Inventory inventory, @Nonnull IDimensionalProvider provider) {
        super(RegistryMenuTypes.DIMENSIONAL_MENU.get(), containerId);
        mProvider = provider;
        provider.onPlayerOpened(inventory.player);
    }

    /** Server: a device screen stays open while the device is loaded in the player's level; a configurator screen while it is held. */
    @Override
    public boolean stillValid(@Nonnull Player player) {
        return switch (mProvider) {
            case TileDimensionalDevice device -> device.isChunkLoaded() && device.getLevel() == player.level();
            case ItemDimensionalConfigurator.Provider ignored ->
                    player.getMainHandItem().is(RegistryItems.DIMENSIONAL_CONFIGURATOR.get())
                            || player.getOffhandItem().is(RegistryItems.DIMENSIONAL_CONFIGURATOR.get());
            default -> false;
        };
    }

    /** Arms one deletion in this menu. Negative codes reach the client without an error toast. */
    public int prepareNetworkDeletion(DimensionalNetwork network, long now) {
        int code = DELETE_RANDOM.nextInt(Integer.MIN_VALUE, -2);
        mDeleteConfirmation = new DeleteConfirmation(network, code, now + DELETE_CONFIRMATION_TICKS);
        return code;
    }

    public boolean confirmNetworkDeletion(DimensionalNetwork network, int code, long now) {
        var pending = mDeleteConfirmation;
        if (pending == null || pending.network() != network || pending.code() != code) {
            return false;
        }
        mDeleteConfirmation = null;
        return now < pending.expires();
    }

    /** Nothing to move: the menu has no slots. */
    @Nonnull
    @Override
    public ItemStack quickMoveStack(@Nonnull Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public void removed(@Nonnull Player player) {
        super.removed(player);
        mProvider.onPlayerClosed(player);
    }

    /** Takes an answer of the server: the request it answers and the answer code. */
    @FunctionalInterface
    public interface OnResultListener {

        void onResult(DimensionalMenu menu, int key, int code);
    }
}
