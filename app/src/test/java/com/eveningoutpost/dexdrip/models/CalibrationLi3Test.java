package com.eveningoutpost.dexdrip.models;

import static com.eveningoutpost.dexdrip.utilitymodels.Constants.HOUR_IN_MS;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.MINUTE_IN_MS;
import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Select;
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
 * Tests for finger-stick calibration of a Li3 sensor: the slope stays within {@link Li3Parameters#SLOPE_MIN} and
 * {@link Li3Parameters#SLOPE_MAX}, the intercept stays within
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

    /** A finger-stick far above the sensor moves readings up by at most 10 mg/dL, with the slope at 1. */
    @Test
    public void create_li3FarAboveReading_interceptClampedTo10() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(160, context);

        // :: Verify
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration).isNotNull();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(10.0);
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
        assertThat(calibration.intercept).isEqualTo(-20.0);
    }

    // =============================================== Two finger-sticks ===============================================

    /**
     * Two finger-sticks on a line of slope 0.9 give the lowest slope Li3 allows, 0.97, and the intercept stays within
     * its limit. Other collectors would store the line as it is.
     */
    @Test
    public void create_li3TwoCalibrationsSlopeBelowLimit_slopeHeldAtLimit() {
        // :: Setup
        reading(100, 20);
        Calibration.create(110, context);
        reading(90, 0);

        // :: Act
        Calibration.create(101, context);

        // :: Verify
        List<Calibration> calibrations = Calibration.allForSensor();
        assertThat(calibrations).hasSize(2);
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.bg).isEqualTo(101.0);
        assertThat(calibration.slope).isEqualTo(0.97);
        assertThat(calibration.intercept).isEqualTo(10.0);
    }

    /** A slope held at a limit asks for another finger-stick 25 mg/dL above this one, as other collectors do. */
    @Test
    public void create_li3TwoCalibrationsSlopeHeld_asksForAnother() {
        // :: Setup
        reading(100, 20);
        Calibration.create(100, context);
        reading(200, 0);

        // :: Act
        Calibration.create(220, context);

        // :: Verify
        List<CalibrationRequest> requests = new Select().from(CalibrationRequest.class).execute();
        assertThat(requests.stream().map(request -> request.requestIfAbove).toArray()).asList().contains(245.0);
    }

    /** Three finger-sticks whose slope is held at a limit mark the calibration as possibly bad, as other collectors do. */
    @Test
    public void create_li3ThreeCalibrationsSlopeHeld_possiblyBad() {
        // :: Setup
        reading(100, 40);
        Calibration.create(100, context);
        reading(150, 20);
        Calibration.create(140, context);
        reading(200, 0);

        // :: Act
        Calibration.create(180, context);

        // :: Verify
        assertThat(Calibration.allForSensor()).hasSize(3);
        Calibration calibration = Calibration.last();
        assertThat(calibration.slope).isEqualTo(0.97);
        assertThat(calibration.possible_bad).isTrue();
    }

    /** Two finger-sticks on a line of slope 1.04 keep that slope: it is within the Li3 limits. */
    @Test
    public void create_li3TwoCalibrationsSlopeWithinLimits_slopeKept() {
        // :: Setup
        reading(100, 20);
        Calibration.create(104, context);
        reading(200, 0);

        // :: Act
        Calibration.create(208, context);

        // :: Verify
        assertThat(Calibration.allForSensor()).hasSize(2);
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isWithin(0.001).of(1.04);
        assertThat(calibration.intercept).isWithin(0.1).of(0);
        assertThat(new Select().from(CalibrationRequest.class).execute()).isEmpty();
    }

    /** Two finger-sticks on a line of slope 1.2 give the highest slope Li3 allows, 1.05. */
    @Test
    public void create_li3TwoCalibrationsSlopeAboveLimit_slopeHeldAtLimit() {
        // :: Setup
        reading(100, 20);
        Calibration.create(100, context);
        reading(200, 0);

        // :: Act
        Calibration.create(220, context);

        // :: Verify
        assertThat(Calibration.allForSensor()).hasSize(2);
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.05);
        assertThat(calibration.intercept).isEqualTo(10.0);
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
        String message = Calibration.overwriteLastValid(false, "15");

        // :: Verify
        assertThat(message).isEqualTo("Li3 calibration allows an intercept from -20 to 10");
        assertThat(Calibration.lastValid().intercept).isWithin(0.01).of(10);
    }

    /** A slope above the Li3 limit is refused with the limits named, and the calibration is unchanged. */
    @Test
    public void overwrite_li3SlopeAbove_refused() {
        // :: Setup
        calibrated();

        // :: Act
        String message = Calibration.overwriteLastValid(true, "1.06");

        // :: Verify
        assertThat(message).isEqualTo("Li3 calibration allows a slope from 0.97 to 1.05");
        assertThat(Calibration.lastValid().slope).isEqualTo(1.0);
    }

    /** A slope below the Li3 limit is refused, and the calibration is unchanged. */
    @Test
    public void overwrite_li3SlopeBelow_refused() {
        // :: Setup
        calibrated();

        // :: Act
        String message = Calibration.overwriteLastValid(true, "0.96");

        // :: Verify
        assertThat(message).isEqualTo("Li3 calibration allows a slope from 0.97 to 1.05");
        assertThat(Calibration.lastValid().slope).isEqualTo(1.0);
    }

    /** A slope within the Li3 limits is saved. */
    @Test
    public void overwrite_li3SlopeWithin_saved() {
        // :: Setup
        calibrated();

        // :: Act
        String message = Calibration.overwriteLastValid(true, "1.03");

        // :: Verify
        assertThat(message).isNull();
        assertThat(Calibration.lastValid().slope).isEqualTo(1.03);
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

    /**
     * A calibration recalculated for a Li3 sensor keeps the Li3 limits with the setting turned off afterwards, as the
     * overwrite does. Here the raw value is moved so far that the fitted line is flat.
     */
    @Test
    public void rawValueOverride_li3SettingOff_stillLimited() {
        // :: Setup
        reading(100, 20);
        Calibration.create(100, context);
        reading(100, 0);
        Calibration.create(100, context);
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, false);

        // :: Act
        Calibration.last().rawValueOverride(60, context);

        // :: Verify
        Calibration calibration = Calibration.last();
        assertThat(calibration.slope).isEqualTo(0.97);
        assertThat(calibration.intercept).isEqualTo(10.0);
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
