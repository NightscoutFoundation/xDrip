package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertWithMessage;

import android.content.Context;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class NotificationsTest extends RobolectricTestWithConfig {

    private Context context;

    @Before
    public void setUp() {
        context = xdrip.getAppContext();
        AlertPlayer.activeTag = "";
    }

    @After
    public void tearDown() {
        AlertPlayer.activeTag = "";
    }

    @Test
    public void stopGlucoseLevelAlertIfSafe_preservesMissedReadingAlertTag() {
        // :: Setup
        AlertPlayer.activeTag = "bg_missed_alerts";

        // :: Act
        Notifications.stopGlucoseLevelAlertIfSafe(context, false, true);

        // :: Verify
        assertWithMessage("Missed reading alert should not be stopped by background glucose alert checks")
                .that(AlertPlayer.activeTag)
                .isEqualTo("bg_missed_alerts");
    }

    @Test
    public void stopGlucoseLevelAlertIfSafe_clearsHighGlucoseLevelAlertTag() {
        // :: Setup
        AlertPlayer.activeTag = "high_glucose_level";

        // :: Act
        Notifications.stopGlucoseLevelAlertIfSafe(context, false, true);

        // :: Verify
        assertWithMessage("High glucose level alert should be cleared when no longer active")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }

    @Test
    public void stopGlucoseLevelAlertIfSafe_clearsLowGlucoseLevelAlertTag() {
        // :: Setup
        AlertPlayer.activeTag = "low_glucose_level";

        // :: Act
        Notifications.stopGlucoseLevelAlertIfSafe(context, false, true);

        // :: Verify
        assertWithMessage("Low glucose level alert should be cleared when no longer active")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }

    @Test
    public void stopGlucoseLevelAlertIfSafe_whenNoActiveAlert_remainsEmpty() {
        // :: Setup
        AlertPlayer.activeTag = "";

        // :: Act
        Notifications.stopGlucoseLevelAlertIfSafe(context, false, true);

        // :: Verify
        assertWithMessage("activeTag should remain empty when no alert is active")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }
}
