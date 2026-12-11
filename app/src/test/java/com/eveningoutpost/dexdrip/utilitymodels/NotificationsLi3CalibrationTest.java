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
 * Tests for the calibration reminders {@link Notifications} raises for a Li3 sensor. Li3 starts calibrated, so a
 * sensor that has not been calibrated twice is never asked for a finger-stick.
 *
 * @author Asbjørn Aarrestad - 2026-12-08
 */
public class NotificationsLi3CalibrationTest extends RobolectricTestWithConfig {

    private static final String CALIBRATION_NOTIFICATIONS = "calibration_notifications";
    private static final String REMINDER_RATE_LIMIT = "calibration-request-notification";
    private static final int CALIBRATION_NOTIFICATION_ID = 2;
    private static final int EXTRA_CALIBRATION_NOTIFICATION_ID = 4;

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
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
        JoH.clearRatelimit(REMINDER_RATE_LIMIT);
        clearStoredData();
    }

    /** With two finger-sticks stored, the reminder is raised as for other collectors. */
    @Test
    public void reminder_li3CalibratedTwice_raised() {
        // :: Setup
        calibratedTwice();

        // :: Act
        runNotifications();

        // :: Verify
        assertThat(notificationManager().getNotification(CALIBRATION_NOTIFICATION_ID)).isNotNull();
    }

    /** A Li3 sensor that was never calibrated is not asked for a finger-stick. */
    @Test
    public void reminder_li3NoCalibration_notRaised() {
        // :: Setup
        readings();

        // :: Act
        runNotifications();

        // :: Verify
        assertThat(notificationManager().getNotification(CALIBRATION_NOTIFICATION_ID)).isNull();
        assertThat(notificationManager().getNotification(EXTRA_CALIBRATION_NOTIFICATION_ID)).isNull();
    }

    /** A Li3 sensor calibrated once is not asked for a second finger-stick. */
    @Test
    public void reminder_li3CalibratedOnce_notRaised() {
        // :: Setup
        readings();
        Calibration.create(105, RuntimeEnvironment.application);
        JoH.clearRatelimit(REMINDER_RATE_LIMIT);

        // :: Act
        runNotifications();

        // :: Verify
        assertThat(notificationManager().getNotification(CALIBRATION_NOTIFICATION_ID)).isNull();
        assertThat(notificationManager().getNotification(EXTRA_CALIBRATION_NOTIFICATION_ID)).isNull();
    }

    // ================================================================================================================

    /** Three flat readings with a raw value, as Li3 stores them, and no reminder held back by the rate limit. */
    private void readings() {
        for (int minutesAgo = 10; minutesAgo >= 0; minutesAgo -= 5) {
            BgReading reading = BgReading.bgReadingInsertFromGluPro(100, now - minutesAgo * MINUTE_IN_MS, "Li3");
            reading.raw_data = 100;
            reading.filtered_data = 100;
            reading.age_adjusted_raw_value = 100;
            reading.save();
        }
        JoH.clearRatelimit(REMINDER_RATE_LIMIT);
    }

    /** Three flat readings with a raw value and two finger-sticks, so a reminder is due right away. */
    private void calibratedTwice() {
        readings();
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
