package com.eveningoutpost.dexdrip;

import android.app.AlertDialog;
import android.app.Application;
import android.app.Dialog;
import android.content.Intent;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

/**
 * Behavioural tests for the request that opened the home screen.
 * <p>
 * A meter reading that opens the home screen is acted on once. Android rebuilds the home screen after a theme switch,
 * a rotation or a restore after the app was stopped, and opens it again from the recent apps list, with the request
 * that first opened it. Those rebuilds must not calibrate with the old meter reading again. A watch keypad treatment
 * is already protected by its own timestamp; a test keeps it that way.
 * <p>
 * An automatic calibration is handed to AddCalibration on a background thread, which these tests cannot follow. They
 * observe the value the home screen keeps to reject a repeat of the last automatic calibration, which it writes just
 * before handing the calibration on, and for the asking mode the dialog it shows.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class HomeLaunchReplayTest extends RobolectricTestWithConfig {

    private static final String LAST_AUTO_CALIBRATION = "last-auto-calibration-value";
    private static final String METER_READING = "4.7";
    private static final double METER_READING_VALUE = 4.7;
    private static final String METER_AGE_MS = "393850";
    private static final double LATER_CALIBRATION = 11.8;
    private static final String NEW_METER_READING = "6.2";
    private static final double NEW_METER_READING_VALUE = 6.2;

    // Home starts two status threads in onCreate that loop until onPause. Every Home a test opens is paused and
    // destroyed in tearDown, so each thread ends after at most one more pass instead of running for the whole suite.
    private final List<ActivityController<Home>> launched = new ArrayList<>();

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application); // force re-bind to current Robolectric app
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        Home.resetFollowerCacheForTests();
        Pref.setBoolean("warning_agreed_to", true);
        Pref.setBoolean("I_understand", true);
        PersistentStore.removeItem(LAST_AUTO_CALIBRATION);
        shadowOf(app()).clearNextStartedActivities();
    }

    @After
    public void tearDown() {
        for (ActivityController<Home> controller : launched) {
            controller.pause().stop().destroy();
        }
        launched.clear();
        new Delete().from(Treatments.class).execute();
        PersistentStore.removeItem(LAST_AUTO_CALIBRATION);
        PersistentStore.removeItem("watch-last-received-text");
        PersistentStore.removeItem("home-internal-token");
        Pref.removeItem("warning_agreed_to");
        Pref.removeItem("I_understand");
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        Home.resetFollowerCacheForTests();
        Home.get_follower();
    }

    // ===== Meter calibration =========================================================================================

    /** A meter reading that opens the home screen is used for an automatic calibration. */
    @Test
    public void meterReading_opensHome_calibrates() {
        // :: Setup
        Intent intent = meterReadingIntent();

        // :: Act
        launch(intent);

        // :: Verify
        assertThat(PersistentStore.getDouble(LAST_AUTO_CALIBRATION)).isEqualTo(METER_READING_VALUE);
    }

    /** Rebuilding the home screen, as after a theme switch, does not calibrate with the old meter reading again. */
    @Test
    public void meterReading_homeRebuilt_doesNotCalibrateAgain() {
        // :: Setup
        ActivityController<Home> controller = launch(meterReadingIntent());
        PersistentStore.setDouble(LAST_AUTO_CALIBRATION, LATER_CALIBRATION); // a later calibration in between

        // :: Act
        controller.recreate();

        // :: Verify
        assertThat(PersistentStore.getDouble(LAST_AUTO_CALIBRATION)).isEqualTo(LATER_CALIBRATION);
    }

    /** Opening the home screen again from the recent apps list does not calibrate with the old meter reading. */
    @Test
    public void meterReading_openedFromRecents_doesNotCalibrate() {
        // :: Setup
        Intent intent = meterReadingIntent();
        intent.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY);
        PersistentStore.setDouble(LAST_AUTO_CALIBRATION, LATER_CALIBRATION); // a later calibration in between

        // :: Act
        ActivityController<Home> controller = launch(intent);

        // :: Verify
        assertThat(controller.get().isFinishing()).isFalse();
        assertThat(PersistentStore.getDouble(LAST_AUTO_CALIBRATION)).isEqualTo(LATER_CALIBRATION);
    }

    /** Rebuilding the home screen does not ask again whether to calibrate with the old meter reading. */
    @Test
    public void meterReadingToConfirm_homeRebuilt_isNotOfferedAgain() {
        // :: Setup
        ActivityController<Home> controller = launch(meterReadingIntent(METER_READING, "manual"));
        assertThat(calibrationDialogTitles()).containsExactly(calibrationTitle(METER_READING));
        ShadowDialog.reset();

        // :: Act
        controller.recreate();

        // :: Verify
        assertThat(calibrationDialogTitles()).isEmpty();
    }

    /**
     * A new meter reading that arrives just after the home screen was rebuilt is offered once, and the meter reading
     * that first opened the home screen is not offered again. Android does the same, rebuild then new request, when
     * the app was stopped in the background.
     */
    @Test
    public void newMeterReadingToConfirm_homeRebuilt_onlyNewReadingIsOffered() {
        // :: Setup
        ActivityController<Home> controller = launch(meterReadingIntent(METER_READING, "manual"));
        Intent newReading = meterReadingIntent(NEW_METER_READING, "manual");
        ShadowDialog.reset();

        // :: Act
        controller.recreate();
        controller.newIntent(newReading);

        // :: Verify
        assertThat(calibrationDialogTitles()).containsExactly(calibrationTitle(NEW_METER_READING));
    }

    /** A new meter reading that arrives after the home screen was rebuilt is used for an automatic calibration. */
    @Test
    public void newMeterReading_homeRebuilt_calibrates() {
        // :: Setup
        ActivityController<Home> controller = launch(meterReadingIntent());
        controller.recreate();

        // :: Act
        controller.newIntent(meterReadingIntent(NEW_METER_READING, "auto"));

        // :: Verify
        assertThat(PersistentStore.getDouble(LAST_AUTO_CALIBRATION)).isEqualTo(NEW_METER_READING_VALUE);
    }

    /** A meter reading that reaches a home screen already open is used for an automatic calibration. */
    @Test
    public void meterReading_homeAlreadyOpen_calibrates() {
        // :: Setup
        ActivityController<Home> controller = launch(new Intent(app(), Home.class));

        // :: Act
        controller.newIntent(meterReadingIntent());

        // :: Verify
        assertThat(PersistentStore.getDouble(LAST_AUTO_CALIBRATION)).isEqualTo(METER_READING_VALUE);
    }

    // ===== Watch keypad treatment ====================================================================================

    /**
     * Rebuilding the home screen does not save a watch keypad treatment a second time. Its own timestamp already
     * prevents that; this test keeps it so.
     */
    @Test
    public void watchKeypadTreatment_homeRebuilt_isNotSavedAgain() {
        // :: Setup
        WatchUpdaterService.receivedText(app(), "watchkeypad " + (JoH.tsl() / 1000) + " carbs 20");
        ActivityController<Home> controller = launch(startedIntent());
        assertThat(treatmentCount()).isEqualTo(1);

        // :: Act
        controller.recreate();

        // :: Verify
        assertThat(treatmentCount()).isEqualTo(1);
    }

    // ===== Helpers ===================================================================================================

    private ActivityController<Home> launch(Intent intent) {
        ActivityController<Home> controller = Robolectric.buildActivity(Home.class, intent).setup();
        launched.add(controller);
        return controller;
    }

    /** The request BloodTest sends when the meter reading arrives with automatic calibration on. */
    private static Intent meterReadingIntent() {
        return meterReadingIntent(METER_READING, "auto");
    }

    /** The request a meter reading sends: "auto" calibrates without asking, anything else asks first. */
    private static Intent meterReadingIntent(String reading, String mode) {
        Home.startHomeWithExtra(app(), Home.BLUETOOTH_METER_CALIBRATION, reading, METER_AGE_MS, mode);
        return startedIntent();
    }

    private static String calibrationTitle(String reading) {
        return String.format(app().getString(R.string.use_for_calibration), reading);
    }

    /** Titles of the "use for calibration" dialogs showing for either meter reading these tests send. */
    private static List<String> calibrationDialogTitles() {
        List<String> wanted = Arrays.asList(calibrationTitle(METER_READING), calibrationTitle(NEW_METER_READING));
        List<String> titles = new ArrayList<>();
        for (Dialog dialog : ShadowDialog.getShownDialogs()) {
            if (dialog instanceof AlertDialog && dialog.isShowing()) {
                String title = String.valueOf(shadowOf((AlertDialog) dialog).getTitle());
                if (wanted.contains(title)) {
                    titles.add(title);
                }
            }
        }
        return titles;
    }

    private static Application app() {
        return RuntimeEnvironment.application;
    }

    /** The last home screen request started; a calibration started on a background thread is skipped. */
    private static Intent startedIntent() {
        Intent intent;
        while ((intent = shadowOf(app()).getNextStartedActivity()) != null) {
            if (intent.getComponent() != null && Home.class.getName().equals(intent.getComponent().getClassName())) {
                return intent;
            }
        }
        throw new AssertionError("no home screen request was started");
    }

    private static int treatmentCount() {
        return new Select().from(Treatments.class).count();
    }
}
