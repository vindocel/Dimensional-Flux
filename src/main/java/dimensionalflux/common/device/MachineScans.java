package dimensionalflux.common.device;

import java.util.ArrayList;
import java.util.List;

/**
 * Looks for machines at the one moment of the tick when every machine can answer: after the world ticked and before
 * any network delivers energy. A machine with an input limit per tick takes nothing between a delivery that filled
 * that limit and its own next tick, so at any other moment a machine fed by a Receiver may look like it has no input.
 * Server only.
 */
public final class MachineScans {

    private static List<Runnable> sPending = new ArrayList<>();

    private MachineScans() {
    }

    /** Runs a scan before the networks next deliver energy. */
    public static void schedule(Runnable scan) {
        sPending.add(scan);
    }

    /** Runs the scans asked for since the last tick, before the networks move energy. */
    public static void run() {
        if (sPending.isEmpty()) return;
        List<Runnable> scans = sPending;
        sPending = new ArrayList<>();
        scans.forEach(Runnable::run);
    }

    /** Forgets the pending scans when the server stops. */
    public static void clear() {
        sPending = new ArrayList<>();
    }
}
