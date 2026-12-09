package com.eveningoutpost.dexdrip.models;

import static com.eveningoutpost.dexdrip.utilitymodels.Constants.HOUR_IN_MS;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.MINUTE_IN_MS;
import static com.google.common.truth.Truth.assertThat;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.cgm.li3.Li3Store;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.UploaderQueue;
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
    private static final String UPLOAD_PREF = "cloud_storage_api_enable";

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
        Pref.removeItem(UPLOAD_PREF);
        Calibration.takeRefusalMessage();
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(REWRITE_HISTORY).commit();
        clearStoredData();
    }

    // ================================================ One finger-stick ===============================================

    /** A finger-stick 10 mg/dL above the sensor is used, with the slope at 1: that is the upper limit. */
    @Test
    public void create_li3TenAboveReading_accepted() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration result = Calibration.create(110, context);

        // :: Verify
        assertThat(result).isNotNull();
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(10.0);
    }

    /** A finger-stick 20 mg/dL below the sensor is used: that is the lower limit. */
    @Test
    public void create_li3TwentyBelowReading_accepted() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(80, context);

        // :: Verify
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration).isNotNull();
        assertThat(calibration.intercept).isEqualTo(-20.0);
    }

    /** A finger-stick far above the sensor is not used, and the reading keeps the sensor's value. */
    @Test
    public void create_li3FarAboveReading_refused() {
        // :: Setup
        BgReading saved = reading(100, 0);

        // :: Act
        Calibration result = Calibration.create(160, context);

        // :: Verify
        assertThat(result).isNull();
        assertThat(Calibration.lastValid()).isNull();
        BgReading stored = BgReading.byid(saved.getId());
        assertThat(stored).isNotNull();
        assertThat(stored.calibration_flag).isFalse();
        assertThat(stored.calculated_value).isEqualTo(100.0);
    }

    /** A finger-stick far below the sensor is not used. */
    @Test
    public void create_li3FarBelowReading_refused() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration result = Calibration.create(40, context);

        // :: Verify
        assertThat(result).isNull();
        assertThat(Calibration.lastValid()).isNull();
    }

    /** A refused finger-stick leaves a message for the screen it was typed on, once. */
    @Test
    public void create_li3Refused_leavesMessageOnce() {
        // :: Setup
        reading(100, 0);
        Calibration.create(160, context);

        // :: Act
        String first = Calibration.takeRefusalMessage();
        String second = Calibration.takeRefusalMessage();

        // :: Verify
        assertThat(first).isEqualTo(context.getString(R.string.li3_calibration_refused));
        assertThat(second).isNull();
    }

    /** An accepted finger-stick leaves no message. */
    @Test
    public void create_li3Accepted_noMessage() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(110, context);

        // :: Verify
        assertThat(Calibration.takeRefusalMessage()).isNull();
    }

    /** A refused finger-stick shows no toast: the screen it was typed on shows a dialog instead. */
    @Test
    public void create_li3Refused_noToast() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(160, context);
        ShadowLooper.idleMainLooper();

        // :: Verify
        assertThat(ShadowToast.shownToastCount()).isEqualTo(0);
    }

    // =============================================== Two finger-sticks ===============================================

    /**
     * A second finger-stick on a line of slope 0.9 is used with slope 1 and its own offset: a meter that is a little
     * off would otherwise give a slope outside the limits.
     */
    @Test
    public void create_li3TwoCalibrationsSlopeBelowLimit_slopeOne() {
        // :: Setup
        reading(100, 20);
        Calibration.create(110, context);
        reading(200, 0);

        // :: Act
        Calibration result = Calibration.create(200, context);

        // :: Verify
        assertThat(result).isNotNull();
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(0.0);
        assertThat(Calibration.takeRefusalMessage()).isNull();
    }

    /** Two accurate finger-sticks 25 mg/dL apart, 5 mg/dL below the sensor, are used with slope 1. */
    @Test
    public void create_li3TwoCalibrationsAccurateMeter_slopeOne() {
        // :: Setup
        reading(100, 20);
        Calibration.create(100, context);
        reading(125, 0);

        // :: Act
        Calibration result = Calibration.create(120, context);

        // :: Verify
        assertThat(result).isNotNull();
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(-5.0);
    }

    /**
     * A second finger-stick on a line of slope 1.2 is not used: with slope 1 its offset of 20 is outside the limits, and
     * the user is told why.
     */
    @Test
    public void create_li3TwoCalibrationsSlopeAboveLimit_refused() {
        // :: Setup
        reading(100, 20);
        Calibration.create(100, context);
        reading(200, 0);

        // :: Act
        Calibration result = Calibration.create(220, context);

        // :: Verify
        assertThat(result).isNull();
        assertThat(Calibration.lastValid().bg).isEqualTo(100.0);
        assertThat(Calibration.takeRefusalMessage()).isEqualTo(context.getString(R.string.li3_calibration_refused));
    }

    /** A second finger-stick with a slope of 0.98 but an intercept of 12 is not used: the intercept is outside. */
    @Test
    public void create_li3TwoCalibrationsInterceptAboveLimit_refused() {
        // :: Setup
        reading(100, 20);
        Calibration.create(110, context);
        reading(200, 0);

        // :: Act
        Calibration result = Calibration.create(208, context);

        // :: Verify
        assertThat(result).isNull();
        assertThat(Calibration.lastValid().bg).isEqualTo(110.0);
    }

    /** A refused finger-stick keeps the finger-stick request that was already there. */
    @Test
    public void create_li3Refused_keepsCalibrationRequest() {
        // :: Setup
        reading(100, 0);
        CalibrationRequest.clearAll();
        CalibrationRequest.createRange(60, 140);

        // :: Act
        Calibration.create(160, context);

        // :: Verify
        List<CalibrationRequest> requests = new Select().from(CalibrationRequest.class).execute();
        assertThat(requests).hasSize(1);
        assertThat(requests.get(0).requestIfAbove).isEqualTo(60.0);
        assertThat(requests.get(0).requestIfBelow).isEqualTo(140.0);
    }

    /** A refused finger-stick sends nothing on: Nightscout, followers and the watch keep the reading as it was. */
    @Test
    public void create_li3Refused_queuesNoUpdate() {
        // :: Setup
        Pref.setBoolean(UPLOAD_PREF, true);
        BgReading saved = reading(100, 0);

        // :: Act
        Calibration.create(160, context);

        // :: Verify
        assertThat(updatesQueuedFor(saved)).isEmpty();
    }

    /** An accepted finger-stick sends the calibrated reading on. */
    @Test
    public void create_li3Accepted_queuesUpdate() {
        // :: Setup
        Pref.setBoolean(UPLOAD_PREF, true);
        BgReading saved = reading(100, 0);

        // :: Act
        Calibration.create(105, context);

        // :: Verify
        assertThat(updatesQueuedFor(saved)).isNotEmpty();
    }

    /** A refused third finger-stick keeps the two before it, and asks for no new finger-stick. */
    @Test
    public void create_li3ThirdCalibrationOutside_refusedKeepsTwo() {
        // :: Setup
        reading(100, 40);
        Calibration.create(100, context);
        reading(150, 20);
        Calibration.create(151, context);
        reading(200, 0);
        CalibrationRequest.clearAll();

        // :: Act
        Calibration result = Calibration.create(170, context);

        // :: Verify
        assertThat(result).isNull();
        assertThat(Calibration.latestValid(3)).hasSize(2);
        assertThat(new Select().from(CalibrationRequest.class).execute()).isEmpty();
    }

    /** Two finger-sticks against the same raw value draw no line: the slope stays at 1, as for one finger-stick. */
    @Test
    public void create_li3TwoCalibrationsSameRaw_slopeOne() {
        // :: Setup
        reading(100, 0);
        Calibration.create(105, context);

        // :: Act
        Calibration result = Calibration.create(105, context);

        // :: Verify
        assertThat(result).isNotNull();
        assertThat(Calibration.latestValid(3)).hasSize(2);
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(5.0);
    }

    /**
     * Two finger-sticks against the same raw value, with readings stored before them, still draw no line: rounding in
     * the fit must not turn that into a slope outside the limits.
     */
    @Test
    public void create_li3TwoCalibrationsSameRawAfterReadings_slopeOne() {
        // :: Setup
        reading(100, 10);
        reading(100, 5);
        reading(100, 0);
        Calibration.create(105, context);

        // :: Act
        Calibration result = Calibration.create(105, context);

        // :: Verify
        assertThat(result).isNotNull();
        assertThat(Calibration.latestValid(3)).hasSize(2);
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(5.0);
    }

    /**
     * Two finger-sticks against sensor values less than 20 mg/dL apart cannot show a slope: it stays at 1, with the
     * offset of the newest, as for one finger-stick.
     */
    @Test
    public void create_li3TwoCalibrationsCloseTogether_slopeOne() {
        // :: Setup
        reading(100, 5);
        Calibration.create(110, context);
        reading(115, 0);

        // :: Act
        Calibration result = Calibration.create(120, context);

        // :: Verify
        assertThat(result).isNotNull();
        assertThat(Calibration.latestValid(3)).hasSize(2);
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(5.0);
    }

    /** Sensor values 19 mg/dL apart are still too close together: the slope stays at 1 with the newest offset. */
    @Test
    public void create_li3TwoCalibrationsSpread19_slopeOne() {
        // :: Setup
        reading(100, 5);
        Calibration.create(105, context);
        reading(119, 0);

        // :: Act
        Calibration.create(125, context);

        // :: Verify
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(6.0);
    }

    /** Sensor values 20 mg/dL apart are far enough apart: the line through both finger-sticks is used. */
    @Test
    public void create_li3TwoCalibrationsSpread20_slopeFitted() {
        // :: Setup
        reading(100, 5);
        Calibration.create(105, context);
        reading(120, 0);

        // :: Act
        Calibration.create(125.5, context);

        // :: Verify
        Calibration calibration = Calibration.lastValid();
        assertThat(calibration.slope).isWithin(0.001).of(1.025);
        assertThat(calibration.intercept).isWithin(0.1).of(2.5);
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
        ShadowLooper.idleMainLooper();

        // :: Verify
        assertThat(Calibration.last()).isNull();
        assertThat(Calibration.lastValid()).isNull();
        assertThat(ShadowToast.shownToastCount()).isEqualTo(0);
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
     * A finger-stick sent from a follower, Tasker or a reminder is refused on a Li3 phone without a toast, as for any
     * sensor that is not calibrated.
     */
    @Test
    public void create_li3FromOtherSource_noToast() {
        // :: Setup
        reading(100, 0);

        // :: Act
        Calibration.create(110, 0, context, false, 0);
        ShadowLooper.idleMainLooper();

        // :: Verify
        assertThat(ShadowToast.shownToastCount()).isEqualTo(0);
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

    /**
     * Another collector keeps its own handling of a slope out of range: a steep two-point line is pulled in to its
     * default rather than refused.
     */
    @Test
    public void create_dexcomTwoCalibrationsSteep_slopePulledIn() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        reading(100, 20);
        Calibration.create(100, context);
        reading(200, 0);

        // :: Act
        Calibration result = Calibration.create(300, context);

        // :: Verify
        assertThat(result).isNotNull();
        assertThat(Calibration.lastValid().slope).isEqualTo(1.4);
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
     * overwrite does. Here the raw value is moved so far that the fitted line is flat, so the slope stays at 1.
     */
    @Test
    public void rawValueOverride_li3SettingOffSlopeOutside_slopeOne() {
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
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isEqualTo(0.0);
    }

    /**
     * A new raw value that gives a slope within the limits but an intercept outside them is not used: the calibration
     * stays as it was accepted.
     */
    @Test
    public void rawValueOverride_li3InterceptOutside_keptAsAccepted() {
        // :: Setup
        reading(300, 20);
        Calibration.create(290, context);
        reading(380, 0);
        Calibration second = Calibration.create(370, context);

        // :: Act
        second.rawValueOverride(376.56, context);

        // :: Verify
        Calibration calibration = Calibration.byid(second.getId());
        assertThat(calibration.slope).isEqualTo(1.0);
        assertThat(calibration.intercept).isWithin(0.01).of(-10.0);
        assertThat(calibration.estimate_raw_at_time_of_calibration).isWithin(0.6).of(380.0);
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
    private List<UploaderQueue> updatesQueuedFor(BgReading reading) {
        return new Select().from(UploaderQueue.class)
                .where("action = ?", "update")
                .where("reference_uuid = ?", reading.uuid)
                .execute();
    }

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
        CalibrationRequest.clearAll();
        new Delete().from(UploaderQueue.class).execute();
    }
}
