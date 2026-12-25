package com.eveningoutpost.dexdrip.alert;

import static org.robolectric.Shadows.shadowOf;

import android.app.IntentService;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Looper;
import android.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.activeandroid.query.Update;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.ActiveBgAlert;
import com.eveningoutpost.dexdrip.models.AlertType;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.Calibration;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.UserNotification;
import com.eveningoutpost.dexdrip.utilitymodels.AlertPlayer;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowMediaPlayer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Common ground for tests that follow an alert the whole way: stored readings and settings go in, the
 * same service the app runs after each reading does its work, and what the user would notice comes out.
 * <p>
 * The tests only look at what a user can see and hear: the notifications on the phone, and whether a sound
 * is playing. No xDrip code is replaced; the phone around it is Robolectric's.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public abstract class AlertChainTestCase extends RobolectricTestWithConfig {

    /** Alerts which remember between runs that they have been raised. */
    private static final String[] REMEMBERED_ALERTS = {
            "bg_missed_alerts", "bg_rise_alert", "bg_fall_alert", "bg_unclear_readings_alert",
            "persistent_high_alert", "bg_predict_alert"};

    /** Settings that hold a point in time. */
    private static final String[] TIMES_IN_SETTINGS = {
            "alerts_disabled_until", "low_alerts_disabled_until", "high_alerts_disabled_until", "persistent_high_since"};

    private final Set<String> changedSettings = new HashSet<>();
    private final List<ShadowMediaPlayer> players = new ArrayList<>();

    // ---------------------------------------------------------------------------------------------------------------------

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        clearStoredState();
        ShadowMediaPlayer.setCreateListener((player, shadow) -> players.add(shadow));
        ShadowMediaPlayer.setMediaInfoProvider(dataSource -> new ShadowMediaPlayer.MediaInfo(1000, 0));
        // The default profile starts without sound and gets louder over several minutes.
        set("bg_alert_profile", "High");
        // These tests are about when an alert sounds. This keeps the volume sliders of the phone out of it.
        set("other_alerts_override_silent", true);
        Sensor.create(JoH.tsl() - 2 * Constants.DAY_IN_MS);
    }

    @After
    public void clearStateLeftForOtherTestClasses() {
        AlertPlayer.getPlayer().stopAlert(context(), true, false, false);
        ShadowMediaPlayer.resetStaticState();
        clearStoredState();
        for (final String setting : changedSettings) {
            Pref.removeItem(setting);
            freshSettings().edit().remove(setting).commit();
        }
    }

    /**
     * The forecast of a low is also remembered, up to the time of the newest reading, and cannot be cleared
     * from here. It is worked out anew for newer readings, so never store a reading from the future.
     */
    private static void clearStoredState() {
        AlertPlayer.activeTag = "";
        new Delete().from(ActiveBgAlert.class).execute();
        new Delete().from(AlertType.class).execute();
        // Readings and calibrations point to their sensor, so the sensor goes last.
        new Delete().from(BgReading.class).execute();
        Calibration.deleteAll();
        Sensor.deleteAll();
        // Some alerts are remembered in the database and others in settings.
        new Delete().from(UserNotification.class).execute();
        for (final String type : REMEMBERED_ALERTS) {
            UserNotification.DeleteNotificationByType(type);
        }
        for (final String setting : TIMES_IN_SETTINGS) {
            Pref.removeItem(setting);
            freshSettings().edit().remove(setting).commit();
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------

    /** Stores a reading of the given age. A rate of change of zero lets the app work it out by itself. */
    protected static void reading(double mgdl, int minutesAgo, double mgdlPerMinute) {
        final BgReading reading = new BgReading();
        reading.sensor = Sensor.currentSensor();
        reading.sensor_uuid = reading.sensor.uuid;
        reading.uuid = UUID.randomUUID().toString();
        reading.timestamp = JoH.tsl() - minutesAgo * Constants.MINUTE_IN_MS;
        reading.calculated_value = mgdl;
        reading.calculated_value_slope = mgdlPerMinute / Constants.MINUTE_IN_MS;
        reading.raw_data = mgdl;
        reading.filtered_data = mgdl;
        reading.age_adjusted_raw_value = mgdl;
        reading.save();
    }

    protected static void reading(double mgdl, int minutesAgo) {
        reading(mgdl, minutesAgo, 0);
    }

    /** Lets a service do its work once, and any sound it asked for start playing. */
    protected void run(Class<? extends IntentService> service) {
        Robolectric.buildIntentService(service, new Intent()).create().handleIntent();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
    }

    /**
     * Lets this many minutes go by. The app reads the clock of the computer, which a test cannot move, so
     * the times these alerts have stored are made that much older instead. This is the only place that needs
     * to know where those times are kept. Nothing runs by itself meanwhile: store a new reading and run the
     * service afterwards.
     */
    protected void letTimePass(int minutes) {
        final long passed = minutes * Constants.MINUTE_IN_MS;
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(minutes));
        new Update(BgReading.class).set("timestamp = timestamp - " + passed).execute();
        new Update(ActiveBgAlert.class).set("next_alert_at = next_alert_at - " + passed
                + ", last_alerted_at = last_alerted_at - " + passed
                + ", alert_started_at = alert_started_at - " + passed).execute();
        for (final String setting : TIMES_IN_SETTINGS) {
            final long time = Pref.getLong(setting, 0);
            if (time != 0) set(setting, time - passed);
        }
        for (final String type : REMEMBERED_ALERTS) {
            final UserNotification remembered = UserNotification.GetNotificationByType(type);
            if (remembered != null) {
                UserNotification.DeleteNotificationByType(type);
                UserNotification.create(remembered.message, type, (long) remembered.timestamp - passed);
            }
        }
    }

    /** Whether the phone is playing a sound right now. */
    protected boolean isSoundPlaying() {
        return players.stream().anyMatch(ShadowMediaPlayer::isReallyPlaying);
    }

    /** Which of these alerts the user can see a notification for, judged by its title. */
    protected static List<String> showing(String... alerts) {
        final NotificationManager manager = (NotificationManager) context().getSystemService(Context.NOTIFICATION_SERVICE);
        final List<String> found = new ArrayList<>();
        for (final String alert : alerts) {
            for (final Notification notification : shadowOf(manager).getAllNotifications()) {
                if (String.valueOf(notification.extras.getCharSequence(Notification.EXTRA_TITLE)).contains(alert)) {
                    found.add(alert);
                    break;
                }
            }
        }
        return found;
    }

    protected static Context context() {
        return xdrip.getAppContext();
    }

    // ---------------------------------------------------------------------------------------------------------------------

    // Pref keeps the settings store it saw first for as long as the tests run, while other code opens
    // the store anew. On a phone these are the same store, so a setting is written to both here.

    protected void set(String setting, boolean value) {
        changedSettings.add(setting);
        Pref.setBoolean(setting, value);
        freshSettings().edit().putBoolean(setting, value).commit();
    }

    protected void set(String setting, String value) {
        changedSettings.add(setting);
        Pref.setString(setting, value);
        freshSettings().edit().putString(setting, value).commit();
    }

    protected void set(String setting, long value) {
        changedSettings.add(setting);
        Pref.setLong(setting, value);
        freshSettings().edit().putLong(setting, value).commit();
    }

    protected void set(String setting, int value) {
        changedSettings.add(setting);
        Pref.setInt(setting, value);
        freshSettings().edit().putInt(setting, value).commit();
    }

    private static SharedPreferences freshSettings() {
        return PreferenceManager.getDefaultSharedPreferences(context());
    }

    // ---------------------------------------------------------------------------------------------------------------------

    /** The time of day this many minutes from now, in the minutes since midnight that alert settings use. */
    protected static int timeOfDayIn(int minutes) {
        final Calendar now = Calendar.getInstance();
        final int today = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return Math.floorMod(today + minutes, 24 * 60);
    }
}
