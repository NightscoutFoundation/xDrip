package com.eveningoutpost.dexdrip.models;

import static com.eveningoutpost.dexdrip.utilitymodels.Constants.HOUR_IN_MS;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.MINUTE_IN_MS;
import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.cgm.li3.Li3Store;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

import java.util.List;
import java.util.UUID;

/**
 * Tests for finger-stick calibration of a Li3 sensor: the slope stays at 1, the intercept stays within
 * {@link Li3Parameters#INTERCEPT_MIN} and {@link Li3Parameters#INTERCEPT_MAX}, and the paths that would store
 * anything else are refused.
 *
 * @author Asbjørn Aarrestad - 2026-12-08
 */
public class CalibrationLi3Test extends RobolectricTestWithConfig {

    private static final String REWRITE_HISTORY = "rewrite_history";

    private Context context;
    private long now;

    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        context = RuntimeEnvironment.application;
        clearStoredData();
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, true);
        now = JoH.tsl();
        // Younger than a day, so the old slope handler would still pick a slope above 1
        Sensor.create(now - 12 * HOUR_IN_MS, UUID.randomUUID().toString());
    }

    @After
    public void tearDown() {
        Pref.removeItem(Li3Store.PREF_CALIBRATION);
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(REWRITE_HISTORY).commit();
        clearStoredData();
    }

    // ================================================ One finger-stick ===============================================

    /** A finger-stick far above the sensor moves readings up by at most 20 mg/dL, with the slope at 1. */
    @Test
    public void create_li3FarAboveReading_interceptClampedTo20() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(160, context);

        // :: Verify
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration).isNotNull();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(Li3Parameters.INTERCEPT_MAX);
    }

    /** A finger-stick far below the sensor moves readings down by at most 20 mg/dL, not the 40 Li2 allows. */
    @Test
    public void create_li3FarBelowReading_interceptClampedToMinus20() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(40, context);

        // :: Verify
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration).isNotNull();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(Li3Parameters.INTERCEPT_MIN);
    }

    // =============================================== Two finger-sticks ===============================================

    /**
     * A second finger-stick on a young sensor keeps the slope at 1. The two points lie on a line of slope 0.9, which
     * other collectors would store as it is.
     */
    @Test
    public void create_li3TwoCalibrations_slopeStaysOne() {
        // :: Setup
        reading(100, 10);
        Calibration.create(110, 600, context);
        reading(90, 0);

        // :: Act
        Calibration.create(101, context);

        // :: Verify
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.bg).isEqualTo(101.0);
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isWithin(0.01).of(11);
    }

    /** A second finger-stick does not rewrite readings stored before the setting was on; they have no raw value. */
    @Test
    public void adjustRecent_li3FactoryReadings_untouched() {
        // :: Setup
        // Calibration reads this through the context it is given, not through Pref
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(REWRITE_HISTORY, true).commit();
        BgReading factory = BgReading.bgReadingInsertFromGluPro(150, now - 30 * MINUTE_IN_MS, "Li3");
        reading(100, 10);
        Calibration.create(110, 600, context);
        reading(98, 0);

        // :: Act
        Calibration.create(108, context);

        // :: Verify
        BgReading stored = BgReading.byid(factory.getId());
        assertThat(stored.calculated_value).isEqualTo(150.0);
    }

    // ==================================================== Refusals ===================================================

    /** Calibrating against a reading from before the setting was on is refused: it has no raw value. */
    @Test
    public void create_li3ReadingWithoutRaw_refused() {
        // :: Setup
        BgReading.bgReadingInsertFromGluPro(100, now, "Li3");

        // :: Act
        Calibration.create(110, context);

        // :: Verify
        assertThat(Calibration.last()).isNull();
        assertThat(Calibration.lastValid()).isNull();
    }

    /** With the setting off, a Li3 sensor is not calibrated. */
    @Test
    public void create_li3SettingOff_refused() {
        // :: Setup
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, false);
        reading(100, 0);

        // :: Act
        Calibration.create(110, context);

        // :: Verify
        assertThat(Calibration.last()).isNull();
    }

    /**
     * A finger-stick from another source (a synced blood test, a treatment, another app) does not calibrate Li3:
     * only one typed into «Add Calibration» does.
     */
    @Test
    public void create_li3FromOtherSource_refused() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration calibration = Calibration.create(110, 0, context, false, 0);

        // :: Verify
        assertThat(calibration).isNull();
        assertThat(Calibration.last()).isNull();
    }

    /**
     * A finger-stick sent from a follower, Tasker or a reminder is refused on a Li3 phone, and the user is told why
     * instead of the calibration disappearing without a word.
     */
    @Test
    public void create_li3FromOtherSource_tellsUser() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(110, 0, context, false, 0);
        ShadowLooper.idleMainLooper();

        // :: Verify
        assertThat(ShadowToast.getTextOfLatestToast())
                .isEqualTo(context.getString(R.string.li3_calibrate_from_add_calibration));
    }

    /** A finger-stick from another source is still accepted by another collector. */
    @Test
    public void create_dexcomFromOtherSource_accepted() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        reading(100, 0);

        // :: Act
        Calibration calibration = Calibration.create(110, 0, context, false, 0);

        // :: Verify
        assertThat(calibration).isNotNull();
    }

    /** The sources check answers false only for Li3, so Home does not ask to calibrate with a synced finger-stick. */
    @Test
    public void acceptsFingerStickFromOtherSources_li3False_otherTrue() {
        // :: Setup
        boolean li3 = Calibration.acceptsFingerStickFromOtherSources();
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);

        // :: Act
        boolean dexcom = Calibration.acceptsFingerStickFromOtherSources();

        // :: Verify
        assertThat(li3).isFalse();
        assertThat(dexcom).isTrue();
    }

    /** The two-finger-stick start is refused for Li3: it would delete the calibration the user already made. */
    @Test
    public void initialCalibration_li3_refusedKeepsCalibration() {
        // :: Setup
        reading(100, 10);
        reading(102, 5);
        reading(104, 0);
        Calibration.create(110, context);

        // :: Act
        Calibration.initialCalibration(150, 160, context);

        // :: Verify
        List<Calibration> calibrations = Calibration.getCalibrationsForSensor(Sensor.currentSensor(), 3);
        assertThat(calibrations).hasSize(1);
        assertThat(calibrations.get(0).bg).isEqualTo(110.0);
    }

    /** Another collector keeps the two-finger-stick start. */
    @Test
    public void initialCalibration_dexcom_unchanged() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        reading(100, 10);
        reading(102, 5);
        reading(104, 0);

        // :: Act
        Calibration.initialCalibration(150, 160, context);

        // :: Verify
        List<Calibration> calibrations = Calibration.getCalibrationsForSensor(Sensor.currentSensor(), 3);
        assertThat(calibrations).hasSize(2);
    }

    // ================================================== Start fresh ==================================================

    /** Turning the setting off and on again starts fresh: the earlier finger-stick is not used again. */
    @Test
    public void toggle_li3OffAndOn_startsFresh() {
        // :: Setup
        calibrated();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.registerOnSharedPreferenceChangeListener(Li3Store.prefListener);

        // :: Act
        prefs.edit().putBoolean(Li3Store.PREF_CALIBRATION, false).commit();
        prefs.edit().putBoolean(Li3Store.PREF_CALIBRATION, true).commit();

        // :: Verify
        prefs.unregisterOnSharedPreferenceChangeListener(Li3Store.prefListener);
        assertThat(Calibration.lastValid()).isNull();
    }

    /** Another Li3 setting leaves the calibration alone. */
    @Test
    public void toggle_li3OtherSetting_keepsCalibration() {
        // :: Setup
        calibrated();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.registerOnSharedPreferenceChangeListener(Li3Store.prefListener);

        // :: Act
        prefs.edit().putBoolean(Li3Store.PREF_SMOOTHING, true).commit();

        // :: Verify
        prefs.unregisterOnSharedPreferenceChangeListener(Li3Store.prefListener);
        prefs.edit().remove(Li3Store.PREF_SMOOTHING).commit();
        assertThat(Calibration.lastValid()).isNotNull();
    }

    /** With another collector selected, the Li3 setting does not touch that collector's calibrations. */
    @Test
    public void toggle_otherCollector_keepsCalibration() {
        // :: Setup
        calibrated();
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.registerOnSharedPreferenceChangeListener(Li3Store.prefListener);

        // :: Act
        prefs.edit().putBoolean(Li3Store.PREF_CALIBRATION, false).commit();

        // :: Verify
        prefs.unregisterOnSharedPreferenceChangeListener(Li3Store.prefListener);
        assertThat(Calibration.lastValid()).isNotNull();
    }

    // ============================================ Engineering-mode overwrite ==========================================

    /** An intercept outside the Li3 limits is refused with the limits named, and the calibration is unchanged. */
    @Test
    public void overwrite_li3InterceptOutside_refusedUnchanged() {
        // :: Setup
        calibrated();

        // :: Act
        String message = Calibration.overwriteLastValid(false, "35");

        // :: Verify
        assertThat(message).contains("-20");
        assertThat(message).contains("20");
        assertThat(Calibration.lastValid().intercept).isWithin(0.01).of(10);
    }

    /** A slope other than 1 is refused for Li3, and the calibration is unchanged. */
    @Test
    public void overwrite_li3SlopeNotOne_refused() {
        // :: Setup
        calibrated();

        // :: Act
        String message = Calibration.overwriteLastValid(true, "1.5");

        // :: Verify
        assertThat(message).isEqualTo("Li3 calibration keeps the slope at 1");
        assertThat(Calibration.lastValid().slope).isEqualTo(1.0);
    }

    /** An intercept inside the Li3 limits is saved. */
    @Test
    public void overwrite_li3WithinLimits_saved() {
        // :: Setup
        calibrated();

        // :: Act
        String message = Calibration.overwriteLastValid(false, "-12");

        // :: Verify
        assertThat(message).isNull();
        assertThat(Calibration.lastValid().intercept).isEqualTo(-12.0);
    }

    /** The limits hold for a Li3 sensor even with calibration turned off afterwards. */
    @Test
    public void overwrite_li3SettingOff_stillLimited() {
        // :: Setup
        calibrated();
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, false);

        // :: Act
        String message = Calibration.overwriteLastValid(false, "35");

        // :: Verify
        assertThat(message).isNotNull();
        assertThat(Calibration.lastValid().intercept).isWithin(0.01).of(10);
    }

    /** Text that is not a number is refused for Li3, without an exception. */
    @Test
    public void overwrite_li3NotANumber_refused() {
        // :: Setup
        calibrated();

        // :: Act
        String minus = Calibration.overwriteLastValid(false, "-");
        String point = Calibration.overwriteLastValid(true, ".");

        // :: Verify
        assertThat(minus).isNotNull();
        assertThat(point).isNotNull();
        assertThat(Calibration.lastValid().intercept).isWithin(0.01).of(10);
        assertThat(Calibration.lastValid().slope).isEqualTo(1.0);
    }

    /** Another collector keeps the overwrite as it was: any intercept is saved. */
    @Test
    public void overwrite_dexcomOutside_savedAsBefore() {
        // :: Setup
        calibrated();
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);

        // :: Act
        String message = Calibration.overwriteLastValid(false, "35");

        // :: Verify
        assertThat(message).isNull();
        assertThat(Calibration.lastValid().intercept).isEqualTo(35.0);
    }

    // ================================================================================================================

    /** One finger-stick 10 mg/dL above the sensor: slope 1, intercept 10. */
    private void calibrated() {
        reading(100, 0);
        Calibration.create(110, context);
    }

    /** Stores a reading that carries the sensor's value as its raw value, as Li3 does with the setting on. */
    private BgReading reading(double value, int minutesAgo) {
        BgReading reading = BgReading.bgReadingInsertFromGluPro(value, now - minutesAgo * MINUTE_IN_MS, "Li3");
        reading.raw_data = value;
        reading.filtered_data = value;
        reading.age_adjusted_raw_value = value;
        reading.save();
        return reading;
    }

    private static void clearStoredData() {
        Calibration.deleteAll();
        BgReading.deleteALL();
        Sensor.deleteAll();
    }
}
