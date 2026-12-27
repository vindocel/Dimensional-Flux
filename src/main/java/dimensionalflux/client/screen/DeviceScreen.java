package dimensionalflux.client.screen;

import dimensionalflux.DimensionalFlux;

import dimensionalflux.DimensionalConfig;
import dimensionalflux.api.DimensionalTranslate;
import dimensionalflux.client.ClientCache;
import dimensionalflux.client.DeviceSettings;
import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.gui.EnumNavigationTab;
import dimensionalflux.common.connection.DimensionalMenu;
import dimensionalflux.common.connection.DimensionalNetwork;
import dimensionalflux.common.device.TileDimensionalDevice;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;
import steelframe.api.icon.Icon;
import steelframe.api.screen.ScreenBuilder;
import steelframe.api.screen.SteelframeContainerScreen;
import steelframe.api.screen.Tab;
import steelframe.api.screen.Window;
import steelframe.api.theme.Theme;

/**
 * The screen of a Dimensional Flux device or of the Dimensional Configurator, built and drawn by Steelframe Lib: Home is
 * the panel, every other part of the screen opens as a movable window from a side tab. The screen follows the linked
 * network (its accent), the backup network while it helps (the right half of every window) and the player's light or
 * dark choice for the device.
 */
public final class DeviceScreen extends SteelframeContainerScreen<DimensionalMenu> {

    /** Width of the Home panel. */
    public static final int PANEL_W = DfStyle.PANEL_W;
    private static final int PANEL_H = DfStyle.PANEL_H;
    private static final int ROW_STEP = 16;

    // the windows, built on first use (the screen is described before its fields are set)
    private @Nullable Map<EnumNavigationTab, Window> mWindows;
    // set lazily: the windows register their listeners while the screen is described, before field initializers run
    private @Nullable Map<Integer, List<IntConsumer>> mResponseListeners;

