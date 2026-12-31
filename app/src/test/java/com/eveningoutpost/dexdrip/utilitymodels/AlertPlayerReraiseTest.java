package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertWithMessage;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.os.Looper;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.shadows.ShadowMediaPlayer;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Tests that an alert can sound again after its previous sound has finished.
 * <p>
 * When a sound finishes, its media player is released on a background thread. The player kept a
 * reference to it, and the next sound asked that released player whether it was still playing, which
 * throws. A re-raised alert, such as a missed-reading alert, then crashed instead of sounding.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class AlertPlayerReraiseTest extends RobolectricTestWithConfig {

    private static final String MISSED_READING = "bg_missed_alerts";   // priority 95
    private static final String HIGH_GLUCOSE = "high_glucose_level";   // priority 85

    /** Every media player created, in order, so the test can wait for one to be released. */
    private final List<ShadowMediaPlayer> createdPlayers = new ArrayList<>();
    /** How many times a sound was handed to a media player. */
    private int soundsRequested;

    // ---------------------------------------------------------------------------------------------------------------------

    @Before
    public void recordEveryPlayerAndSound() {
        ShadowMediaPlayer.setCreateListener((player, shadow) -> {
            // A released player throws when used, as it does on a phone.
            shadow.setInvalidStateBehavior(ShadowMediaPlayer.InvalidStateBehavior.EMULATE);
            createdPlayers.add(shadow);
        });
        ShadowMediaPlayer.setMediaInfoProvider(dataSource -> {
            soundsRequested++;
            return new ShadowMediaPlayer.MediaInfo(1000, 0);
        });
        // A tag left behind by another test class would block or preempt this one.
        AlertPlayer.activeTag = "";
    }

    @After
    public void clearStateLeftForOtherTestClasses() {
        AlertPlayer.getPlayer().stopAlert(context(), false, false, false);
        ShadowMediaPlayer.resetStaticState();
        AlertPlayer.activeTag = "";
    }

    // ---------------------------------------------------------------------------------------------------------------------

    /** A missed-reading alert raised again after its first sound has finished plays a second time. */
    @Test
    public void alertRaisedAgainAfterItsSoundFinishedPlaysAgain() throws InterruptedException {
        // :: Setup
        triggerSound(MISSED_READING);
        playUntilFinishedAndReleased();

        // :: Act
        triggerSound(MISSED_READING);
        playForAWhile();

        // :: Verify
        assertWithMessage("state of the player for the alert raised a second time")
                .that(lastPlayer().getState())
                .isEqualTo(ShadowMediaPlayer.State.STARTED);
    }

    /** A lower-priority alert raised while a higher one is still sounding is ignored, not played over it. */
    @Test
    public void lowerPriorityAlertWhileAHigherOneIsSoundingIsIgnored() {
        // :: Setup
        triggerSound(MISSED_READING);
        playForAWhile();

        // :: Act
        triggerSound(HIGH_GLUCOSE);

        // :: Verify
        assertWithMessage("sounds handed to a media player when a lower alert came during a higher one")
                .that(soundsRequested)
                .isEqualTo(1);
    }

    /** A higher-priority alert raised while a lower one is still sounding takes over and plays. */
    @Test
    public void higherPriorityAlertWhileALowerOneIsSoundingPlays() {
        // :: Setup
        triggerSound(HIGH_GLUCOSE);
        playForAWhile();

        // :: Act
        triggerSound(MISSED_READING);
        playForAWhile();

        // :: Verify
        assertWithMessage("state of the player for a higher alert that came during a lower one")
                .that(lastPlayer().getState())
                .isEqualTo(ShadowMediaPlayer.State.STARTED);
    }

    // ---------------------------------------------------------------------------------------------------------------------

    /** Lets the sound start and play for less than its length, so it is still sounding. */
    private void playForAWhile() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
    }

    /** Lets the sound play to its end, then waits for the background thread that releases its player. */
    private void playUntilFinishedAndReleased() throws InterruptedException {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        final ShadowMediaPlayer finished = lastPlayer();
        for (int waited = 0; finished.getState() != ShadowMediaPlayer.State.END && waited < 5000; waited += 50) {
            Thread.sleep(50);
        }
        assertWithMessage("state of the player after its sound finished")
                .that(finished.getState())
                .isEqualTo(ShadowMediaPlayer.State.END);
    }

    /** Triggers the sound as an alert that overrides silent mode, so the ringer mode and volume do not matter. */
    private void triggerSound(String type) {
        AlertPlayer.getPlayer().triggerSoundAndVibration(context(), true, "default", true, 0.3f, type, false, null);
    }

    private ShadowMediaPlayer lastPlayer() {
        return createdPlayers.get(createdPlayers.size() - 1);
    }

    private Context context() {
        return xdrip.getAppContext();
    }
}
