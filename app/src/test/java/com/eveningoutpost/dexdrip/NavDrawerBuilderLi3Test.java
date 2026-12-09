package com.eveningoutpost.dexdrip;

import static com.eveningoutpost.dexdrip.utilitymodels.Constants.HOUR_IN_MS;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.MINUTE_IN_MS;
import static com.google.common.truth.Truth.assertThat;

import android.content.Intent;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.Calibration;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;

import org.junit.After;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * Tests for the calibration entry {@link NavDrawerBuilder} offers before a sensor has two calibrations. Li3 starts
 * calibrated, so it is offered one finger-stick, never the two-finger-stick start, once three
 * readings in a row carry a raw value.
 *
 * @author Asbjørn Aarrestad - 2026-12-08
 */
public class NavDrawerBuilderLi3Test extends RobolectricTestWithConfig {

    private long now;

    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        clearStoredData();
        // The drawer reads this through the context's preferences, not through Pref
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext())
                .edit().putBoolean("I_understand", true).commit();
        now = JoH.tsl();
        Sensor.create(now - 12 * HOUR_IN_MS);
    }

    @After
    public void tearDown() {
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
        Pref.removeItem("bypass_calibration_quality_check");
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        clearStoredData();
    }

    /** A Li3 sensor without calibrations is offered one finger-stick. */
    @Test
    public void options_li3NoCalibration_addCalibration() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        readings();

        // :: Act
        List<String> targets = targetClasses(new NavDrawerBuilder(xdrip.getAppContext()));

        // :: Verify
        assertThat(targets).contains(AddCalibration.class.getName());
        assertThat(targets).doesNotContain(DoubleCalibrationActivity.class.getName());
    }

    /** With only two readings, a Li3 sensor is not offered calibration yet, as G7 waits for its third reading. */
    @Test
    public void options_li3TwoReadings_noAddCalibration() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        reading(5);
        reading(0);

        // :: Act
        List<String> targets = targetClasses(new NavDrawerBuilder(xdrip.getAppContext()));

        // :: Verify
        assertThat(targets).doesNotContain(AddCalibration.class.getName());
    }

    /**
     * A reading an earlier xDrip stored has no raw value. Until three readings in a row have one, Li3 is
     * not offered calibration.
     */
    @Test
    public void options_li3ReadingWithoutRaw_noAddCalibration() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        BgReading.bgReadingInsertFromGluPro(110, now - 10 * MINUTE_IN_MS, "Li3");
        reading(5);
        reading(0);

        // :: Act
        List<String> targets = targetClasses(new NavDrawerBuilder(xdrip.getAppContext()));

        // :: Verify
        assertThat(targets).doesNotContain(AddCalibration.class.getName());
    }

    /** A calibrated Li3 sensor shows the calibration graph. */
    @Test
    public void options_li3Calibrated_calibrationGraph() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        readings();
        Calibration.create(125, xdrip.getAppContext());

        // :: Act
        List<String> targets = targetClasses(new NavDrawerBuilder(xdrip.getAppContext()));

        // :: Verify
        assertThat(targets).contains(CalibrationGraph.class.getName());
    }

    /** Another collector without calibrations still gets the two-finger-stick start. */
    @Test
    public void options_dexcomNoCalibration_initialCalibration() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        Pref.setBoolean("bypass_calibration_quality_check", true);
        readings();

        // :: Act
        List<String> targets = targetClasses(new NavDrawerBuilder(xdrip.getAppContext()));

        // :: Verify
        assertThat(targets).contains(DoubleCalibrationActivity.class.getName());
        assertThat(targets).doesNotContain(AddCalibration.class.getName());
    }

    // ================================================================================================================

    /** Three readings with a raw value, five minutes apart, as Li3 stores them. */
    private void readings() {
        for (int minutesAgo = 10; minutesAgo >= 0; minutesAgo -= 5) {
            reading(minutesAgo);
        }
    }

    /** One reading with a raw value, as Li3 stores it. */
    private void reading(int minutesAgo) {
        double value = 120 - minutesAgo;
        BgReading reading = BgReading.bgReadingInsertFromGluPro(value, now - minutesAgo * MINUTE_IN_MS, "Li3");
        reading.raw_data = value;
        reading.filtered_data = value;
        reading.age_adjusted_raw_value = value;
        reading.save();
    }

    private static List<String> targetClasses(NavDrawerBuilder builder) {
        List<String> classes = new ArrayList<>();
        for (Intent intent : builder.nav_drawer_intents) {
            classes.add(intent.getComponent().getClassName());
        }
        return classes;
    }

    private static void clearStoredData() {
        Calibration.deleteAll();
        BgReading.deleteALL();
        Sensor.deleteAll();
    }
}
