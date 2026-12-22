package com.eveningoutpost.dexdrip;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.content.Intent;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.NumberPicker;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.eassist.AlertTracker;
import com.eveningoutpost.dexdrip.models.ActiveBgAlert;
import com.eveningoutpost.dexdrip.models.AlertType;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.AlertPlayer;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowToast;

import java.time.Duration;

/**
 * Behavioural tests for snoozing a glucose alert with the volume buttons
 * ({@link SnoozeActivity#volumeKeySnooze}), and for the two screens that come up by themselves when
 * an alert is raised: the alert screen on the lock screen and the snooze screen over other apps.
 * <p>
 * The double-press state and the rate limits of {@link AlertPlayer#OpportunisticSnooze()} are static,
 * and {@link Pref} keeps its preferences across tests, so every test starts by resetting them.
 */
public class SnoozeVolumeKeyTest extends RobolectricTestWithConfig {

    private static final String LOW = "test-low-uuid";
    private static final String URGENT_LOW = "test-urgent-low-uuid";
    private static final int DOWN = KeyEvent.KEYCODE_VOLUME_DOWN;
    private static final int UP = KeyEvent.KEYCODE_VOLUME_UP;

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        ActiveBgAlert.ClearData();
        AlertType.remove_all();
        JoH.clearRatelimit("opp-snooze-check");
        JoH.clearRatelimit("opportunistic-snooze-toast");
        JoH.clearRatelimit("alert-tracker-eval");
        SnoozeActivity.resetVolumeKeyConfirmation();
        Pref.setBoolean("buttons_silence_alert", true);
        idle();
        ShadowToast.reset();
    }

    @After
    public void tearDown() {
        idle();
        ActiveBgAlert.ClearData();
        AlertType.remove_all();
        SnoozeActivity.resetVolumeKeyConfirmation();
    }

    // ===== The double press ==========================================================================================

    /** Without an active alert the volume buttons do nothing here and keep their normal function. */
    @Test
    public void withoutAlert_pressesDoNothingAndButtonsAreNotReserved() {
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();

        assertThat(ActiveBgAlert.getOnly()).isNull();
        assertThat(SnoozeActivity.volumeKeyConsumed(DOWN)).isFalse();
    }

    /** One press never snoozes; the second press on the same button snoozes for the alert's own time. */
    @Test
    public void secondPressOnSameButtonSnoozesForTheAlertsDefaultTime() {
        lowAlertType(20);
        alerting(LOW);
        assertThat(SnoozeActivity.volumeKeyConsumed(DOWN)).isTrue();

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        assertWithMessage("one press does not snooze").that(snoozed()).isFalse();

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isTrue();
        assertThat(snoozed()).isTrue();
        assertThat(minutesUntilNextAlert()).isEqualTo(20);
        assertWithMessage("buttons are released once snoozed").that(SnoozeActivity.volumeKeyConsumed(DOWN)).isFalse();
    }

    /** Volume down followed by volume up is not a double press. */
    @Test
    public void twoDifferentButtonsDoNotSnooze() {
        lowAlertType(20);
        alerting(LOW);

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(UP))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();

        assertThat(snoozed()).isFalse();
    }

    /** The repeat events of a button that is held down do not count as a second press. */
    @Test
    public void heldButtonDoesNotSnooze() {
        lowAlertType(20);
        alerting(LOW);

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        for (int i = 0; i < 20; i++) {
            assertThat(SnoozeActivity.volumeKeySnooze(held(DOWN))).isFalse();
        }

        assertThat(snoozed()).isFalse();
    }

    /** A second press later than 1.5 seconds starts over as a first press. */
    @Test
    public void secondPressAfterTheWindowDoesNotSnooze() throws InterruptedException {
        lowAlertType(20);
        alerting(LOW);

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        Thread.sleep(1600);
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();

        assertThat(snoozed()).isFalse();
    }

    /** With "Buttons silence alarms" off nothing is snoozed and the buttons are not reserved. */
    @Test
    public void settingOff_nothingSnoozesAndButtonsAreNotReserved() {
        lowAlertType(20);
        alerting(LOW);
        Pref.setBoolean("buttons_silence_alert", false);

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();

        assertThat(snoozed()).isFalse();
        assertThat(SnoozeActivity.volumeKeyConsumed(DOWN)).isFalse();
    }

    /** A first press for one alert does not count towards snoozing the alert that replaces it. */
    @Test
    public void alertReplacedBetweenPresses_firstPressDoesNotCount() {
        lowAlertType(20);
        AlertType.add_alert(URGENT_LOW, "Urgent low", false, 55, true, 1, "", 0, 0, true, true, 45, true, true);
        alerting(LOW);

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        alerting(URGENT_LOW);
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();

        assertThat(snoozed()).isFalse();
    }

    /** An alert that is already snoozed is left alone: its snooze is not extended. */
    @Test
    public void alreadySnoozedAlertIsNotExtended() {
        lowAlertType(20);
        alerting(LOW);
        ActiveBgAlert.getOnly().snooze(5);
        final long nextAlertAt = ActiveBgAlert.getOnly().next_alert_at;

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();

        assertThat(ActiveBgAlert.getOnly().next_alert_at).isEqualTo(nextAlertAt);
    }

    /** When OpportunisticSnooze() declines through its own rate limit, the alert keeps alerting. */
    @Test
    public void declinedByTheRateLimit_alertKeepsAlerting() {
        lowAlertType(20);
        alerting(LOW);
        assertThat(JoH.ratelimit("opp-snooze-check", 3)).isTrue(); // another source asked less than 3 seconds ago

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();

        assertThat(snoozed()).isFalse();
        assertThat(SnoozeActivity.volumeKeyConsumed(DOWN)).isTrue();
    }

    /** A test alert has no stored alert type; looking that type up must not delete it, so it can be snoozed. */
    @Test
    public void testAlertWithoutStoredType_survivesTheLookupAndCanBeSnoozed() {
        alerting("no-such-alert-type");

        assertThat(ActiveBgAlert.alertTypegetOnly()).isNull();
        assertWithMessage("the lookup does not delete").that(ActiveBgAlert.getOnly()).isNotNull();
        AlertTracker.evaluate();
        assertWithMessage("the alert tracker does not delete").that(ActiveBgAlert.getOnly()).isNotNull();

        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(DOWN))).isTrue();
        assertThat(snoozed()).isTrue();
    }

    /** Only the volume buttons are handled; other keys are never taken. */
    @Test
    public void otherKeysAreNeverReserved() {
        lowAlertType(20);
        alerting(LOW);

        assertThat(SnoozeActivity.volumeKeyConsumed(KeyEvent.KEYCODE_BACK)).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(KeyEvent.KEYCODE_BACK))).isFalse();
        assertThat(SnoozeActivity.volumeKeySnooze(down(KeyEvent.KEYCODE_BACK))).isFalse();

        assertThat(snoozed()).isFalse();
    }

    /** The existing OpportunisticSnooze() still shows its toast; the noToast variant does not. */
    @Test
    public void existingOpportunisticSnoozeStillShowsItsToast_noToastVariantDoesNot() {
        lowAlertType(20);
        alerting(LOW);

        assertThat(AlertPlayer.getPlayer().OpportunisticSnooze(true)).isTrue();
        idle();
        assertThat(ShadowToast.shownToastCount()).isEqualTo(0);

        alerting(LOW);
        JoH.clearRatelimit("opp-snooze-check");
        assertThat(AlertPlayer.getPlayer().OpportunisticSnooze()).isTrue();
        idle();
        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo("Opportunistic Snooze");
    }

    // ===== The alert screen on the lock screen =======================================================================

    /** It shows the alert's name, snoozes on a double press, closes, and shows no message at all. */
    @Test
    public void lockScreen_showsTheAlertName_doublePressSnoozesAndCloses_withoutAnyToast() {
        lowAlertType(20);
        alerting(LOW);
        final SnoozeLockScreenActivity screen = Robolectric.buildActivity(SnoozeLockScreenActivity.class).setup().get();
        assertThat(((TextView) screen.findViewById(R.id.alert_lockscreen_name)).getText().toString()).isEqualTo("Low");

        assertThat(screen.onKeyDown(DOWN, down(DOWN))).isTrue();
        assertThat(screen.isFinishing()).isFalse();
        assertThat(screen.onKeyDown(DOWN, down(DOWN))).isTrue();
        idle();

        assertThat(snoozed()).isTrue();
        assertThat(screen.isFinishing()).isTrue();
        assertThat(ShadowToast.shownToastCount()).isEqualTo(0);
    }

    /** It closes by itself when the alert is snoozed in any other way. */
    @Test
    public void lockScreen_closesWhenTheAlertIsSnoozedElsewhere() {
        lowAlertType(20);
        alerting(LOW);
        final SnoozeLockScreenActivity screen = Robolectric.buildActivity(SnoozeLockScreenActivity.class).setup().get();

        ActiveBgAlert.getOnly().snooze(10);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1200));

        assertThat(screen.isFinishing()).isTrue();
    }

    /** The display is kept on for a minute after each raise, and not for as long as the alert is not snoozed. */
    @Test
    public void lockScreen_keepsTheDisplayOnForAMinuteAfterEachRaise() {
        lowAlertType(20);
        alerting(LOW);
        final ActivityController<SnoozeLockScreenActivity> controller = Robolectric.buildActivity(SnoozeLockScreenActivity.class).setup();
        final SnoozeLockScreenActivity screen = controller.get();
        assertWithMessage("on right after the raise").that(keepsDisplayOn(screen)).isTrue();

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(59));
        assertWithMessage("still on after 59 seconds").that(keepsDisplayOn(screen)).isTrue();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertWithMessage("released after a minute").that(keepsDisplayOn(screen)).isFalse();
        assertWithMessage("the screen itself stays for the volume buttons").that(screen.isFinishing()).isFalse();

        controller.newIntent(new Intent(screen, SnoozeLockScreenActivity.class)); // the alert is raised again
        assertWithMessage("on again after a re-raise").that(keepsDisplayOn(screen)).isTrue();
    }

    // ===== The snooze screen over other apps =========================================================================

    /** When a more severe alert replaces the first one, the open pop-up shows and snoozes that alert. */
    @Test
    public void popup_followsTheAlertThatReplacedTheFirstOne() {
        AlertType.add_alert(LOW, "Low", false, 70, true, 1, "", 0, 0, true, true, 60, true, true);
        AlertType.add_alert(URGENT_LOW, "Urgent low", false, 55, true, 1, "", 0, 0, true, true, 15, true, true);
        alerting(LOW);
        final ActivityController<SnoozeOverlayActivity> controller = Robolectric.buildActivity(SnoozeOverlayActivity.class).setup();
        final SnoozeOverlayActivity popup = controller.get();
        popup.onWindowFocusChanged(true);
        assertThat(pickerMinutes(popup)).isEqualTo(60);

        alerting(URGENT_LOW);
        controller.newIntent(new Intent(popup, SnoozeOverlayActivity.class)); // raised again for the new alert
        idle();
        assertThat(statusText(popup)).contains("Urgent low");
        assertThat(pickerMinutes(popup)).isEqualTo(15);

        popup.findViewById(R.id.button_snooze).performClick();
        idle();
        assertThat(ActiveBgAlert.getOnly().alert_uuid).isEqualTo(URGENT_LOW);
        assertThat(snoozed()).isTrue();
        assertThat(minutesUntilNextAlert()).isEqualTo(15);
    }

    // ===== Helpers ===================================================================================================

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static KeyEvent down(final int keyCode) {
        return new KeyEvent(KeyEvent.ACTION_DOWN, keyCode);
    }

    private static KeyEvent held(final int keyCode) {
        final long now = SystemClock.uptimeMillis();
        return new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 1);
    }

    private static void lowAlertType(final int snoozeMinutes) {
        AlertType.add_alert(LOW, "Low", false, 70, true, 1, "", 0, 0, true, true, snoozeMinutes, true, true);
    }

    private static void alerting(final String alertTypeUuid) {
        ActiveBgAlert.Create(alertTypeUuid, false, JoH.tsl() + 60_000);
    }

    private static boolean snoozed() {
        final ActiveBgAlert activeBgAlert = ActiveBgAlert.getOnly();
        return activeBgAlert != null && activeBgAlert.is_snoozed;
    }

    private static long minutesUntilNextAlert() {
        return Math.round((ActiveBgAlert.getOnly().next_alert_at - JoH.tsl()) / 60000.0);
    }

    private static boolean keepsDisplayOn(final SnoozeLockScreenActivity screen) {
        return (screen.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0;
    }

    private static String statusText(final SnoozeActivity screen) {
        return ((TextView) screen.findViewById(R.id.alert_status)).getText().toString();
    }

    private static int pickerMinutes(final SnoozeActivity screen) {
        return SnoozeActivity.getTimeFromSnoozeValue(((NumberPicker) screen.findViewById(R.id.snooze)).getValue());
    }
}
