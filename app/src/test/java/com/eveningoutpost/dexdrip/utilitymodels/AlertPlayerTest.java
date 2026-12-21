package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertWithMessage;

import android.content.Context;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class AlertPlayerTest extends RobolectricTestWithConfig {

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
    public void stopAlert_preservesMissedReadingAlertTag() {
        // :: Setup
        AlertPlayer.activeTag = "bg_missed_alerts";

        // :: Act (simulates FileBasedNotifications finding no active glucose level alert)
        AlertPlayer.getPlayer().stopAlert(context, false, true);

        // :: Verify
        assertWithMessage("Missed reading alert should not be stopped when no glucose level alert is active")
                .that(AlertPlayer.activeTag)
                .isEqualTo("bg_missed_alerts");
    }

    @Test
    public void stopAlert_clearsHighGlucoseLevelAlertTag() {
        // :: Setup
        AlertPlayer.activeTag = "high_glucose_level";

        // :: Act
        AlertPlayer.getPlayer().stopAlert(context, false, true);

        // :: Verify
        assertWithMessage("High glucose level alert should be cleared by stopAlert")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }

    @Test
    public void stopAlert_clearsLowGlucoseLevelAlertTag() {
        // :: Setup
        AlertPlayer.activeTag = "low_glucose_level";

        // :: Act
        AlertPlayer.getPlayer().stopAlert(context, false, true);

        // :: Verify
        assertWithMessage("Low glucose level alert should be cleared by stopAlert")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }

    @Test
    public void snooze_clearsNonGlucoseLevelAlertTag() {
        // :: Setup
        AlertPlayer.activeTag = "bg_missed_alerts";

        // :: Act (explicit snooze passes forceStopAudio = true)
        AlertPlayer.getPlayer().Snooze(context, 10, false);

        // :: Verify
        assertWithMessage("Explicit Snooze should stop any active alert including non-glucose-level alerts")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }

    @Test
    public void stopAlert_whenNoActiveAlert_remainsEmpty() {
        // :: Setup
        AlertPlayer.activeTag = "";

        // :: Act
        AlertPlayer.getPlayer().stopAlert(context, false, true);

        // :: Verify
        assertWithMessage("activeTag should remain empty when no alert is active")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }

}
