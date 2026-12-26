package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Looper;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.ActiveBgAlert;
import com.eveningoutpost.dexdrip.models.AlertType;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserNotification;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.ShadowNotificationManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Tests that glucose-level alert cleanup and re-alerting do not cut off active Other alerts.
 */
public class AlertPlayerCoexistenceTest extends RobolectricTestWithConfig {

    private final List<MediaPlayer> createdPlayers = new ArrayList<>();

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        final AudioManager audioManager = (AudioManager) xdrip.getAppContext().getSystemService(Context.AUDIO_SERVICE);
        audioManager.setRingerMode(AudioManager.RINGER_MODE_NORMAL);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0);

        androidx.preference.PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext())
                .edit()
                .putString("bg_alert_profile", "High")
                .putString("other_alerts_sound", "default")
                .putString("bg_missed_alerts_sound", "default")
                .putBoolean("other_alerts_override_silent", true)
                .putBoolean("bg_missed_alerts_override_silent", true)
                .putBoolean("no_alarms_during_calls", false)
                .commit();
        Pref.setBoolean("no_alarms_during_calls", false);

        UserNotification.DeleteNotificationByType("bg_missed_alerts");
        ShadowMediaPlayer.setCreateListener((player, shadow) -> createdPlayers.add(player));
        ShadowMediaPlayer.setMediaInfoProvider(dataSource -> new ShadowMediaPlayer.MediaInfo(5000, 0));
        AlertPlayer.activeTag = "";
    }

    @After
    public void tearDown() {
        AlertPlayer.getPlayer().stopAlert(xdrip.getAppContext(), true, false, true);
        UserNotification.DeleteNotificationByType("bg_missed_alerts");
        ShadowMediaPlayer.resetStaticState();
        AlertPlayer.activeTag = "";
    }

    /** stopGlucoseLevelAlert preserves active bg_missed_alerts playback while clearing ActiveBgAlert and dismissing stale BG notification. */
    @Test
    public void stopGlucoseLevelAlertPreservesMissedAlertSoundAndDismissesStaleBgNotification() {
        final Context ctx = xdrip.getAppContext();

        final AlertType highAlert = new AlertType();
        highAlert.name = "High Test";
        highAlert.above = true;
        highAlert.uuid = "test-high-uuid";
        highAlert.mp3_file = "default";
        highAlert.force_speaker = true;
        highAlert.override_silent_mode = true;
        highAlert.vibrate = false;

        // 1. Start a glucose-level alert so ActiveBgAlert and the BG notification exist
        AlertPlayer.getPlayer().startAlert(ctx, false, highAlert, "250", false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        final NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        final ShadowNotificationManager shadowNm = shadowOf(nm);
        assertWithMessage("BG notification posted")
                .that(shadowNm.getNotification(Notifications.exportAlertNotificationId))
                .isNotNull();

        // 2. Preempt with higher-priority Missed Reading alert (P95 > P85)
        AlertPlayer.getPlayer().triggerSoundAndVibration(
                ctx, true, "default", true, 0.7f, "bg_missed_alerts", false, null);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        assertWithMessage("activeTag is bg_missed_alerts")
                .that(AlertPlayer.activeTag)
                .isEqualTo("bg_missed_alerts");
        final MediaPlayer missedPlayer = createdPlayers.get(createdPlayers.size() - 1);
        assertWithMessage("missed reading player is actively playing")
                .that(missedPlayer.isPlaying())
                .isTrue();

        // 3. Call stopGlucoseLevelAlert (simulating Notifications service seeing no active BG alert)
        AlertPlayer.getPlayer().stopGlucoseLevelAlert(ctx, true, true);

        assertWithMessage("missed reading player is NOT stopped by stopGlucoseLevelAlert")
                .that(missedPlayer.isPlaying())
                .isTrue();
        assertWithMessage("activeTag remains bg_missed_alerts")
                .that(AlertPlayer.activeTag)
                .isEqualTo("bg_missed_alerts");
        assertWithMessage("ActiveBgAlert data was cleared")
                .that(ActiveBgAlert.getOnly())
                .isNull();
        assertWithMessage("stale BG notification was dismissed")
                .that(shadowNm.getNotification(Notifications.exportAlertNotificationId))
                .isNull();
    }

    /** stopGlucoseLevelAlert stops playback and dismisses notification when a glucose-level alert is active. */
    @Test
    public void stopGlucoseLevelAlertStopsActiveGlucoseLevelAlert() {
        final Context ctx = xdrip.getAppContext();

        final AlertType lowAlert = new AlertType();
        lowAlert.name = "Low Test";
        lowAlert.above = false;
        lowAlert.uuid = "test-low-uuid";
        lowAlert.mp3_file = "default";
        lowAlert.force_speaker = true;
        lowAlert.override_silent_mode = true;
        lowAlert.vibrate = false;

        AlertPlayer.getPlayer().startAlert(ctx, false, lowAlert, "65", false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        final MediaPlayer bgPlayer = createdPlayers.get(createdPlayers.size() - 1);
        assertWithMessage("glucose-level alert player is playing")
                .that(bgPlayer.isPlaying())
                .isTrue();

        AlertPlayer.getPlayer().stopGlucoseLevelAlert(ctx, true, true);

        assertWithMessage("glucose-level alert player is stopped")
                .that(isMediaPlayerPlaying(bgPlayer))
                .isFalse();
        assertWithMessage("activeTag is cleared")
                .that(AlertPlayer.activeTag)
                .isEmpty();
    }

    /** ClockTick for an active BG alert (P85/P90) does not cut off a higher-priority Missed Reading alert (P95). */
    @Test
    public void clockTickDoesNotCutOffHigherPriorityMissedReadingAlert() {
        final Context ctx = xdrip.getAppContext();

        final AlertType lowAlert = new AlertType();
        lowAlert.name = "Low Test";
        lowAlert.above = false;
        lowAlert.threshold = 70;
        lowAlert.active = true;
        lowAlert.default_snooze = 10;
        lowAlert.mp3_file = "default";
        lowAlert.force_speaker = true;
        lowAlert.override_silent_mode = true;
        lowAlert.vibrate = false;
        lowAlert.uuid = "test-low-clocktick-uuid";
        lowAlert.save();
        ActiveBgAlert.Create(lowAlert.uuid, false, JoH.tsl() - 1000);

        // Start Missed Reading alert (P95)
        AlertPlayer.getPlayer().triggerSoundAndVibration(
                ctx, true, "default", true, 0.7f, "bg_missed_alerts", false, null);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        final MediaPlayer missedPlayer = createdPlayers.get(createdPlayers.size() - 1);
        assertWithMessage("missed reading player is playing")
                .that(missedPlayer.isPlaying())
                .isTrue();

        // Trigger ClockTick for Low BG alert (P90 < P95)
        AlertPlayer.getPlayer().ClockTick(ctx, false, "65");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        assertWithMessage("missed reading player continues playing during lower-priority ClockTick")
                .that(missedPlayer.isPlaying())
                .isTrue();
        assertWithMessage("activeTag remains bg_missed_alerts")
                .that(AlertPlayer.activeTag)
                .isEqualTo("bg_missed_alerts");
    }

    /** startAlert for a new BG alert (P85/P90) does not cut off a higher-priority Missed Reading alert (P95). */
    @Test
    public void startAlertDoesNotCutOffHigherPriorityMissedReadingAlert() {
        final Context ctx = xdrip.getAppContext();

        // Start Missed Reading alert (P95)
        AlertPlayer.getPlayer().triggerSoundAndVibration(
                ctx, true, "default", true, 0.7f, "bg_missed_alerts", false, null);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        final MediaPlayer missedPlayer = createdPlayers.get(createdPlayers.size() - 1);
        assertWithMessage("missed reading player is playing")
                .that(missedPlayer.isPlaying())
                .isTrue();

        final AlertType highAlert = new AlertType();
        highAlert.name = "High Test";
        highAlert.above = true;
        highAlert.uuid = "test-high-uuid-2";
        highAlert.mp3_file = "default";
        highAlert.force_speaker = true;
        highAlert.override_silent_mode = true;
        highAlert.vibrate = false;

        // Start High BG alert (P85 < P95)
        AlertPlayer.getPlayer().startAlert(ctx, false, highAlert, "260", false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        assertWithMessage("missed reading player continues playing during lower-priority startAlert")
                .that(missedPlayer.isPlaying())
                .isTrue();
        assertWithMessage("activeTag remains bg_missed_alerts")
                .that(AlertPlayer.activeTag)
                .isEqualTo("bg_missed_alerts");
    }

    /** clearBgMissedAlert stops active bg_missed_alerts playback, cancels its notification, and preserves other active alerts. */
    @Test
    public void clearBgMissedAlertStopsMissedReadingSoundAndPreservesOtherAlerts() {
        final Context ctx = xdrip.getAppContext();

        // 1. Raise a missed reading alert
        Notifications.bgMissedAlert(ctx);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        final NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        final ShadowNotificationManager shadowNm = shadowOf(nm);
        assertWithMessage("Missed reading notification posted")
                .that(shadowNm.getNotification(Notifications.missedAlertNotificationId))
                .isNotNull();
        assertWithMessage("Missed reading UserNotification created")
                .that(UserNotification.GetNotificationByType("bg_missed_alerts"))
                .isNotNull();

        final MediaPlayer missedPlayer = createdPlayers.get(createdPlayers.size() - 1);
        assertWithMessage("Missed reading player is playing")
                .that(missedPlayer.isPlaying())
                .isTrue();

        // 2. Clear missed reading alert
        Notifications.clearBgMissedAlert(ctx);

        assertWithMessage("Missed reading player is stopped")
                .that(isMediaPlayerPlaying(missedPlayer))
                .isFalse();
        assertWithMessage("activeTag is cleared")
                .that(AlertPlayer.activeTag)
                .isEmpty();
        assertWithMessage("Missed reading notification is canceled")
                .that(shadowNm.getNotification(Notifications.missedAlertNotificationId))
                .isNull();
        assertWithMessage("Missed reading UserNotification is deleted")
                .that(UserNotification.GetNotificationByType("bg_missed_alerts"))
                .isNull();

        // 3. Verify clearBgMissedAlert does NOT stop a different active alert
        final AlertType highAlert = new AlertType();
        highAlert.name = "High Test";
        highAlert.above = true;
        highAlert.uuid = "test-high-preserve-uuid";
        highAlert.mp3_file = "default";
        highAlert.force_speaker = true;
        highAlert.override_silent_mode = true;
        highAlert.vibrate = false;

        AlertPlayer.getPlayer().startAlert(ctx, false, highAlert, "250", false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        final MediaPlayer highPlayer = createdPlayers.get(createdPlayers.size() - 1);

        Notifications.clearBgMissedAlert(ctx);

        assertWithMessage("High glucose alert continues playing when clearBgMissedAlert is called")
                .that(highPlayer.isPlaying())
                .isTrue();
        assertWithMessage("activeTag remains high_glucose_level")
                .that(AlertPlayer.activeTag)
                .isEqualTo("high_glucose_level");
    }

    /** Clearing an obsolete missed reading alert upon a fresh reading allows a new low glucose alert to sound immediately. */
    @Test
    public void clearingMissedAlertAllowsNewLowGlucoseAlertToSoundImmediately() {
        final Context ctx = xdrip.getAppContext();

        // 1. Missed reading alert is actively playing
        Notifications.bgMissedAlert(ctx);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));
        final MediaPlayer missedPlayer = createdPlayers.get(createdPlayers.size() - 1);
        assertWithMessage("Missed reading player is playing")
                .that(missedPlayer.isPlaying())
                .isTrue();

        // 2. Fresh reading arrives -> missed alert is cleared before starting the new low alert
        Notifications.clearBgMissedAlert(ctx);

        final AlertType lowAlert = new AlertType();
        lowAlert.name = "Low Test";
        lowAlert.above = false;
        lowAlert.uuid = "test-low-immediate-uuid";
        lowAlert.mp3_file = "default";
        lowAlert.force_speaker = true;
        lowAlert.override_silent_mode = true;
        lowAlert.vibrate = false;

        AlertPlayer.getPlayer().startAlert(ctx, false, lowAlert, "65", false);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100));

        final MediaPlayer lowPlayer = createdPlayers.get(createdPlayers.size() - 1);
        assertWithMessage("Old missed reading player is stopped")
                .that(isMediaPlayerPlaying(missedPlayer))
                .isFalse();
        assertWithMessage("New low glucose alert player starts immediately")
                .that(lowPlayer.isPlaying())
                .isTrue();
        assertWithMessage("activeTag is now low_glucose_level")
                .that(AlertPlayer.activeTag)
                .isEqualTo("low_glucose_level");
    }

    private static boolean isMediaPlayerPlaying(final MediaPlayer mp) {
        try {
            return mp.isPlaying();
        } catch (IllegalStateException e) {
            return false;
        }
    }
}
