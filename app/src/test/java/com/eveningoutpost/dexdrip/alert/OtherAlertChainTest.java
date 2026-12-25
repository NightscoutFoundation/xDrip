package com.eveningoutpost.dexdrip.alert;

import static com.google.common.truth.Truth.assertWithMessage;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.services.MissedReadingService;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Notifications;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;

/**
 * Tests that the alerts which are not about a glucose limit sound when they should, and only then:
 * missed reading, persistent high, forecasted low, and rising or falling fast.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class OtherAlertChainTest extends AlertChainTestCase {

    // The words the user sees in each notification.
    private static final int MISSED = R.string.bg_reading_missed;
    private static final int PERSISTENT_HIGH = R.string.persistent_high_for_greater_than;
    private static final int FORECAST_LOW = R.string.low_predicted;
    private static final int RISING = R.string.bg_rising_fast;
    private static final int FALLING = R.string.bg_falling_fast;

    @Before
    public void turnOnTheAlertsAndLetThePhoneRunForAWhile() {
        set("bg_missed_alerts", true);
        set("bg_missed_minutes", "30");
        set("persistent_high_alert_enabled", true);
        set("high_value_is_persistent_high_threshold", false);
        set("persistent_high_threshold", "170");
        set("persistent_high_threshold_mins", "60");
        set("predict_lows_alarm", true);
        set("low_predict_alarm_level", "40");
        set("rising_alert", true);
        set("falling_alert", true);
        // A phone that has just started does not raise a missed reading alert.
        ShadowSystemClock.advanceBy(Duration.ofMinutes(20));
    }

    // :: Missed reading ---------------------------------------------------------------------------------------------------

    /** When no reading has arrived for longer than the chosen time, the alert sounds. */
    @Test
    public void missedReadingSoundsWhenReadingsHaveStopped() {
        // :: Setup
        reading(120, 35);

        // :: Act
        run(MissedReadingService.class);

        // :: Verify
        assertSounding(MISSED);
    }

    /** Before the chosen time has passed it is quiet. */
    @Test
    public void missedReadingIsQuietBeforeTheChosenTime() {
        // :: Setup
        reading(120, 25);

        // :: Act
        run(MissedReadingService.class);

        // :: Verify
        assertQuiet(MISSED);
    }

    /** Turned off, it is quiet. */
    @Test
    public void missedReadingIsQuietWhenTurnedOff() {
        // :: Setup
        set("bg_missed_alerts", false);
        reading(120, 35);

        // :: Act
        run(MissedReadingService.class);

        // :: Verify
        assertQuiet(MISSED);
    }

    /** While all alerts are disabled it is quiet. */
    @Test
    public void missedReadingIsQuietWhileAllAlertsAreDisabled() {
        // :: Setup
        disableAllAlerts();
        reading(120, 35);

        // :: Act
        run(MissedReadingService.class);

        // :: Verify
        assertQuiet(MISSED);
    }

    /** Limited to a time of day, it sounds inside it. */
    @Test
    public void missedReadingSoundsInsideItsTimeOfDay() {
        // :: Setup
        missedReadingOnlyBetween(timeOfDayIn(-60), timeOfDayIn(60));
        reading(120, 35);

        // :: Act
        run(MissedReadingService.class);

        // :: Verify
        assertSounding(MISSED);
    }

    /** Limited to a time of day, it is quiet outside it. */
    @Test
    public void missedReadingIsQuietOutsideItsTimeOfDay() {
        // :: Setup
        missedReadingOnlyBetween(timeOfDayIn(60), timeOfDayIn(120));
        reading(120, 35);

        // :: Act
        run(MissedReadingService.class);

        // :: Verify
        assertQuiet(MISSED);
    }

    // :: Persistent high --------------------------------------------------------------------------------------------------

    /** High for longer than the chosen time, the alert sounds. */
    @Test
    public void persistentHighSoundsAfterTheChosenTime() {
        // :: Act
        staysHighFor(65);

        // :: Verify
        assertSounding(PERSISTENT_HIGH);
    }

    /** Before the chosen time has passed it is quiet. */
    @Test
    public void persistentHighIsQuietBeforeTheChosenTime() {
        // :: Act
        staysHighFor(55);

        // :: Verify
        assertQuiet(PERSISTENT_HIGH);
    }

    /** A visit back in range means the time starts over. */
    @Test
    public void persistentHighStartsOverAfterAReadingInRange() {
        // :: Setup
        staysHighFor(40);
        letTimePass(5);
        reading(150, 0, -0.5);
        run(Notifications.class);
        letTimePass(5);

        // :: Act
        staysHighFor(40);

        // :: Verify
        assertQuiet(PERSISTENT_HIGH);
    }

    /** After a visit back in range, a new high that lasts long enough sounds. */
    @Test
    public void persistentHighSoundsForANewHighAfterAReadingInRange() {
        // :: Setup
        staysHighFor(40);
        letTimePass(5);
        reading(150, 0, -0.5);
        run(Notifications.class);
        letTimePass(5);

        // :: Act
        staysHighFor(65);

        // :: Verify
        assertSounding(PERSISTENT_HIGH);
    }

    /** Turned off, it is quiet. */
    @Test
    public void persistentHighIsQuietWhenTurnedOff() {
        // :: Setup
        set("persistent_high_alert_enabled", false);

        // :: Act
        staysHighFor(65);

        // :: Verify
        assertQuiet(PERSISTENT_HIGH);
    }

    /** While the high alerts are disabled it is quiet. */
    @Test
    public void persistentHighIsQuietWhileHighAlertsAreDisabled() {
        // :: Setup
        set("high_alerts_disabled_until", JoH.tsl() + 2 * Constants.HOUR_IN_MS);

        // :: Act
        staysHighFor(65);

        // :: Verify
        assertQuiet(PERSISTENT_HIGH);
    }

    /** Once raised, it does not sound again for every new reading. */
    @Test
    public void persistentHighDoesNotSoundAgainForTheNextReading() {
        // :: Setup
        staysHighFor(65);
        assertSounding(PERSISTENT_HIGH);
        letTimePass(5);

        // :: Act
        reading(235, 0, 0.5);
        run(Notifications.class);

        // :: Verify
        assertWithMessage("alerts showing").that(showing(context().getString(PERSISTENT_HIGH))).isNotEmpty();
        assertWithMessage("a sound is playing").that(isSoundPlaying()).isFalse();
    }

    /** Still high when the chosen repeat time has passed, it sounds again. */
    @Test
    public void persistentHighSoundsAgainAfterTheRepeatTime() {
        // :: Setup
        set("persistent_high_repeat_mins", "20");
        staysHighFor(65);
        letTimePass(25);

        // :: Act
        reading(235, 0, 0.5);
        run(Notifications.class);

        // :: Verify
        assertSounding(PERSISTENT_HIGH);
    }

    // :: Forecasted low ---------------------------------------------------------------------------------------------------

    /** Falling so that the low limit is reached within the chosen time, the alert sounds. */
    @Test
    public void forecastedLowSoundsWhenALowIsNear() {
        // :: Setup
        steadyFallTo(100, 1.5);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertSounding(FORECAST_LOW);
    }

    /** Falling so slowly that the low is further away than the chosen time, it is quiet. */
    @Test
    public void forecastedLowIsQuietWhenTheLowIsFarAway() {
        // :: Setup
        steadyFallTo(130, 1);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(FORECAST_LOW);
    }

    /** Turned off, it is quiet. */
    @Test
    public void forecastedLowIsQuietWhenTurnedOff() {
        // :: Setup
        set("predict_lows_alarm", false);
        steadyFallTo(100, 1.5);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(FORECAST_LOW);
    }

    /** While the low alerts are disabled it is quiet. */
    @Test
    public void forecastedLowIsQuietWhileLowAlertsAreDisabled() {
        // :: Setup
        set("low_alerts_disabled_until", JoH.tsl() + Constants.HOUR_IN_MS);
        steadyFallTo(100, 1.5);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(FORECAST_LOW);
    }

    // :: Rising and falling fast ------------------------------------------------------------------------------------------

    /** Falling faster than the chosen rate, the alert sounds. */
    @Test
    public void fallingFastSounds() {
        // :: Setup
        set("predict_lows_alarm", false); // so that only the fast fall can sound
        steadyFallTo(200, 3);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertSounding(FALLING);
    }

    /** Falling slower than the chosen rate, it is quiet. */
    @Test
    public void fallingSlowlyIsQuiet() {
        // :: Setup
        set("predict_lows_alarm", false); // so that only the fast fall can sound
        steadyFallTo(200, 1);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(FALLING);
    }

    /** Rising faster than the chosen rate, the alert sounds. */
    @Test
    public void risingFastSounds() {
        // :: Setup
        steadyFallTo(160, -3);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertSounding(RISING);
    }

    /** Rising slower than the chosen rate, it is quiet. */
    @Test
    public void risingSlowlyIsQuiet() {
        // :: Setup
        steadyFallTo(160, -1);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(RISING);
    }

    /** Turned off, a fast fall is quiet. */
    @Test
    public void fallingFastIsQuietWhenTurnedOff() {
        // :: Setup
        set("predict_lows_alarm", false); // so that only the fast fall can sound
        set("falling_alert", false);
        steadyFallTo(200, 3);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(FALLING);
    }

    /** Turned off, a fast rise is quiet. */
    @Test
    public void risingFastIsQuietWhenTurnedOff() {
        // :: Setup
        set("rising_alert", false);
        steadyFallTo(160, -3);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(RISING);
    }

    /** While all alerts are disabled, neither a fast fall nor a forecasted low makes a sound. */
    @Test
    public void fallingFastTowardsALowIsQuietWhileAllAlertsAreDisabled() {
        // :: Setup
        disableAllAlerts();
        steadyFallTo(100, 3);

        // :: Act
        run(Notifications.class);

        // :: Verify
        assertQuiet(FALLING);
        assertQuiet(FORECAST_LOW);
    }

    // ---------------------------------------------------------------------------------------------------------------------

    private void disableAllAlerts() {
        set("alerts_disabled_until", JoH.tsl() + Constants.HOUR_IN_MS);
    }

    private void missedReadingOnlyBetween(int from, int to) {
        set("missed_readings_all_day", false);
        set("missed_readings_start", from);
        set("missed_readings_end", to);
    }

    /** A high and slowly rising reading arrives every five minutes for this long. */
    private void staysHighFor(int minutes) {
        for (int passed = 0; passed <= minutes; passed += 5) {
            if (passed > 0) letTimePass(5);
            reading(200 + passed * 0.5, 0, 0.5);
            run(Notifications.class);
        }
    }

    /** An hour of readings that ends now at the given value. A negative rate is a rise. */
    private static void steadyFallTo(double mgdl, double mgdlPerMinute) {
        for (int ago = 60; ago >= 0; ago -= 5) {
            reading(mgdl + ago * mgdlPerMinute, ago, -mgdlPerMinute);
        }
    }

    /** The user sees this alert and hears a sound. */
    private void assertSounding(int alert) {
        assertWithMessage("alerts showing").that(showing(context().getString(alert))).isNotEmpty();
        assertWithMessage("a sound is playing").that(isSoundPlaying()).isTrue();
    }

    /** The user does not see this alert and hears nothing. */
    private void assertQuiet(int alert) {
        assertWithMessage("alerts showing").that(showing(context().getString(alert))).isEmpty();
        assertWithMessage("a sound is playing").that(isSoundPlaying()).isFalse();
    }
}
