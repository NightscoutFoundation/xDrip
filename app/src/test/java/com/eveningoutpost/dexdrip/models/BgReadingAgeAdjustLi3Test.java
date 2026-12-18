package com.eveningoutpost.dexdrip.models;

import static com.eveningoutpost.dexdrip.utilitymodels.Constants.HOUR_IN_MS;
import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

/**
 * Tests that a Li3 raw value is not adjusted for a young sensor's age. Li3 reports mg/dL, and the adjustment made for
 * Dexcom raw counts would raise a calibrated Li3 reading by up to 45% on the first day.
 *
 * @author Asbjørn Aarrestad - 2026-12-08
 */
public class BgReadingAgeAdjustLi3Test extends RobolectricTestWithConfig {

    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
    }

    @After
    public void tearDown() {
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
    }

    /** A Li3 reading an hour into the sensor keeps its raw value. */
    @Test
    public void calculateAgeAdjustedRawValue_li3NewSensor_unchanged() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        BgReading reading = youngReading();

        // :: Act
        reading.calculateAgeAdjustedRawValue();

        // :: Verify
        assertThat(reading.age_adjusted_raw_value).isEqualTo(100.0);
    }

    /** A Dexcom reading an hour into the sensor is still adjusted upwards. */
    @Test
    public void calculateAgeAdjustedRawValue_dexcomNewSensor_stillAdjusted() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        BgReading reading = youngReading();

        // :: Act
        reading.calculateAgeAdjustedRawValue();

        // :: Verify
        assertThat(reading.age_adjusted_raw_value).isGreaterThan(100.0);
    }

    // ================================================================================================================

    private static BgReading youngReading() {
        BgReading reading = new BgReading();
        reading.raw_data = 100;
        reading.time_since_sensor_started = HOUR_IN_MS;
        return reading;
    }
}
