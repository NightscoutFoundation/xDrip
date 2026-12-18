package com.eveningoutpost.dexdrip.models;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Holds a threshold alert until glucose has stayed past the threshold, and stops
 * a single spike from being silenced forever by bouncing around the line.
 *
 * Delay: the alarm fires only when every reading in a continuous run has stayed
 * past the threshold for at least {@code delaySeconds}. A dip to 3.9 that is
 * followed by 4.1 does not alarm.
 *
 * Max volatility: the episode starts at the first crossing after glucose was
 * last stably back in range. If that episode reaches {@code maxVolatilitySeconds}
 * without a full delay on either side, the single worst reading is dropped
 * (highest for a high alert, lowest for a low alert). If a past-threshold
 * reading remains, the alarm fires. If that worst reading was the only one,
 * it was a spike and the alarm does not fire.
 *
 * If the newest reading arrives more than three minutes after the previous one,
 * the alarm uses that newest value immediately.
 *
 * Keep the app and wear copies of this class the same.
 */
public final class FlapDamper {

    public static final class Sample {
        public final long timestampMs;
        public final double value;

        public Sample(long timestampMs, double value) {
            this.timestampMs = timestampMs;
            this.value = value;
        }
    }

    static final long DATA_GAP_MS = 3 * 60 * 1000L;

    private FlapDamper() {
    }

    public static boolean beyond(boolean above, double threshold, double value) {
        if (above) {
            return value >= threshold;
        }
        return value <= threshold;
    }

    public static boolean shouldFire(boolean above, double threshold, int delaySeconds, int maxVolatilitySeconds, List<Sample> samples) {
        List<Sample> ordered = ordered(samples);
        if (ordered.isEmpty()) {
            return false;
        }
        if (delaySeconds < 1 || readingGap(ordered)) {
            return beyond(above, threshold, ordered.get(ordered.size() - 1).value);
        }
        long delayMs = delaySeconds * 1000L;
        // A shorter volatility window would alarm before the confirmation delay, or never
        // release a bounce. The window is at least the delay.
        int volatilitySeconds = maxVolatilitySeconds < delaySeconds ? delaySeconds : maxVolatilitySeconds;
        if (confirmedBeyond(ordered, above, threshold, delayMs)) {
            return true;
        }
        Long episodeStart = episodeStart(ordered, above, threshold, delayMs);
        if (episodeStart == null) {
            return false;
        }
        long now = ordered.get(ordered.size() - 1).timestampMs;
        if (now - episodeStart < volatilitySeconds * 1000L) {
            return false;
        }
        List<Sample> withoutWorst = dropWorst(ordered, episodeStart, above);
        if (confirmedBeyond(withoutWorst, above, threshold, delayMs)) {
            return true;
        }
        return anyBeyondFrom(withoutWorst, episodeStart, above, threshold);
    }

    private static List<Sample> ordered(List<Sample> samples) {
        List<Sample> ordered = new ArrayList<>();
        if (samples == null) {
            return ordered;
        }
        for (Sample sample : samples) {
            if (sample == null || sample.value != sample.value) {
                continue;
            }
            ordered.add(sample);
        }
        Collections.sort(ordered, new Comparator<Sample>() {
            @Override
            public int compare(Sample left, Sample right) {
                return Long.compare(left.timestampMs, right.timestampMs);
            }
        });
        return ordered;
    }

    private static boolean readingGap(List<Sample> ordered) {
        int last = ordered.size() - 1;
        if (last < 1) {
            return false;
        }
        return ordered.get(last).timestampMs - ordered.get(last - 1).timestampMs > DATA_GAP_MS;
    }

    static boolean confirmedBeyond(List<Sample> ordered, boolean above, double threshold, long delayMs) {
        if (ordered.isEmpty()) {
            return false;
        }
        int last = ordered.size() - 1;
        if (!beyond(above, threshold, ordered.get(last).value)) {
            return false;
        }
        long end = ordered.get(last).timestampMs;
        long start = end;
        for (int i = last; i >= 0; i--) {
            if (!beyond(above, threshold, ordered.get(i).value)) {
                break;
            }
            start = ordered.get(i).timestampMs;
        }
        return end - start >= delayMs;
    }

    /**
     * @return start of the current unresolved episode, or null when glucose has been
     * back in range for the full delay (or never crossed).
     */
    static Long episodeStart(List<Sample> ordered, boolean above, double threshold, long delayMs) {
        Long safeStart = null;
        Long resolvedThrough = null;
        for (Sample sample : ordered) {
            if (!beyond(above, threshold, sample.value)) {
                if (safeStart == null) {
                    safeStart = sample.timestampMs;
                }
                if (sample.timestampMs - safeStart >= delayMs) {
                    resolvedThrough = sample.timestampMs;
                }
            } else {
                safeStart = null;
            }
        }
        if (safeStart != null && ordered.get(ordered.size() - 1).timestampMs - safeStart >= delayMs) {
            return null;
        }
        long after = resolvedThrough == null ? Long.MIN_VALUE : resolvedThrough;
        Long start = null;
        for (Sample sample : ordered) {
            if (sample.timestampMs <= after) {
                continue;
            }
            if (beyond(above, threshold, sample.value)) {
                start = sample.timestampMs;
                break;
            }
        }
        return start;
    }

    static List<Sample> dropWorst(List<Sample> ordered, long episodeStart, boolean above) {
        int worst = -1;
        for (int i = 0; i < ordered.size(); i++) {
            Sample sample = ordered.get(i);
            if (sample.timestampMs < episodeStart) {
                continue;
            }
            if (worst < 0) {
                worst = i;
                continue;
            }
            double worstValue = ordered.get(worst).value;
            if (above ? sample.value > worstValue : sample.value < worstValue) {
                worst = i;
            }
        }
        List<Sample> kept = new ArrayList<>();
        for (int i = 0; i < ordered.size(); i++) {
            if (i != worst) {
                kept.add(ordered.get(i));
            }
        }
        return kept;
    }

    private static boolean anyBeyondFrom(List<Sample> ordered, long episodeStart, boolean above, double threshold) {
        for (Sample sample : ordered) {
            if (sample.timestampMs >= episodeStart && beyond(above, threshold, sample.value)) {
                return true;
            }
        }
        return false;
    }
}
