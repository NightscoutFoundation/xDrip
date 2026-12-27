package com.eveningoutpost.dexdrip;

import com.eveningoutpost.dexdrip.utilitymodels.NanoStatus;

import org.robolectric.android.controller.ActivityController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Closes the {@link Home} screens a test opened.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
final class HomeScreens {

    private static final long STOP_TIMEOUT_MS = 5000;

    private HomeScreens() {
    }

    /**
     * Closes the screens and ends their status threads. A closed Home can leave them running for several seconds,
     * and one of them reads the current sensor, which disturbs a later test that is changing it.
     * <p>
     * A screen that failed while opening is skipped, so the rest of the clean-up still runs.
     */
    static void close(List<ActivityController<Home>> screens) {
        try {
            for (ActivityController<Home> screen : screens) {
                screen.close();
            }
        } finally {
            stopStatusThreads();
        }
    }

    private static void stopStatusThreads() {
        for (Map.Entry<Thread, StackTraceElement[]> thread : Thread.getAllStackTraces().entrySet()) {
            if (thread.getKey() != Thread.currentThread() && isStatusThread(thread.getValue())) {
                stop(thread.getKey());
            }
        }
    }

    private static boolean isStatusThread(StackTraceElement[] stack) {
        return Arrays.stream(stack).anyMatch(frame -> frame.getMethodName().equals("run")
                && frame.getClassName().startsWith(NanoStatus.class.getName() + "$"));
    }

    private static void stop(Thread thread) {
        thread.interrupt();
        try {
            thread.join(STOP_TIMEOUT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
