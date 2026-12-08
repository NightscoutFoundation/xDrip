package com.eveningoutpost.dexdrip.utilitymodels;

import static com.eveningoutpost.dexdrip.utilitymodels.Constants.HOUR_IN_MS;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.MINUTE_IN_MS;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.cgm.li3.Li3Store;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.Calibration;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.UserNotification;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;

import java.util.UUID;

/**
 * Tests for the calibration reminders {@link Notifications} raises for a Li3 sensor. With calibration not allowed,
 * Li3 is not calibrated, so no reminder is raised even when calibrations from before are still stored.
 *
 * @author Asbjørn Aarrestad - 2026-12-08
 */
public class NotificationsLi3CalibrationTest extends RobolectricTestWithConfig {

    private static final String CALIBRATION_NOTIFICATIONS = "calibration_notifications";
    private static final String REMINDER_RATE_LIMIT = "calibration-request-notification";
    private static final int CALIBRATION_NOTIFICATION_ID = 2;

    private long now;

    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        clearStoredData();
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        // Notifications reads this through the context's preferences, not through Pref
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.application)
                .edit().putBoolean(CALIBRATION_NOTIFICATIONS, true).commit();
        now = JoH.tsl();
        Sensor.create(now - 12 * HOUR_IN_MS, UUID.randomUUID().toString());
    }

    @After
    public void tearDown() {
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.application)
                .edit().remove(CALIBRATION_NOTIFICATIONS).commit();
        Pref.removeItem(Li3Store.PREF_CALIBRATION);
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
        JoH.clearRatelimit(REMINDER_RATE_LIMIT);
        clearStoredData();
    }

    /** With calibration on and two finger-sticks stored, the reminder is raised as for other collectors. */
    @Test
    public void reminder_li3CalibrationOn_raised() {
        // :: Setup
        calibratedTwice();

        // :: Act
        runNotifications();

        // :: Verify
        assertThat(notificationManager().getNotification(CALIBRATION_NOTIFICATION_ID)).isNotNull();
    }

    /**
     * With calibration turned off where the settings screen could not start fresh, as when settings are loaded from a
     * file, the stored finger-sticks raise no reminder.
     */
    @Test
    public void reminder_li3CalibrationOff_notRaised() {
        // :: Setup
        calibratedTwice();
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, false);

        // :: Act
        runNotifications();

        // :: Verify
        assertThat(notificationManager().getNotification(CALIBRATION_NOTIFICATION_ID)).isNull();
    }

    // ================================================================================================================

    /** Three flat readings with a raw value and two finger-sticks, so a reminder is due right away. */
    private void calibratedTwice() {
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, true);
        for (int minutesAgo = 10; minutesAgo >= 0; minutesAgo -= 5) {
            BgReading reading = BgReading.bgReadingInsertFromGluPro(100, now - minutesAgo * MINUTE_IN_MS, "Li3");
            reading.raw_data = 100;
            reading.filtered_data = 100;
            reading.age_adjusted_raw_value = 100;
            reading.save();
        }
        Calibration.create(105, RuntimeEnvironment.application);
        Calibration.create(105, RuntimeEnvironment.application);
        JoH.clearRatelimit(REMINDER_RATE_LIMIT);
    }

    private static void runNotifications() {
        Robolectric.buildIntentService(Notifications.class).create().get().onHandleIntent(new Intent());
    }

    private static org.robolectric.shadows.ShadowNotificationManager notificationManager() {
        return shadowOf((NotificationManager) RuntimeEnvironment.application.getSystemService(Context.NOTIFICATION_SERVICE));
    }

    private static void clearStoredData() {
        UserNotification.DeleteNotificationByType("calibration_alert");
        Calibration.deleteAll();
        BgReading.deleteALL();
        Sensor.deleteAll();
    }
}
