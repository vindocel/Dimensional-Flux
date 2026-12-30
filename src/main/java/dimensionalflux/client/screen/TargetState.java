package dimensionalflux.client.screen;

import dimensionalflux.client.gui.DfStyle;
import dimensionalflux.client.render.LockMarks;
import dimensionalflux.client.render.TeslaViewportCache;
import dimensionalflux.common.device.LockMark;
import dimensionalflux.common.device.TileTeslaBroadcaster;
import steelframe.api.theme.StatusColor;
import steelframe.api.theme.Theme;

/** What a Tesla Broadcaster does with a machine of its area, and how the machine list and the 3D preview mark it. */
enum TargetState {
    /** The broadcaster feeds it. */
    POWERED,
    /** A Receiver feeds it first and the broadcaster completes the rest. */
    WITH_RECEIVER,
    /** A Receiver is mounted on it, so the broadcaster leaves it alone. */
    LEFT_TO_RECEIVER,
    /** The player switched it off. */
    OFF;

    static TargetState of(TileTeslaBroadcaster tesla, TeslaViewportCache.Machine machine) {
        var pos = tesla.getBlockPos().offset(machine.offset());
        if (!tesla.isTargetEnabled(pos)) return OFF;
        if (!machine.receiver()) return POWERED;
        return tesla.isUsedWithReceiver(pos) ? WITH_RECEIVER : LEFT_TO_RECEIVER;
    }

    /** Whether the broadcaster gives the machine no energy. */
    boolean locked() {
        return this == LEFT_TO_RECEIVER || this == OFF;
    }

    /** Whether the machine is shown with an outline and a padlock: the locked ones and those a Receiver feeds too. */
    boolean marked() {
        return this != POWERED;
    }

    /** The padlock of a marked machine: open when the broadcaster feeds it too. */
    DfStyle.Icon icon() {
        return this == WITH_RECEIVER ? DfStyle.Icon.LOCK_OPEN : DfStyle.Icon.LOCK;
    }

    /** The outline and stripe on the panel of a marked machine. */
    int frameColor() {
        return switch (this) {
            case OFF -> StatusColor.RED.switchFill;
            case WITH_RECEIVER -> StatusColor.GREEN.switchFill;
            default -> StatusColor.YELLOW.switchFill;
        };
    }

    /** The padlock and text on the panel of a marked machine. */
    int inkColor(Theme theme) {
        return switch (this) {
            case OFF -> theme.errorColor();
            case WITH_RECEIVER -> theme.dark() ? 0xFF6FDC7E : 0xFF1F6E30;
            default -> theme.warningColor();
        };
    }

    /** The outline and padlock over the dark 3D preview of a marked machine. */
    int previewColor() {
        return LockMarks.color(switch (this) {
            case OFF -> LockMark.Kind.OFF;
            case WITH_RECEIVER -> LockMark.Kind.SHARED;
            default -> LockMark.Kind.RECEIVER;
        });
    }
}
