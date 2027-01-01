package com.eveningoutpost.dexdrip.models;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import org.junit.Test;

public class BgReadingTest extends RobolectricTestWithConfig {

    @Test
    public void updateCalculatedValue_nonPositive_setsErrorAndHidesSlope() {
        BgReading bg = new BgReading();
        bg.calculated_value = 0;

        BgReading.updateCalculatedValueToWithinMinMax(bg);

        assertThat(bg.calculated_value).isEqualTo((double) BgReading.BG_READING_ERROR_VALUE);
        assertThat(bg.hide_slope).isTrue();
    }

    @Test
    public void updateCalculatedValue_lowPreCalibrated_allowsCloserToRangeButClipsFurther() {
        BgReading bg = new BgReading();
        bg.age_adjusted_raw_value = 5.0;

        bg.calculated_value = 6.0;
        BgReading.updateCalculatedValueToWithinMinMax(bg);
        assertThat(bg.calculated_value).isEqualTo(6.0);

        bg.calculated_value = 3.0;
        BgReading.updateCalculatedValueToWithinMinMax(bg);
        assertThat(bg.calculated_value).isEqualTo(5.0);
    }

    @Test
    public void updateCalculatedValue_highPreCalibrated_allowsCloserToRangeButClipsFurther() {
        BgReading bg = new BgReading();
        bg.age_adjusted_raw_value = 450.0;

        bg.calculated_value = 420.0;
        BgReading.updateCalculatedValueToWithinMinMax(bg);
        assertThat(bg.calculated_value).isEqualTo(420.0);

        bg.calculated_value = 460.0;
        BgReading.updateCalculatedValueToWithinMinMax(bg);
        assertThat(bg.calculated_value).isEqualTo(450.0);
    }

    @Test
    public void displayValue_formatsBoundariesCorrectly() {
        BgReading bg = new BgReading();

        bg.calculated_value = 29.0;
        assertThat(bg.displayValue(null)).isEqualTo("LOW");

        bg.calculated_value = 30.0;
        assertThat(bg.displayValue(null)).isEqualTo("30");

        bg.calculated_value = 400.0;
        assertThat(bg.displayValue(null)).isEqualTo("HIGH");
    }

    @Test
    public void updateCalculatedValue_inRangePreCalibrated_clampsToDisplayMinMax() {
        BgReading bg = new BgReading();

        // In-range low pushed below minimum -> clamped to BG_READING_MINIMUM_VALUE (29)
        bg.age_adjusted_raw_value = 32.0;
        bg.calculated_value = 25.0;
        BgReading.updateCalculatedValueToWithinMinMax(bg);
        assertThat(bg.calculated_value).isEqualTo((double) BgReading.BG_READING_MINIMUM_VALUE);

        // In-range high pushed above maximum -> clamped to BG_READING_MAXIMUM_VALUE (400)
        bg.age_adjusted_raw_value = 395.0;
        bg.calculated_value = 410.0;
        BgReading.updateCalculatedValueToWithinMinMax(bg);
        assertThat(bg.calculated_value).isEqualTo((double) BgReading.BG_READING_MAXIMUM_VALUE);
    }

    @Test
    public void updateCalculatedValue_negativeResultWithPositivePreCalibrated_clampsToPreCalibrated() {
        BgReading bg = new BgReading();
        bg.age_adjusted_raw_value = 25.0;
        bg.calculated_value = -5.0;

        BgReading.updateCalculatedValueToWithinMinMax(bg);

        assertThat(bg.calculated_value).isEqualTo(25.0);
        assertThat(bg.hide_slope).isFalse();
    }

}
