package com.eveningoutpost.dexdrip.models;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static com.google.common.truth.Truth.assertThat;

/**
 * Various tests for {@link Calibration} class
 * <p>
 * JoH is instrumented so that JoH.tsl() reads Robolectric's paused clock. Both calibrations made by
 * initialCalibration() then get the same timestamp every run, however fast or slow the machine is. The paused
 * clock starts near 1970, so it is first moved to now: Calibration still reads new Date() for its 4-day window.
 *
 * @author Asbjørn Aarrestad - 2018.03
 */
@Config(instrumentedPackages = {"com.eveningoutpost.dexdrip.models.JoH"})
public class CalibrationTest extends RobolectricTestWithConfig {

    @Before
    public void movePausedClockToNow() {
        ShadowSystemClock.advanceBy(Duration.ofMillis(new Date().getTime() - JoH.tsl()));
    }

    // TODO Remove initial calibration code from xDrip as no device in the market requires it any longer.
    //  After which, this test can be removed as well.
    @Test
    public void initialCalibration_raisingBg_OK() {
        // :: Setup
        // Add mock sensor
        Sensor mockSensor = new Sensor();
        mockSensor.started_at = JoH.tsl() - (1000 * 60 * 20);
        mockSensor.uuid = UUID.randomUUID().toString();
        mockSensor.save();

        // Add mock bg readings
        addMockBgReading(125, 11, mockSensor);
        addMockBgReading(130, 6, mockSensor);
        addMockBgReading(135, 1, mockSensor);

        // :: Act
        Calibration.initialCalibration(140, 145, RuntimeEnvironment.application.getApplicationContext());

        // :: Verify
        List<Calibration> calibrations = Calibration.getCalibrationsForSensor(Sensor.currentSensor(), 3);
        assertThat(calibrations).hasSize(2);
        Calibration calibration1 = withBg(calibrations, 145);
        assertThat(calibration1.bg).isWithin(0.01).of(145);
        assertThat(calibration1.raw_value).isWithin(0.01).of(135);
        assertThat(calibration1.slope).isWithin(0.001).of(1);
        assertThat(calibration1.intercept).isWithin(0.001).of(9.9);

        Calibration calibration2 = withBg(calibrations, 140);
        assertThat(calibration2.timestamp).isEqualTo(calibration1.timestamp);
        assertThat(calibration2.bg).isWithin(0.01).of(140);
        assertThat(calibration2.raw_value).isWithin(0.01).of(130);
        assertThat(calibration2.slope).isWithin(0.001).of(1);
        assertThat(calibration2.intercept).isWithin(0.001).of(10);
    }

    // TODO Remove initial calibration code from xDrip as no device in the market requires it any longer.
    //  After which, this test can be removed as well.
    @Test
    public void initialCalibration_fallingBg_OK() {
        // :: Setup
        // Add mock sensor
        Sensor mockSensor = new Sensor();
        mockSensor.started_at = JoH.tsl() - (1000 * 60 * 20);
        mockSensor.uuid = UUID.randomUUID().toString();
        mockSensor.save();

        // Add mock bg readings
        addMockBgReading(135, 11, mockSensor);
        addMockBgReading(130, 6, mockSensor);
        addMockBgReading(125, 1, mockSensor);

        // :: Act
        Calibration.initialCalibration(145, 140, RuntimeEnvironment.application);

        // :: Verify
        List<Calibration> calibrations = Calibration.getCalibrationsForSensor(Sensor.currentSensor(), 3);
        assertThat(calibrations).hasSize(2);
        Calibration calibration1 = withBg(calibrations, 145);
        assertThat(calibration1.bg).isWithin(0.01).of(145);
        assertThat(calibration1.raw_value).isWithin(0.01).of(130);
        assertThat(calibration1.slope).isWithin(0.001).of(1);
        assertThat(calibration1.intercept).isWithin(0.001).of(14.9);

        Calibration calibration2 = withBg(calibrations, 140);
        assertThat(calibration2.timestamp).isEqualTo(calibration1.timestamp);
        assertThat(calibration2.bg).isWithin(0.01).of(140);
        assertThat(calibration2.raw_value).isWithin(0.01).of(125);
        assertThat(calibration2.slope).isWithin(0.001).of(1);
        assertThat(calibration2.intercept).isWithin(0.001).of(15);
    }

    /**
     * Characterization: create() reads units/history prefs via
     * PreferenceManager.getDefaultSharedPreferences() and returns null for out-of-range glucose.
     * Exercises the second PreferenceManager call site (distinct from initialCalibration above),
     * locking behaviour across the android.preference → androidx.preference import swap.
     */
    @Test
    public void create_returnsNullWhenGlucoseOutOfRange() {
        // :: Act
        Calibration calibration = Calibration.create(10000, 0, RuntimeEnvironment.application);

        // :: Verify
        assertThat(calibration).isNull();
    }

    // ===== Internal Helpers ======================================================================

    /** The calibration with this bg. Both have the same timestamp, so their order in the list is not fixed. */
    private static Calibration withBg(List<Calibration> calibrations, double bg) {
        for (Calibration calibration : calibrations) {
            if (Math.abs(calibration.bg - bg) < 0.01) {
                return calibration;
            }
        }
        throw new AssertionError("No calibration with bg " + bg);
    }

    private void addMockBgReading(int raw_data, int minutes, Sensor sensor) {
        BgReading mockReading = new BgReading();
        mockReading.raw_data = raw_data;
        mockReading.timestamp = JoH.tsl() - (1000 * 60 * minutes);
        mockReading.sensor = sensor;
        mockReading.age_adjusted_raw_value = raw_data + 0.1;
        mockReading.save();
    }
}
