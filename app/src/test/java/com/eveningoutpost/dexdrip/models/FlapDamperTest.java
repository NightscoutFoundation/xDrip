package com.eveningoutpost.dexdrip.models;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static com.google.common.truth.Truth.assertThat;

/**
 * Glucose numbers are mmol/L. The damper compares them to the threshold only,
 * so the same cases hold in mg/dL.
 */
public class FlapDamperTest {

    private static final double LOW = 4.0;
    private static final int DELAY = 600;
    private static final int MAX_VOLATILITY = 1800;

    @Test
    public void briefDipThenRiseDoesNotAlarm() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));
        samples.add(at(300, 4.1));
        samples.add(at(600, 4.3));
        samples.add(at(900, 4.5));

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void singleSpikeIsDroppedWhenVolatilityWindowEnds() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));
        samples.add(at(300, 4.2));
        samples.add(at(600, 4.3));

        assertThat(FlapDamper.shouldFire(false, LOW, DELAY, DELAY, samples)).isFalse();
    }

    @Test
    public void sustainedLowAlarmsOnceDelayElapses() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));
        samples.add(at(300, 3.8));
        samples.add(at(600, 3.7));

        assertThat(fireLow(samples)).isTrue();
    }

    @Test
    public void sustainedLowDoesNotAlarmBeforeDelay() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));
        samples.add(at(300, 3.8));

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void inRangeLeadInDoesNotStartTheVolatilityClock() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 4.5));
        samples.add(at(300, 4.3));
        for (int second = 600; second <= 1800; second += 300) {
            samples.add(at(second, ((second - 600) / 300) % 2 == 0 ? 3.9 : 4.1));
        }

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void oscillationBeforeVolatilityWindowDoesNotAlarm() {
        assertThat(fireLow(oscillation(900))).isFalse();
    }

    @Test
    public void oscillationThroughVolatilityWindowAlarms() {
        assertThat(fireLow(oscillation(1800))).isTrue();
    }

    @Test
    public void twoDipsThenStableRecoveryDoesNotAlarm() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));
        samples.add(at(300, 4.1));
        samples.add(at(600, 3.9));
        samples.add(at(900, 4.5));
        samples.add(at(1200, 5.0));
        samples.add(at(1500, 5.0));

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void sustainedHighAlarmsOnceDelayElapses() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 10.1));
        samples.add(at(300, 10.4));
        samples.add(at(600, 10.8));

        assertThat(FlapDamper.shouldFire(true, 10.0, DELAY, MAX_VOLATILITY, samples)).isTrue();
    }

    @Test
    public void highSpikeThenFallDoesNotAlarm() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 10.4));
        samples.add(at(300, 9.6));
        samples.add(at(600, 9.2));
        samples.add(at(900, 8.8));

        assertThat(FlapDamper.shouldFire(true, 10.0, DELAY, MAX_VOLATILITY, samples)).isFalse();
    }

    @Test
    public void highOscillationThroughVolatilityWindowAlarmsOnRemainingHighs() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        for (int second = 0; second <= MAX_VOLATILITY; second += 300) {
            samples.add(at(second, second / 300 % 2 == 0 ? 10.6 : 9.4));
        }

        assertThat(FlapDamper.shouldFire(true, 10.0, DELAY, MAX_VOLATILITY, samples)).isTrue();
    }

    @Test
    public void valueSittingOnThresholdCountsAsPastIt() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 4.0));
        samples.add(at(300, 4.0));
        samples.add(at(600, 4.0));

        assertThat(fireLow(samples)).isTrue();
    }

    @Test
    public void volatilityShorterThanDelayStillWaitsForTheDelay() {
        List<FlapDamper.Sample> samples = oscillation(600);

        assertThat(FlapDamper.shouldFire(false, LOW, DELAY, 0, samples)).isTrue();
        assertThat(FlapDamper.shouldFire(false, LOW, DELAY, 0, oscillation(300))).isFalse();
    }

    @Test
    public void zeroDelayAlarmsOnTheCurrentReading() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));

        assertThat(FlapDamper.shouldFire(false, LOW, 0, MAX_VOLATILITY, samples)).isTrue();
        assertThat(FlapDamper.shouldFire(false, LOW, 0, MAX_VOLATILITY, CollectionsSingleton(at(0, 4.2)))).isFalse();
    }

    private static boolean fireLow(List<FlapDamper.Sample> samples) {
        return FlapDamper.shouldFire(false, LOW, DELAY, MAX_VOLATILITY, samples);
    }

    private static List<FlapDamper.Sample> oscillation(int untilSecond) {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        for (int second = 0; second <= untilSecond; second += 300) {
            samples.add(at(second, second / 300 % 2 == 0 ? 3.9 : 4.1));
        }
        return samples;
    }

    private static FlapDamper.Sample at(int second, double mmol) {
        return new FlapDamper.Sample(second * 1000L, mmol);
    }

    private static List<FlapDamper.Sample> CollectionsSingleton(FlapDamper.Sample sample) {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(sample);
        return samples;
    }
}
