package dimensionalflux.client.screen;

import dimensionalflux.client.gui.EnumNavigationTab;
import steelframe.api.screen.Window;

/** The windows of the navigation tabs. */
final class Windows {

    private Windows() {
    }

    static Window create(DeviceScreen screen, EnumNavigationTab tab) {
        return switch (tab) {
            case TAB_SELECTION -> SelectionWindow.create(screen);
            case TAB_CREATE -> NetworkFormWindow.create(screen);
            case TAB_SETTING -> NetworkFormWindow.edit(screen);
            case TAB_MEMBER -> MembersWindow.create(screen);
            case TAB_WIRELESS -> WirelessWindow.create(screen);
            case TAB_STATISTICS -> StatisticsWindow.create(screen);
            case TAB_CONNECTION -> ConnectionsWindow.create(screen);
            case TAB_HOME -> throw new IllegalArgumentException("Home is the panel, not a window");
        };
    }
}
