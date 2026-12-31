package com.eveningoutpost.dexdrip;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.speech.RecognizerIntent;
import android.view.View;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

/**
 * Behavioural tests for spoken, typed and watch commands arriving at the home screen.
 * <p>
 * Home handles voice and watch extras only on intents marked by xDrip's own senders ({@link Home#markInternal}).
 * Marked intents work as before; the same extras on an unmarked intent do nothing.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class HomeWatchCommandTest extends RobolectricTestWithConfig {

    private static final double READING_MGDL = 123;

    // Home starts two status threads in onCreate that loop until onPause. Every Home a test opens is paused and
    // destroyed in tearDown, so each thread ends after at most one more pass instead of running for the whole suite.
    private final List<ActivityController<Home>> launched = new ArrayList<>();

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application); // force re-bind to current Robolectric app
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        Home.resetFollowerCacheForTests();
        Pref.setBoolean("warning_agreed_to", true);
        Pref.setBoolean("I_understand", true);
        shadowOf(app()).clearNextStartedActivities();
    }

    @After
    public void tearDown() {
        for (ActivityController<Home> controller : launched) {
            controller.pause().stop().destroy();
        }
        launched.clear();
        new Delete().from(Treatments.class).execute();
        PersistentStore.removeItem("watch-last-received-text");
        PersistentStore.removeItem("home-internal-token");
        BgReading.deleteALL();
        Sensor.deleteAll();
        Pref.removeItem("warning_agreed_to");
        Pref.removeItem("I_understand");
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        Home.resetFollowerCacheForTests();
        Home.get_follower();
    }

    // ===== Commands sent by xDrip ====================================================================================

    /** A treatment xDrip passes to the home screen is shown and waits for approval. */
    @Test
    public void voicePayloadFromXdrip_isShownForApproval() {
        // :: Setup
        Home.startHomeWithExtra(app(), WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20");
        Intent intent = startedIntent();

        // :: Act
        Home home = launch(intent).get();

        // :: Verify
        assertThat(treatmentText(home)).isEqualTo("carbs 20");
        assertThat(home.findViewById(R.id.approveTreatment).getVisibility()).isEqualTo(View.VISIBLE);
        assertThat(Treatments.last()).isNull();
    }

    /** A treatment entered on the watch keypad is saved without asking, as before. */
    @Test
    public void watchKeypadFromWatch_savesTreatment() {
        // :: Setup
        WatchUpdaterService.receivedText(app(), watchKeypad("carbs 20"));
        Intent intent = startedIntent();

        // :: Act
        launch(intent);

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
        assertThat(Treatments.last().carbs).isEqualTo(20.0);
    }

    /** Approve from the watch saves the treatment that is waiting on the phone. */
    @Test
    public void approveFromWatch_savesPendingTreatment() {
        // :: Setup
        Home.startHomeWithExtra(app(), WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20");
        ActivityController<Home> controller = launch(startedIntent());
        Intent approve = new Intent(app(), Home.class).putExtra(WatchUpdaterService.WEARABLE_APPROVE_TREATMENT, "");
        Home.markInternal(approve);

        // :: Act
        controller.newIntent(approve);

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
        assertThat(Treatments.last().carbs).isEqualTo(20.0);
    }

    /** Cancel from the watch clears the treatment that is waiting on the phone. */
    @Test
    public void cancelFromWatch_clearsPendingTreatment() {
        // :: Setup
        Home.startHomeWithExtra(app(), WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20");
        ActivityController<Home> controller = launch(startedIntent());
        Intent cancel = new Intent(app(), Home.class).putExtra(WatchUpdaterService.WEARABLE_CANCEL_TREATMENT, "");
        Home.markInternal(cancel);
        assertThat(controller.get().findViewById(R.id.approveTreatment).getVisibility()).isEqualTo(View.VISIBLE);

        // :: Act
        controller.newIntent(cancel);

        // :: Verify
        assertThat(controller.get().findViewById(R.id.approveTreatment).getVisibility()).isNotEqualTo(View.VISIBLE);
        assertThat(Treatments.last()).isNull();
    }

    // ===== Intents without the mark ==================================================================================

    /** An unmarked treatment passed to the home screen is neither shown nor offered for approval. */
    @Test
    public void voicePayloadWithoutMark_isIgnored() {
        // :: Setup
        Intent intent = unmarked(WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20");

        // :: Act
        Home home = launch(intent).get();

        // :: Verify
        assertThat(home.findViewById(R.id.treatmentTextView).getVisibility()).isNotEqualTo(View.VISIBLE);
        assertThat(home.findViewById(R.id.approveTreatment).getVisibility()).isNotEqualTo(View.VISIBLE);
    }

    /** An unmarked watch keypad treatment is not saved. */
    @Test
    public void watchKeypadWithoutMark_savesNothing() {
        // :: Setup
        Intent intent = unmarked(WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, watchKeypad("carbs 20"));

        // :: Act
        launch(intent);

        // :: Verify
        assertThat(Treatments.last()).isNull();
    }

    /** An unmarked approve leaves the treatment waiting on the phone unsaved. */
    @Test
    public void approveWithoutMark_leavesPendingTreatmentUnsaved() {
        // :: Setup
        Home.startHomeWithExtra(app(), WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20");
        ActivityController<Home> controller = launch(startedIntent());

        // :: Act
        controller.newIntent(unmarked(WatchUpdaterService.WEARABLE_APPROVE_TREATMENT, ""));

        // :: Verify
        assertThat(Treatments.last()).isNull();
        assertThat(controller.get().findViewById(R.id.approveTreatment).getVisibility()).isEqualTo(View.VISIBLE);
    }

    /** An unmarked cancel leaves the treatment waiting on the phone. */
    @Test
    public void cancelWithoutMark_leavesPendingTreatment() {
        // :: Setup
        Home.startHomeWithExtra(app(), WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20");
        ActivityController<Home> controller = launch(startedIntent());

        // :: Act
        controller.newIntent(unmarked(WatchUpdaterService.WEARABLE_CANCEL_TREATMENT, ""));

        // :: Verify
        assertThat(controller.get().findViewById(R.id.approveTreatment).getVisibility()).isEqualTo(View.VISIBLE);
    }

    /** A command carrying a token that xDrip did not create is ignored. */
    @Test
    public void voicePayloadWithWrongToken_isIgnored() {
        // :: Setup
        Intent intent = unmarked(WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20")
                .putExtra("xdrip-internal-token", "not-the-real-token");

        // :: Act
        Home home = launch(intent).get();

        // :: Verify
        assertThat(home.findViewById(R.id.treatmentTextView).getVisibility()).isNotEqualTo(View.VISIBLE);
        assertThat(home.findViewById(R.id.approveTreatment).getVisibility()).isNotEqualTo(View.VISIBLE);
    }

    /** A command carrying the token kept from an earlier run, such as one restored from recents, is handled. */
    @Test
    public void voicePayloadWithStoredToken_isShownForApproval() {
        // :: Setup
        PersistentStore.setString("home-internal-token", "token-from-earlier-run");
        Intent intent = unmarked(WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20")
                .putExtra("xdrip-internal-token", "token-from-earlier-run");

        // :: Act
        Home home = launch(intent).get();

        // :: Verify
        assertThat(treatmentText(home)).isEqualTo("carbs 20");
        assertThat(home.findViewById(R.id.approveTreatment).getVisibility()).isEqualTo(View.VISIBLE);
    }

    /** A command carrying an empty token is ignored. */
    @Test
    public void voicePayloadWithEmptyToken_isIgnored() {
        // :: Setup
        Intent intent = unmarked(WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "carbs 20")
                .putExtra("xdrip-internal-token", "");

        // :: Act
        Home home = launch(intent).get();

        // :: Verify
        assertThat(home.findViewById(R.id.treatmentTextView).getVisibility()).isNotEqualTo(View.VISIBLE);
        assertThat(home.findViewById(R.id.approveTreatment).getVisibility()).isNotEqualTo(View.VISIBLE);
    }

    /** A keypad entry left over from speech input is not saved by a later unmarked intent. */
    @Test
    public void unmarkedIntentAfterKeypadTextFromSpeech_savesNothing() {
        // :: Setup
        ActivityController<Home> controller = launch(new Intent(app(), Home.class));
        Home home = controller.get();
        controller.newIntent(new Intent(app(), Home.class).putExtra(Home.START_SPEECH_RECOGNITION, "ok"));
        Intent spoken = new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS,
                new ArrayList<>(Collections.singletonList(watchKeypad("carbs 20"))));
        shadowOf(home).receiveResult(speechRequest(home), Activity.RESULT_OK, spoken);
        assertThat(Treatments.last()).isNull();

        // :: Act
        controller.newIntent(unmarked("unrelated-extra", "1"));

        // :: Verify
        assertThat(Treatments.last()).isNull();
    }

    /** An unmarked voice command does not change stored data. */
    @Test
    public void dataCommandWithoutMark_keepsReadings() {
        // :: Setup
        Sensor.create(JoH.tsl() - Constants.HOUR_IN_MS);
        BgReading.bgReadingInsertFromGluPro(READING_MGDL, JoH.tsl() - Constants.MINUTE_IN_MS, "test");
        Intent intent = unmarked(WatchUpdaterService.WEARABLE_VOICE_PAYLOAD, "delete all glucose data");
        assertThat(BgReading.last()).isNotNull();

        // :: Act
        launch(intent);

        // :: Verify
        assertThat(BgReading.last()).isNotNull();
    }

    // ===== Helpers ===================================================================================================

    /** Starts Home with the intent and remembers it, so tearDown can pause and destroy it. */
    private ActivityController<Home> launch(Intent intent) {
        ActivityController<Home> controller = Robolectric.buildActivity(Home.class, intent).setup();
        launched.add(controller);
        return controller;
    }

    private static Application app() {
        return RuntimeEnvironment.application;
    }

    private static Intent startedIntent() {
        Intent intent = shadowOf(app()).getNextStartedActivity();
        assertThat(intent).isNotNull();
        return intent;
    }

    private static Intent unmarked(String extra, String text) {
        return new Intent(app(), Home.class).putExtra(extra, text);
    }

    private static Intent speechRequest(Home home) {
        ShadowActivity.IntentForResult started;
        while ((started = shadowOf(home).getNextStartedActivityForResult()) != null) {
            if (RecognizerIntent.ACTION_RECOGNIZE_SPEECH.equals(started.intent.getAction())) return started.intent;
        }
        throw new AssertionError("Speech recognition was not started");
    }

    /** The text the watch keypad sends: a marker with the entry time in seconds, then the entry. */
    private static String watchKeypad(String entry) {
        return "watchkeypad " + (JoH.tsl() / 1000) + " " + entry;
    }

    private static String treatmentText(Home home) {
        TextView view = home.findViewById(R.id.treatmentTextView);
        return view.getText().toString();
    }
}
