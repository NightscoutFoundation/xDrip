package com.eveningoutpost.dexdrip.alert;

import static com.google.common.truth.Truth.assertWithMessage;

import com.eveningoutpost.dexdrip.models.AlertType;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.AlertPlayer;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Notifications;

import org.junit.Before;
import org.junit.Test;

import java.util.List;

/**
 * Tests that the glucose level alerts a user has set up sound when they should, and only then.
 * <p>
 * Every test lets readings arrive and checks which alert the user sees, and whether the phone makes a sound.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class GlucoseAlertChainTest extends AlertChainTestCase {

    private static final String URGENT_LOW = "Urgent low";
    private static final String LOW = "Low";
    private static final String HIGH = "High";
    private static final String VERY_HIGH = "Very high";

    @Before
    public void addTheAlertsOfAUser() {
        allDayAlert(URGENT_LOW, false, 55);
        allDayAlert(LOW, false, 70);
        allDayAlert(HIGH, true, 180);
        allDayAlert(VERY_HIGH, true, 250);
    }

    // :: Which alert ------------------------------------------------------------------------------------------------------

    /** A reading below the low limit sounds the low alert. */
    @Test
    public void lowReadingSoundsTheLowAlert() {
        // :: Act
        newReading(65);

        // :: Verify
        assertSounding(LOW);
    }

    /** The limit itself counts as low. */
    @Test
    public void readingAtTheLowLimitSoundsTheLowAlert() {
        // :: Act
        newReading(70);

        // :: Verify
        assertSounding(LOW);
    }

    /** A reading just above the low limit is in range. */
    @Test
    public void readingJustAboveTheLowLimitIsQuiet() {
        // :: Act
        newReading(71);

        // :: Verify
        assertQuiet();
    }

    /** Below both low limits it is the urgent alert that sounds, not the milder one. */
    @Test
    public void readingBelowBothLowLimitsSoundsTheUrgentAlert() {
        // :: Act
        newReading(50);

        // :: Verify
        assertSounding(URGENT_LOW);
    }

    /** The limit itself counts as high. */
    @Test
    public void readingAtTheHighLimitSoundsTheHighAlert() {
        // :: Act
        newReading(180);

        // :: Verify
        assertSounding(HIGH);
    }

    /** A reading just below the high limit is in range. */
    @Test
    public void readingJustBelowTheHighLimitIsQuiet() {
        // :: Act
        newReading(179);

        // :: Verify
        assertQuiet();
    }

    /** Above both high limits it is the higher alert that sounds. */
    @Test
    public void readingAboveBothHighLimitsSoundsTheHigherAlert() {
        // :: Act
        newReading(260);

        // :: Verify
        assertSounding(VERY_HIGH);
    }

    // :: Turned off -------------------------------------------------------------------------------------------------------

    /** An alert that is turned off stays quiet. */
    @Test
    public void alertThatIsTurnedOffIsQuiet() {
        // :: Setup
        AlertType.remove_all();
        alert(LOW, false, 70, true, 0, 0, false);

        // :: Act
        newReading(65);

        // :: Verify
        assertQuiet();
    }

    /** While all alerts are disabled a low reading is quiet. */
    @Test
    public void lowReadingIsQuietWhileAllAlertsAreDisabled() {
        // :: Setup
        set("alerts_disabled_until", inOneHour());

        // :: Act
        newReading(50);

        // :: Verify
        assertQuiet();
    }

    /** Once the time all alerts were disabled for has passed, a low reading sounds again. */
    @Test
    public void lowReadingSoundsWhenTheTimeAlertsWereDisabledForHasPassed() {
        // :: Setup
        set("alerts_disabled_until", inOneHour());
        letTimePass(61);

        // :: Act
        newReading(65);

        // :: Verify
        assertSounding(LOW);
    }

    /** Disabling the low alerts silences a low reading. */
    @Test
    public void lowReadingIsQuietWhileLowAlertsAreDisabled() {
        // :: Setup
        set("low_alerts_disabled_until", inOneHour());

        // :: Act
        newReading(65);

        // :: Verify
        assertQuiet();
    }

    /** Disabling the low alerts leaves the high ones working. */
    @Test
    public void highReadingSoundsWhileLowAlertsAreDisabled() {
        // :: Setup
        set("low_alerts_disabled_until", inOneHour());

        // :: Act
        newReading(200);

        // :: Verify
        assertSounding(HIGH);
    }

    /** Disabling the high alerts silences a high reading. */
    @Test
    public void highReadingIsQuietWhileHighAlertsAreDisabled() {
        // :: Setup
        set("high_alerts_disabled_until", inOneHour());

        // :: Act
        newReading(200);

        // :: Verify
        assertQuiet();
    }

    /** Disabling the high alerts leaves the low ones working. */
    @Test
    public void lowReadingSoundsWhileHighAlertsAreDisabled() {
        // :: Setup
        set("high_alerts_disabled_until", inOneHour());

        // :: Act
        newReading(65);

        // :: Verify
        assertSounding(LOW);
    }

    // :: Time of day ------------------------------------------------------------------------------------------------------

    /** An alert limited to a time of day sounds inside it. */
    @Test
    public void alertSoundsInsideItsTimeOfDay() {
        // :: Setup
        AlertType.remove_all();
        alert(LOW, false, 70, false, timeOfDayIn(-60), timeOfDayIn(60), true);

        // :: Act
        newReading(65);

        // :: Verify
        assertSounding(LOW);
    }

    /** An alert limited to a time of day is quiet outside it. */
    @Test
    public void alertIsQuietOutsideItsTimeOfDay() {
        // :: Setup
        AlertType.remove_all();
        alert(LOW, false, 70, false, timeOfDayIn(60), timeOfDayIn(120), true);

        // :: Act
        newReading(65);

        // :: Verify
        assertQuiet();
    }

    // :: Snooze -----------------------------------------------------------------------------------------------------------

    /** An alert nobody has answered sounds again when the next reading is still low. */
    @Test
    public void unansweredAlertSoundsAgain() {
        // :: Setup
        newReading(65);
        letTimePass(5);

        // :: Act
        newReading(64);

        // :: Verify
        assertSounding(LOW);
    }

    /** Snoozing an alert stops the sound at once and takes the notification away. */
    @Test
    public void snoozingStopsTheSound() {
        // :: Setup
        newReading(65);
        assertSounding(LOW);

        // :: Act
        snooze(20);

        // :: Verify
        assertQuiet();
    }

    /** A snoozed alert stays quiet when the next reading is still low. */
    @Test
    public void snoozedAlertStaysQuiet() {
        // :: Setup
        newReading(65);
        snooze(20);
        letTimePass(5);

        // :: Act
        newReading(64);

        // :: Verify
        assertQuiet();
    }

    /** When the snooze has run out and the reading is still low, the alert sounds again. */
    @Test
    public void alertSoundsAgainWhenTheSnoozeHasRunOut() {
        // :: Setup
        newReading(65);
        snooze(20);
        letTimePass(25);

        // :: Act
        newReading(64);

        // :: Verify
        assertSounding(LOW);
    }

    /** Snoozing the low alert does not hold back the urgent one. */
    @Test
    public void urgentLowSoundsThroughASnoozedLow() {
        // :: Setup
        newReading(65);
        snooze(20);
        letTimePass(5);

        // :: Act
        newReading(50);

        // :: Verify
        assertSounding(URGENT_LOW);
    }

    /** Snoozing the high alert does not hold back the higher one. */
    @Test
    public void veryHighSoundsThroughASnoozedHigh() {
        // :: Setup
        newReading(200);
        snooze(20);
        letTimePass(5);

        // :: Act
        newReading(260);

        // :: Verify
        assertSounding(VERY_HIGH);
    }

    /** When a snoozed urgent low eases to a low, the snooze still holds. */
    @Test
    public void lowStaysQuietWhileTheUrgentLowIsSnoozed() {
        // :: Setup
        newReading(50);
        snooze(20);
        letTimePass(5);

        // :: Act
        newReading(65);

        // :: Verify
        assertQuiet();
    }

    /** Snoozing a high alert never holds back a low one. */
    @Test
    public void lowSoundsThroughASnoozedHigh() {
        // :: Setup
        newReading(200);
        snooze(20);
        letTimePass(5);

        // :: Act
        newReading(65);

        // :: Verify
        assertSounding(LOW);
    }

    /** Snoozing a low alert never holds back a high one. */
    @Test
    public void highSoundsThroughASnoozedLow() {
        // :: Setup
        newReading(65);
        snooze(20);
        letTimePass(5);

        // :: Act
        newReading(200);

        // :: Verify
        assertSounding(HIGH);
    }

    /** A short visit back in range does not cancel the snooze. */
    @Test
    public void snoozeSurvivesAReadingInRange() {
        // :: Setup
        newReading(65);
        snooze(20);
        letTimePass(5);
        newReading(75);
        letTimePass(5);

        // :: Act
        newReading(69);

        // :: Verify
        assertQuiet();
    }

    // :: Already getting better -------------------------------------------------------------------------------------------

    /** With smart alerting on, a low that is already on its way up is not announced. */
    @Test
    public void risingLowIsQuietWithSmartAlerting() {
        // :: Setup
        set("smart_alerting", true);
        reading(50, 10);
        reading(56, 5);

        // :: Act
        newReading(65);

        // :: Verify
        assertQuiet();
    }

    /** With smart alerting off, the same low is announced. */
    @Test
    public void risingLowSoundsWithoutSmartAlerting() {
        // :: Setup
        set("smart_alerting", false);
        reading(50, 10);
        reading(56, 5);

        // :: Act
        newReading(65);

        // :: Verify
        assertSounding(LOW);
    }

    /** With smart alerting on, a low that is still falling is announced. */
    @Test
    public void fallingLowSoundsWithSmartAlerting() {
        // :: Setup
        set("smart_alerting", true);
        reading(80, 10);
        reading(72, 5);

        // :: Act
        newReading(65);

        // :: Verify
        assertSounding(LOW);
    }

    // ---------------------------------------------------------------------------------------------------------------------

    private void newReading(double mgdl) {
        reading(mgdl, 0);
        run(Notifications.class);
    }

    /** Does what the snooze screen does when the user picks a number of minutes. */
    private static void snooze(int minutes) {
        AlertPlayer.getPlayer().Snooze(context(), minutes);
    }

    private static long inOneHour() {
        return JoH.tsl() + Constants.HOUR_IN_MS;
    }

    private static void allDayAlert(String name, boolean above, double limit) {
        alert(name, above, limit, true, 0, 0, true);
    }

    private static void alert(String name, boolean above, double limit, boolean allDay, int from, int to, boolean active) {
        AlertType.add_alert(name, name, above, limit, allDay, 1, null, from, to, true, true, 20, false, active);
    }

    /** The user sees this alert, and no other glucose alert, and hears it. */
    private void assertSounding(String alert) {
        assertWithMessage("alerts showing").that(alertsShowing()).containsExactly(alert);
        assertWithMessage("a sound is playing").that(isSoundPlaying()).isTrue();
    }

    /** The user sees no glucose alert and hears nothing. */
    private void assertQuiet() {
        assertWithMessage("alerts showing").that(alertsShowing()).isEmpty();
        assertWithMessage("a sound is playing").that(isSoundPlaying()).isFalse();
    }

    private static List<String> alertsShowing() {
        return showing(URGENT_LOW, LOW, HIGH, VERY_HIGH);
    }
}
