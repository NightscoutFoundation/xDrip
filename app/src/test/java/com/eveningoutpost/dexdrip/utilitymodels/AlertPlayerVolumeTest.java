package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.media.AudioManager;
import android.os.Looper;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.AlertType;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowMediaPlayer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Tests for how {@link AlertPlayer} scales and restores stream volume for Other alerts.
 */
public class AlertPlayerVolumeTest extends RobolectricTestWithConfig {

    private static final String PREDICTED_LOW = "bg_predict_alert";

    private AudioManager audioManager;
    private final List<ShadowMediaPlayer> createdPlayers = new ArrayList<>();

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        audioManager = (AudioManager) xdrip.getAppContext().getSystemService(Context.AUDIO_SERVICE);
        audioManager.setRingerMode(AudioManager.RINGER_MODE_NORMAL);

        ShadowMediaPlayer.setCreateListener((player, shadow) -> createdPlayers.add(shadow));
        ShadowMediaPlayer.setMediaInfoProvider(dataSource -> new ShadowMediaPlayer.MediaInfo(1000, 0));
        AlertPlayer.activeTag = "";
    }

    @After
    public void tearDown() {
        AlertPlayer.getPlayer().stopAlert(xdrip.getAppContext(), false, false, false);
        ShadowMediaPlayer.resetStaticState();
        AlertPlayer.activeTag = "";
    }

    /** With Override Silent off and Media at 0, playback still raises Media to match Alarm and restores 0 afterward. */
    @Test
    public void otherAlertFollowsAlarmSliderWhenMediaIsZeroAndOverrideSilentIsOff() {
        final int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        final int maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        final int alarmLevel = Math.max(1, maxAlarm - 1);

        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, alarmLevel, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);

        AlertPlayer.getPlayer().triggerSoundAndVibration(
                xdrip.getAppContext(), true, "default", false, 0.3f, PREDICTED_LOW, false, null);

        // Advance main looper so prepareAsync() completes and onPrepared adjusts volume
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        final int expectedMusic = (int) (maxMusic * ((float) alarmLevel / maxAlarm));
        assertWithMessage("Media stream volume during playback")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(expectedMusic);

        // Finish playback and verify Media stream reverts to 0
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertWithMessage("Media stream volume restored after playback")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(0);
    }

    /** With Override Silent on, playback uses the Alarm stream directly without touching Media volume. */
    @Test
    public void otherAlertUsesAlarmStreamDirectlyWhenOverrideSilentIsOn() {
        final int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        final int alarmLevel = Math.max(1, maxAlarm - 1);

        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, alarmLevel, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);

        AlertPlayer.getPlayer().triggerSoundAndVibration(
                xdrip.getAppContext(), true, "default", true, 0.3f, PREDICTED_LOW, false, null);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        assertWithMessage("Alarm stream volume during playback")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
                .isEqualTo(alarmLevel);
        assertWithMessage("Media stream volume remains untouched")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(0);
    }

    /** In Silent ringer mode with Override Silent off, no sound plays and volumes stay untouched. */
    @Test
    public void silentRingerModeBlocksOtherAlertWhenOverrideSilentIsOff() {
        audioManager.setRingerMode(AudioManager.RINGER_MODE_SILENT);
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 5, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);

        AlertPlayer.getPlayer().triggerSoundAndVibration(
                xdrip.getAppContext(), true, "default", false, 0.3f, PREDICTED_LOW, false, null);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        assertWithMessage("players created while in silent mode without override")
                .that(createdPlayers)
                .isEmpty();
        assertWithMessage("Media stream volume remains 0")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(0);
    }

    /** A glucose level alert with Force Speaker off and Media at 0 raises Media during playback and restores 0 afterward. */
    @Test
    public void glucoseLevelAlertWithForceSpeakerOffScalesMediaFromZeroAndRestores() {
        final int maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);

        // Choose "High" profile so volumeFrac is 1.0 immediately without ascending delay
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext())
                .edit()
                .putString("bg_alert_profile", "High")
                .commit();

        final AlertType highAlert = new AlertType();
        highAlert.name = "High Test";
        highAlert.above = true;
        highAlert.uuid = "test-high-uuid";
        highAlert.mp3_file = "default";
        highAlert.force_speaker = false;
        highAlert.override_silent_mode = false;
        highAlert.vibrate = false;

        // Set Media to 0 and trigger the glucose level alert
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
        AlertPlayer.getPlayer().VibrateNotifyMakeNoise(xdrip.getAppContext(), highAlert, "250", 0);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        assertWithMessage("Media stream volume raised to full for High glucose level alert")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(maxMusic);

        // Finish playback and verify Media stream reverts to 0
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertWithMessage("Media stream volume restored to 0 after glucose level alert")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(0);
    }

    /** Ascending profile with 3-minute delay enabled (default) stays silent during initial vibrating minutes and ramps up to full volume by minute 5. */
    @Test
    public void ascendingProfileRampsVolumeOverMinutes() {
        final int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0);

        Pref.setString("bg_alert_profile", "ascending");
        Pref.setBoolean("delay_ascending_3min", true);

        final AlertType highAlert = new AlertType();
        highAlert.name = "High Ascending";
        highAlert.above = true;
        highAlert.uuid = "test-ascending-uuid";
        highAlert.mp3_file = "default";
        highAlert.force_speaker = true;
        highAlert.override_silent_mode = true;
        highAlert.vibrate = false;

        // Minute 1 (<= MAX_VIBRATING_MINUTES = 2): volumeFrac is 0, so no player should start
        AlertPlayer.getPlayer().VibrateNotifyMakeNoise(xdrip.getAppContext(), highAlert, "250", 1);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertWithMessage("players created during initial vibrating minutes")
                .that(createdPlayers)
                .isEmpty();

        // Minute 5 (>= MAX_ASCENDING_MINUTES = 5): volumeFrac is 1.0, so Alarm stream rises to max
        AlertPlayer.getPlayer().VibrateNotifyMakeNoise(xdrip.getAppContext(), highAlert, "250", 5);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        assertWithMessage("Alarm stream volume at full ascending ramp")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
                .isEqualTo(maxAlarm);
    }

    /** Ascending profile with 3-minute delay disabled plays immediately at minute 0. */
    @Test
    public void ascendingProfileWithoutDelayPlaysImmediatelyAtMinuteZero() {
        final int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0);

        Pref.setString("bg_alert_profile", "ascending");
        Pref.setBoolean("delay_ascending_3min", false);

        final AlertType highAlert = new AlertType();
        highAlert.name = "High Ascending No Delay";
        highAlert.above = true;
        highAlert.uuid = "test-ascending-nodelay-uuid";
        highAlert.mp3_file = "default";
        highAlert.force_speaker = true;
        highAlert.override_silent_mode = true;
        highAlert.vibrate = false;

        // Minute 0: should immediately start at NODELAY_ASCENDING_INTERCEPT (0.3333f)
        AlertPlayer.getPlayer().VibrateNotifyMakeNoise(xdrip.getAppContext(), highAlert, "250", 0);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        final int expectedAlarm = (int) (maxAlarm * AlertPlayer.NODELAY_ASCENDING_INTERCEPT);
        assertWithMessage("Alarm stream volume at minute 0 when delay is disabled")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
                .isEqualTo(expectedAlarm);
    }

    /** When Alarm slider is below minVolume, Other alerts enforce the minVolume floor. */
    @Test
    public void otherAlertEnforcesMinVolumeFloorWhenAlarmSliderIsLow() {
        final int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        final float minVolume = 0.7f;

        // Set Alarm slider to 1 (well below 70% of max)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0);

        AlertPlayer.getPlayer().triggerSoundAndVibration(
                xdrip.getAppContext(), true, "default", true, minVolume, PREDICTED_LOW, false, null);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        final int expectedAlarm = (int) (maxAlarm * minVolume);
        assertWithMessage("Alarm stream volume raised to minVolume floor")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
                .isEqualTo(expectedAlarm);
    }

    /** Items below priority 80 (e.g., sensor expiry) follow the Notification slider, not the high Alarm slider. */
    @Test
    public void lowPriorityNotificationFollowsNotificationSliderInsteadOfAlarmSlider() {
        final int maxNotif = audioManager.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION);
        final int maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        final int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        final int notifLevel = 2;

        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarm, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, notifLevel, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);

        AlertPlayer.getPlayer().triggerSoundAndVibration(
                xdrip.getAppContext(), true, "default_notification", false, 0f, "sensor_expiry", false, null);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        final int expectedMusic = (int) (maxMusic * ((float) notifLevel / maxNotif));
        assertWithMessage("Media stream volume matches Notification slider during sensor expiry notification")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(expectedMusic);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertWithMessage("Media stream volume restored to 0 after sensor expiry notification")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
                .isEqualTo(0);
    }

    /** Rising/falling fast alerts (priority 75, below 80) follow the Notification slider even when Override Silent is on. */
    @Test
    public void riseAlertFollowsNotificationSliderEvenWithOverrideSilentOn() {
        final int maxNotif = audioManager.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION);
        final int maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM);
        final int notifLevel = Math.max(1, maxNotif / 2);

        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarm, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, notifLevel, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);

        // With overrideSilent = true, playback runs on STREAM_ALARM scaled to Notification slider's percentage
        AlertPlayer.getPlayer().triggerSoundAndVibration(
                xdrip.getAppContext(), true, "default", true, 0f, "bg_rise_alert", false, null);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        final int expectedAlarm = (int) (maxAlarm * ((float) notifLevel / maxNotif));
        assertWithMessage("Alarm stream volume scaled to Notification slider percentage for rise alert")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
                .isEqualTo(expectedAlarm);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertWithMessage("Alarm stream volume restored after rise alert")
                .that(audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
                .isEqualTo(maxAlarm);
    }

    /** When Notification slider is 0 and minVolume is 0, low-priority notifications do not play sound. */
    @Test
    public void lowPriorityNotificationIsSilentWhenNotificationSliderIsZero() {
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 5, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0);
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 3, 0);

        AlertPlayer.getPlayer().triggerSoundAndVibration(
                xdrip.getAppContext(), true, "default_notification", false, 0f, "general_notification", false, null);

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));

        assertWithMessage("players created when Notification slider is 0")
                .that(createdPlayers)
                .isEmpty();
    }

}