    public DeviceScreen(DimensionalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, PANEL_W, panelHeight(menu));
        menu.mOnResultListener = (m, key, code) -> onResponse(key, code);
    }

    // ---- what the screen is about ----

    public Player player() {
        return minecraft != null ? minecraft.player : net.minecraft.client.Minecraft.getInstance().player;
    }

    /** The id the server checks every request of this screen against. */
    public int token() {
        return menu.containerId;
    }

    public DimensionalMenu menu() {
        return menu;
    }

    /** The linked network, or the invalid network when there is none. */
    public DimensionalNetwork network() {
        return ClientCache.getNetwork(menu.mProvider.getNetworkID());
    }

    /** The device of this screen, or null on the configurator. */
    public @Nullable TileDimensionalDevice device() {
        return menu.mProvider instanceof TileDimensionalDevice device ? device : null;
    }

    // ---- network actions ----

    /** Links the device or configurator of this screen to a network. */
    public void setConnectedNetwork(DimensionalNetwork network, String password) {
        if (menu.mProvider instanceof TileDimensionalDevice device) {
            dimensionalflux.register.ClientMessages.tileNetwork(token(), device, network, password);
        } else if (menu.mProvider instanceof dimensionalflux.common.item.ItemDimensionalConfigurator.Provider) {
            dimensionalflux.register.ClientMessages.itemNetwork(token(), network, password);
        }
    }

    private @Nullable DimensionalNetwork mDeletionRequested;

    /** Asks the server to prepare a deletion; its answer opens the confirmation window. */
    public void requestNetworkDeletion(DimensionalNetwork network) {
        if (mDeletionRequested != null || isWindowOpen("delete_network")) return;
        mDeletionRequested = network;
        dimensionalflux.register.ClientMessages.deleteNetwork(token(), network, 0);
    }

    /** The deletion the server prepared, or null. */
    @Nullable DimensionalNetwork takeDeletionRequest() {
        DimensionalNetwork network = mDeletionRequested;
        mDeletionRequested = null;
        return network;
    }

    /** Opens the named network's settings in their own window, without changing the device or configurator link. */
    public void openNetworkEditor(DimensionalNetwork network) {
        if (!network.isValid() || !network.getPlayerAccess(player()).canEdit()) return;
        openWindow(NetworkFormWindow.editor(this, network.getNetworkID()));
    }

    // ---- answers of the server ----

    /** Calls {@code listener} with each answer of the server to the request {@code key} while the screen is open. */
    public void onResponse(int key, IntConsumer listener) {
        if (mResponseListeners == null) mResponseListeners = new HashMap<>();
        mResponseListeners.computeIfAbsent(key, k -> new ArrayList<>()).add(listener);
    }

    private @Nullable Map<Integer, Map<String, IntConsumer>> mKeyedListeners;

    /** Registers a response listener keyed by {@code windowKey}, replacing any earlier listener for the same pair. */
    public void onResponse(int key, String windowKey, IntConsumer listener) {
        if (mKeyedListeners == null) mKeyedListeners = new HashMap<>();
        mKeyedListeners.computeIfAbsent(key, k -> new HashMap<>()).put(windowKey, listener);
    }

    // requests answered in send order, each answer going to the window that sent it while that window is open
    private @Nullable Map<Integer, java.util.ArrayDeque<Map.Entry<String, IntConsumer>>> mExpected;

    /** Sends the next answer to {@code key} to {@code action}, if the window {@code windowKey} is still open then. */
    public void expect(int key, String windowKey, IntConsumer action) {
        if (mExpected == null) mExpected = new HashMap<>();
        mExpected.computeIfAbsent(key, k -> new java.util.ArrayDeque<>()).addLast(Map.entry(windowKey, action));
    }

    // things a window does while it is open: once when it opens, then every interval
    private record Ticker(String window, int interval, Runnable action) {
    }

    private @Nullable List<Ticker> mTickers;
    private final java.util.Set<String> mTicking = new java.util.HashSet<>();
    private int mTicks;

    /** Runs {@code action} when the window {@code windowKey} opens and then every {@code interval} ticks while it is open. */
    public void whileOpen(String windowKey, int interval, Runnable action) {
        if (mTickers == null) mTickers = new ArrayList<>();
        mTickers.add(new Ticker(windowKey, interval, action));
    }

    /** {@link #whileOpen} for a window built anew each time it opens: its earlier ticker is dropped. */
    public void whileOpenReplacing(String windowKey, int interval, Runnable action) {
        if (mTickers != null) mTickers.removeIf(ticker -> ticker.window().equals(windowKey));
        whileOpen(windowKey, interval, action);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        mTicks++;
        if (mTickers == null) return;
        for (Ticker ticker : List.copyOf(mTickers)) {
            boolean open = isWindowOpen(ticker.window());
            String id = ticker.window() + "#" + System.identityHashCode(ticker);
            if (open && (mTicking.add(id) || mTicks % ticker.interval() == 0)) ticker.action().run();
            if (!open) mTicking.remove(id);
        }
    }

    private void onResponse(int key, int code) {
        Responses.handle(this, key, code);
        var queue = mExpected == null ? null : mExpected.get(key);
        while (queue != null && !queue.isEmpty()) {
            var pending = queue.removeFirst();
            if (isWindowOpen(pending.getKey())) {
                pending.getValue().accept(code);
                return;
            }
        }
        var listeners = mResponseListeners == null ? null : mResponseListeners.get(key);
        if (listeners != null) {
            for (IntConsumer listener : List.copyOf(listeners)) listener.accept(code);
        }
        var keyed = mKeyedListeners == null ? null : mKeyedListeners.get(key);
        if (keyed != null) {
            for (IntConsumer listener : List.copyOf(keyed.values())) listener.accept(code);
        }
    }

    // ---- layout ----

    /** The tabs each device offers; the configurator offers every tab for its stored network. */
    static boolean showsTab(DimensionalMenu menu, EnumNavigationTab tab) {
        if (tab == EnumNavigationTab.TAB_HOME) return false;
        if (!(menu.mProvider instanceof TileDimensionalDevice device)) return true;
        var type = device.getDeviceType();
        if (type.isController()) return true;
        return switch (tab) {
            case TAB_CONNECTION -> false;
            case TAB_WIRELESS -> type == dimensionalflux.api.device.DimensionalDeviceType.BROADCASTER;
            default -> true;
        };
    }

    private static boolean leftTab(EnumNavigationTab tab) {
        return tab.ordinal() <= EnumNavigationTab.TAB_CONNECTION.ordinal();
    }

    /**
     * The panel sits where the mod's own screens put it: they centered a 176×(panel − 4) image and drew the panel 2 px
     * inside it, so the panel was 4 px lower than centered. Players keep the same place.
     */
    /** Top of the navigation tab windows from the panel's top, where the mod's own windows opened. */
    static final int TAB_WINDOW_TOP = -22;

    /** Top of the smaller windows (password, color, player, ranking, deletion), at the panel's left edge. */
    static final int POPUP_TOP = -8;

    /**
     * Each block keeps its own pinned windows (the author, 2026-12-14): the key is the block's dimension and position, so
     * a window pinned on one controller does not open on another device. The configurator keeps one set for itself.
     */
    @Override
    protected String pinScope() {
        if (menu.mProvider instanceof TileDimensionalDevice device) {
            var at = device.getGlobalPos();
            var pos = at.pos();
            return DimensionalFlux.MODID + ":" + at.dimension().identifier() + "@" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
        }
        return DimensionalFlux.MODID + ":configurator";
    }

    @Override
    protected int panelOffsetY() {
        return 4;
    }

    /** The Home height: the switch rows a device has, but never shorter than its tab ears. */
    static int panelHeight(DimensionalMenu menu) {
        int left = 0, right = 0;
        for (EnumNavigationTab tab : EnumNavigationTab.VALUES) {
            if (!showsTab(menu, tab)) continue;
            if (leftTab(tab)) left++;
            else right++;
        }
        boolean device = menu.mProvider instanceof TileDimensionalDevice;
        if (device) left++; // the device settings tab
        if (menu.mProvider instanceof TileTeslaBroadcaster) {
            right += 2; // area and machines
            // the Tesla keeps its original full Home height whatever the chunk-loading rule
            return PANEL_H - ROW_STEP;
        }
        int ears = 4 + Math.max(left, right) * DfStyle.TAB_STEP + 4 + 2;
        if (!device) return PANEL_H;
        boolean storage = ((TileDimensionalDevice) menu.mProvider).getDeviceType().isStorage();
        int unused = (storage || !DimensionalConfig.enableChunkLoading ? 2 : 1) * ROW_STEP;
        return Math.max(PANEL_H - unused, ears);
    }

    /** The accent of the network (or of the backup feeding the device alone), the backup split, and the look. */
    Theme theme() {
        int backup = backupColor();
        if (backup >= 0 && backupOnly()) {
            DfStyle.setAccent(backup);
        } else {
            DimensionalNetwork network = network();
            DfStyle.setAccent(network.isValid() ? network.getNetworkColor() & 0xFFFFFF : -1);
            DfStyle.setBackupBand(backup);
        }
        TileDimensionalDevice device = device();
        DfStyle.setDark(DeviceSettings.dark(device != null ? device.getBlockPos() : null));
        return DfStyle.theme();
    }

    /** The color of the backup network while it feeds the device, alone or next to its own network; -1 otherwise. */
    int backupColor() {
        TileDimensionalDevice device = device();
        if (device != null && device.usesBackup() && device.isOnBackup()) {
            var backup = ClientCache.getNetwork(device.getBackupNetworkID());
            if (backup.isValid()) return backup.getNetworkColor() & 0xFFFFFF;
        }
        return -1;
    }

    /** Whether the backup network feeds the device of this screen alone. */
    boolean backupOnly() {
        TileDimensionalDevice device = device();
        return device != null && device.getBackupState() == TileDimensionalDevice.BACKUP_ONLY;
    }

    /** The window of a navigation tab. */
    public Window window(EnumNavigationTab tab) {
        if (mWindows == null) {
            mWindows = new HashMap<>();
        }
        return mWindows.computeIfAbsent(tab, t -> Windows.create(this, t));
    }

    // the windows of the device tabs (settings, Tesla area and machines), by key
    private @Nullable Map<String, Window> mDeviceWindows;

    private Window deviceWindow(Window window) {
        if (mDeviceWindows == null) mDeviceWindows = new HashMap<>();
        mDeviceWindows.put(window.key(), window);
        return window;
    }

    /** Opens a window of a device tab by its key ({@code device_settings}, {@code tesla_area}, {@code tesla_targets}). */
    public void openDeviceWindow(String key) {
        if (mDeviceWindows != null && mDeviceWindows.containsKey(key)) openWindow(mDeviceWindows.get(key));
    }

    /** Opens the window of a navigation tab (or brings it to the front). */
    public void open(EnumNavigationTab tab) {
        openWindow(window(tab));
    }

    @Override
    protected void build(ScreenBuilder screen) {
        screen.noTitle().theme(this::theme).home(panel -> Home.build(this, panel));
        // navigation tabs: Selection, Wireless and Connections on the left; Statistics, Members, Settings, Create on the right
        for (EnumNavigationTab tab : EnumNavigationTab.VALUES) {
            if (!showsTab(menu, tab) || !leftTab(tab)) continue;
            screen.tab(navigation(tab, true));
        }
        if (menu.mProvider instanceof TileDimensionalDevice device) {
            screen.tab(Tab.left(DfStyle.Icon.SETTINGS.icon, DimensionalTranslate.DEVICE_SETTINGS.getComponent())
                    .opens(deviceWindow(DeviceSettingsWindow.create(this, device))));
            if (device.usesRedstone()) {
                // the redstone mode, on its own ear at the bottom left: left click next, right click back
                screen.tab(Tab.left(DfStyle.Icon.REDSTONE_IGNORE.icon, DimensionalTranslate.REDSTONE.getComponent())
                        .atY(height -> height - 32)
                        .iconWhen(() -> Home.redstoneIcon(device.getRedstoneMode()))
                        .tooltipWhen(() -> List.of(Component.literal(DimensionalTranslate.REDSTONE.get() + ": "
                                        + device.getRedstoneMode().getTranslatedName()),
                                DimensionalTranslate.REDSTONE_HELP.makeComponent().withStyle(net.minecraft.ChatFormatting.GRAY)))
                        .onClick(() -> Home.setRedstone(this, device, device.getRedstoneMode().next()))
                        .onRightClick(() -> Home.setRedstone(this, device, device.getRedstoneMode().previous())));
            }
        }
        for (EnumNavigationTab tab : EnumNavigationTab.VALUES) {
            if (!showsTab(menu, tab) || leftTab(tab)) continue;
            screen.tab(navigation(tab, false));
        }
        if (menu.mProvider instanceof TileTeslaBroadcaster tesla) {
            screen.tab(Tab.right(DfStyle.Icon.AREA.icon, DimensionalTranslate.AREA.getComponent())
                    .opens(deviceWindow(TeslaAreaWindow.create(this, tesla))));
            screen.tab(Tab.right(DfStyle.Icon.MACHINES.icon, DimensionalTranslate.TESLA_TARGETS.getComponent())
                    .opens(deviceWindow(TeslaTargetsWindow.create(this, tesla))));
        }
    }

    private Tab navigation(EnumNavigationTab tab, boolean left) {
        Icon icon = tab == EnumNavigationTab.TAB_SETTING ? DfStyle.Icon.NETWORK_SETTINGS.icon
                : DfStyle.Icon.of(tab).icon;
        Component name = Component.literal(tab.getTranslatedName());
        Tab result = left ? Tab.left(icon, name) : Tab.right(icon, name);
        return result.opens(window(tab));
    }
}
