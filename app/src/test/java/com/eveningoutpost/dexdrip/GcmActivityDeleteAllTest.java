package com.eveningoutpost.dexdrip;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.models.JoH;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLog;

import static com.google.common.truth.Truth.assertThat;

/**
 * Behavioural tests for the delete of all treatments that {@link GcmActivity#push_delete_all_treatments} sends.
 * <p>
 * Receivers ignore a delete-all without a payload, so the sender must include one. The message is sent on a
 * background thread, and the line it logs before encrypting is what shows the payload.
 *
 * @author Asbjørn Aarrestad - 2026.11
 */
public class GcmActivityDeleteAllTest extends RobolectricTestWithConfig {

    private static final String TAG = "jamorham gcmactivity";
    private static final long WAIT_MS = 5_000;

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.getApplication()); // force re-bind to current Robolectric app
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear()
                .putString("dex_collection_method", "Follower").commit();
        Home.resetFollowerCacheForTests();
        GcmActivity.cease_all_activity = false;
        ShadowLog.clear();
        // Without a token the send stops before the network, so this test never sends anything.
        assertThat(GcmActivity.token).isNull();
    }

    /** Empties the send queue and the store, then caches "not a follower", so later tests in the shared JVM see neither. */
    @After
    public void tearDown() {
        synchronized (GcmActivity.gcm_queue) {
            GcmActivity.gcm_queue.clear();
        }
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        Home.resetFollowerCacheForTests();
        Home.get_follower();
    }

    // ===== Sending ===================================================================================================

    /** A delete of all treatments is sent with the sender's time as its payload. */
    @Test
    public void deleteAllIsSentWithTheTime() throws InterruptedException {
        // :: Setup
        final long before = JoH.tsl();

        // :: Act
        GcmActivity.push_delete_all_treatments();

        // :: Verify
        final String payload = sentDeleteAllPayload();
        assertThat(payload).matches("\\d+");
        assertThat(Long.parseLong(payload)).isAtLeast(before);
    }

    // ===== Helpers ===================================================================================================

    /** Waits for the send thread to log the delete-all, and returns its payload, or null if it never did. */
    private static String sentDeleteAllPayload() throws InterruptedException {
        final String marker = " dat ";
        final long until = JoH.tsl() + WAIT_MS;
        while (JoH.tsl() < until) {
            for (final ShadowLog.LogItem item : ShadowLog.getLogsForTag(TAG)) {
                if (item.msg.startsWith("Sendmessage called: ") && item.msg.contains(marker)) {
                    return item.msg.substring(item.msg.indexOf(marker) + marker.length());
                }
            }
            Thread.sleep(20);
        }
        return null;
    }
}
