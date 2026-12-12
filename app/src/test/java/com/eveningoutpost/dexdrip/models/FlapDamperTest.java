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
        samples.add(at(60, 4.1));
        samples.add(at(120, 4.3));
        samples.add(at(180, 4.5));

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void singleSpikeIsDroppedWhenVolatilityWindowEnds() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));
        for (int second = 60; second <= 600; second += 60) {
            samples.add(at(second, 4.2));
        }

        assertThat(FlapDamper.shouldFire(false, LOW, DELAY, DELAY, samples)).isFalse();
    }

    @Test
    public void sustainedLowAlarmsOnceDelayElapses() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        for (int second = 0; second <= 600; second += 60) {
            samples.add(at(second, 3.8));
        }

        assertThat(fireLow(samples)).isTrue();
    }

    @Test
    public void sustainedLowDoesNotAlarmBeforeDelay() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        for (int second = 0; second <= 540; second += 60) {
            samples.add(at(second, 3.8));
        }

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void inRangeLeadInDoesNotStartTheVolatilityClock() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 4.5));
        samples.add(at(60, 4.3));
        for (int second = 120; second <= 1800; second += 60) {
            samples.add(at(second, ((second - 120) / 60) % 2 == 0 ? 3.9 : 4.1));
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
        samples.add(at(60, 4.1));
        samples.add(at(120, 3.9));
        for (int second = 180; second <= 780; second += 60) {
            samples.add(at(second, 5.0));
        }

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void sustainedHighAlarmsOnceDelayElapses() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        for (int second = 0; second <= 600; second += 60) {
            samples.add(at(second, 10.4));
        }

        assertThat(FlapDamper.shouldFire(true, 10.0, DELAY, MAX_VOLATILITY, samples)).isTrue();
    }

    @Test
    public void highSpikeThenFallDoesNotAlarm() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 10.4));
        for (int second = 60; second <= 600; second += 60) {
            samples.add(at(second, 9.2));
        }

        assertThat(FlapDamper.shouldFire(true, 10.0, DELAY, MAX_VOLATILITY, samples)).isFalse();
    }

    @Test
    public void highOscillationThroughVolatilityWindowAlarmsOnRemainingHighs() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        for (int second = 0; second <= MAX_VOLATILITY; second += 60) {
            samples.add(at(second, second / 60 % 2 == 0 ? 10.6 : 9.4));
        }

        assertThat(FlapDamper.shouldFire(true, 10.0, DELAY, MAX_VOLATILITY, samples)).isTrue();
    }

    @Test
    public void valueSittingOnThresholdCountsAsPastIt() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        for (int second = 0; second <= 600; second += 60) {
            samples.add(at(second, 4.0));
        }

        assertThat(fireLow(samples)).isTrue();
    }

    @Test
    public void volatilityShorterThanDelayStillWaitsForTheDelay() {
        List<FlapDamper.Sample> samples = oscillation(600);

        assertThat(FlapDamper.shouldFire(false, LOW, DELAY, 0, samples)).isTrue();
        assertThat(FlapDamper.shouldFire(false, LOW, DELAY, 0, oscillation(300))).isFalse();
    }

    @Test
    public void gapLongerThanThreeMinutesUsesTheLatestValue() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 5.0));
        samples.add(at(60, 5.0));
        samples.add(at(60 + 181, 3.5));

        assertThat(fireLow(samples)).isTrue();
    }

    @Test
    public void gapOfThreeMinutesStillWaitsForTheDelay() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.9));
        samples.add(at(180, 3.8));

        assertThat(fireLow(samples)).isFalse();
    }

    @Test
    public void gapLongerThanThreeMinutesInRangeDoesNotAlarm() {
        List<FlapDamper.Sample> samples = new ArrayList<>();
        samples.add(at(0, 3.5));
        samples.add(at(181, 4.5));

        assertThat(fireLow(samples)).isFalse();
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
        for (int second = 0; second <= untilSecond; second += 60) {
            samples.add(at(second, second / 60 % 2 == 0 ? 3.9 : 4.1));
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
