package com.eveningoutpost.dexdrip;

import android.util.Base64;

import androidx.preference.PreferenceManager;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.models.Calibration;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.Treatments;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utils.CipherUtils;
import com.google.firebase.messaging.RemoteMessage;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static com.google.common.truth.Truth.assertThat;

/**
 * Behavioural tests for how {@link GcmListenerSvc} treats the payload of an inbound sync message.
 * <p>
 * A sync sender always encrypts a non-empty payload with the group key, so an inbound payload that
 * is not empty must decrypt before the action runs. A short payload that was never encrypted, or a
 * payload that does not decrypt with our key, is dropped instead of being acted on. An empty
 * payload is still accepted where a sender may send one, but not for clearing a calibration, which
 * senders have named since 2017, nor for a delete of all treatments, which senders now send with
 * their time.
 * <p>
 * Messages are delivered the way xDrip Cloud delivers them: through an injectable service, with
 * the channel in {@code yfrom}.
 *
 * @author Asbjørn Aarrestad - 2026.11
 */
public class GcmListenerSvcPayloadTest extends RobolectricTestWithConfig {

    private static final String SHORT_UUID = "short-uuid";
    private static final String SIXTEEN_CHAR_UUID = "sixteen-char-id1";
    private static final String CALIBRATION_UUID = "calibration-uuid";
    private static final String IGNORED_DELETE_ALL_NOTICE =
            "A delete of all treatments was ignored. Update xDrip on all phones that sync.";

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.getApplication()); // force re-bind to current Robolectric app
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear()
                .putString("dex_collection_method", "Follower").commit();
        Home.resetFollowerCacheForTests();
        GcmActivity.cease_all_activity = false;
        Treatments.delete_all();
        deleteSensorsAndCalibrations();
        new Delete().from(UserError.class).execute();
        JoH.clearRatelimit(GcmListenerSvc.IGNORED_DELETE_ALL_RATELIMIT);
    }

    /** Lifts the cease, clears the store, the treatments and the event log, then caches "not a follower". */
    @After
    public void tearDown() {
        GcmActivity.cease_all_activity = false;
        Treatments.delete_all();
        deleteSensorsAndCalibrations();
        new Delete().from(UserError.class).execute();
        JoH.clearRatelimit(GcmListenerSvc.IGNORED_DELETE_ALL_RATELIMIT);
        PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext()).edit().clear().commit();
        Home.resetFollowerCacheForTests();
        Home.get_follower();
    }

    // ===== Short payloads ============================================================================================

    /** A delete of one treatment, encrypted with the group key, deletes it. */
    @Test
    public void encryptedDeleteOfOneTreatmentDeletesIt() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl(), SHORT_UUID);

        // :: Act
        receive("dt", CipherUtils.encryptString(SHORT_UUID));

        // :: Verify
        assertThat(Treatments.byuuid(SHORT_UUID)).isNull();
    }

    /** The same delete sent as plain text was never encrypted, so it is dropped. */
    @Test
    public void plainTextDeleteOfOneTreatmentIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl(), SHORT_UUID);

        // :: Act
        receive("dt", SHORT_UUID);

        // :: Verify
        assertThat(Treatments.byuuid(SHORT_UUID)).isNotNull();
    }

    /** A plain-text payload of exactly 16 characters is still too short to be encrypted, and is dropped. */
    @Test
    public void sixteenCharacterPlainTextPayloadIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl(), SIXTEEN_CHAR_UUID);

        // :: Act
        receive("dt", SIXTEEN_CHAR_UUID);

        // :: Verify
        assertThat(Treatments.byuuid(SIXTEEN_CHAR_UUID)).isNotNull();
    }

    // ===== Empty payloads and payloads that do not decrypt ===========================================================

    /** A delete-all with the sender's time, encrypted with the group key, deletes the treatments. */
    @Test
    public void deleteAllWithEncryptedTimestampDeletesTreatments() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", CipherUtils.encryptString(Long.toString(JoH.tsl())));

        // :: Verify
        assertThat(Treatments.last()).isNull();
    }

    /** A delete-all whose payload decrypts but is not a time was not sent by xDrip, so nothing is deleted. */
    @Test
    public void deleteAllWithEncryptedTextThatIsNotATimeIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", CipherUtils.encryptString("not a time"));

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
    }

    /** A delete-all sent more than a day ago is not acted on, so an old one cannot be sent again later. */
    @Test
    public void deleteAllWithTimeOlderThanADayIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", CipherUtils.encryptString(Long.toString(JoH.tsl() - 2 * Constants.DAY_IN_MS)));

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
    }

    /** A delete-all with a time more than a day ahead of ours is not acted on either. */
    @Test
    public void deleteAllWithTimeMoreThanADayAheadIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", CipherUtils.encryptString(Long.toString(JoH.tsl() + 2 * Constants.DAY_IN_MS)));

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
    }

    /** A delete-all from a phone whose clock is some hours off still deletes the treatments. */
    @Test
    public void deleteAllWithTimeHoursOffDeletesTreatments() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", CipherUtils.encryptString(Long.toString(JoH.tsl() - 20 * Constants.HOUR_IN_MS)));

        // :: Verify
        assertThat(Treatments.last()).isNull();
    }

    /** A delete-all whose number is too large to be a time is not acted on. */
    @Test
    public void deleteAllWithNumberTooLargeForATimeIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", CipherUtils.encryptString("9999999999999999999"));

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
    }

    /** A delete-all without a payload is not encrypted, so it could come from anyone, and nothing is deleted. */
    @Test
    public void deleteAllWithoutPayloadIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", "");

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
    }

    /** An ignored delete-all tells the user, in the event log, to update xDrip on all phones. */
    @Test
    public void ignoredDeleteAllAsksTheUserToUpdate() {
        // :: Act
        receive("dat", "");

        // :: Verify
        assertThat(eventLogLinesAskingToUpdate()).isEqualTo(1);
    }

    /** A second ignored delete-all within the hour does not tell the user again. */
    @Test
    public void secondIgnoredDeleteAllWithinTheHourIsNotRepeated() {
        // :: Act
        receive("dat", "");
        receive("dat", "");

        // :: Verify
        assertThat(eventLogLinesAskingToUpdate()).isEqualTo(1);
    }

    /** A delete-all whose payload was encrypted with another key does not decrypt, so nothing is deleted. */
    @Test
    public void deleteAllWithPayloadFromAnotherKeyIsIgnored() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", encryptedWithAnotherKey("anything at all"));

        // :: Verify
        assertThat(Treatments.last()).isNotNull();
    }

    /** A delete-all that does not decrypt is dropped as a whole, so it is not mistaken for one from an older xDrip. */
    @Test
    public void deleteAllWithPayloadFromAnotherKeyDoesNotAskTheUserToUpdate() {
        // :: Act
        receive("dat", encryptedWithAnotherKey(Long.toString(JoH.tsl())));

        // :: Verify
        assertThat(eventLogLinesAskingToUpdate()).isEqualTo(0);
    }

    // ===== Clearing a calibration ====================================================================================

    /** A clear of one calibration, encrypted with the group key, clears it. */
    @Test
    public void encryptedClearOfOneCalibrationClearsIt() {
        // :: Setup
        createValidCalibration();

        // :: Act
        receive("clc", CipherUtils.encryptString(CALIBRATION_UUID));

        // :: Verify
        assertThat(Calibration.byuuid(CALIBRATION_UUID).slope_confidence).isEqualTo(0);
    }

    /** A clear without a payload names no calibration, so the last calibration is kept. */
    @Test
    public void clearCalibrationWithoutPayloadIsIgnored() {
        // :: Setup
        createValidCalibration();

        // :: Act
        receive("clc", "");

        // :: Verify
        assertThat(Calibration.byuuid(CALIBRATION_UUID).slope_confidence).isEqualTo(1);
    }

    // ===== Messages from the server ==================================================================================

    /** The server sends a cease without the group key, so a cease without a payload stops sync. */
    @Test
    public void ceaseWithoutPayloadStopsSync() {
        // :: Act
        receive("cease3", "");

        // :: Verify
        assertThat(GcmActivity.cease_all_activity).isTrue();
    }

    /** The server cannot encrypt with the group key, so a cease with a plain-text payload still stops sync. */
    @Test
    public void ceaseWithPlainTextPayloadStopsSync() {
        // :: Act
        receive("cease3", "server maintenance");

        // :: Verify
        assertThat(GcmActivity.cease_all_activity).isTrue();
    }

    /** A short plain-text cease also stops sync, as it did before payloads were checked. */
    @Test
    public void ceaseWithShortPlainTextPayloadStopsSync() {
        // :: Act
        receive("cease0", "abuse");

        // :: Verify
        assertThat(GcmActivity.cease_all_activity).isTrue();
    }

    // ===== Helpers ===================================================================================================

    /** Delivers one sync message on our own channel, from another device in the group. */
    private static void receive(String action, String payload) {
        final Map<String, String> map = new HashMap<>();
        map.put("message", "From test");
        map.put("xfrom", "another-device");
        map.put("yfrom", xdrip.getAppContext().getString(R.string.gcmtpc) + GcmActivity.myIdentity());
        map.put("datum", payload);
        map.put("action", action);

        final GcmListenerSvc service = new GcmListenerSvc();
        service.setInjectable();
        service.onMessageReceived(new RemoteMessage.Builder("internal").setData(map).build());
    }

    /** Starts a sensor and saves one valid calibration for it. */
    private static void createValidCalibration() {
        final Sensor sensor = new Sensor();
        sensor.started_at = JoH.tsl() - 3_600_000;
        sensor.uuid = "sensor-uuid";
        sensor.save();

        final Calibration calibration = new Calibration();
        calibration.sensor = sensor;
        calibration.timestamp = JoH.tsl();
        calibration.uuid = CALIBRATION_UUID;
        calibration.slope_confidence = 1;
        calibration.sensor_confidence = 1;
        calibration.slope = 1;
        calibration.save();
    }

    /** Counts the lines in the user's event log that ask to update xDrip after an ignored delete-all. */
    private static int eventLogLinesAskingToUpdate() {
        int count = 0;
        for (final UserError line : UserError.all()) {
            if (line.message.contains(IGNORED_DELETE_ALL_NOTICE)) count++;
        }
        return count;
    }

    private static void deleteSensorsAndCalibrations() {
        new Delete().from(Calibration.class).execute();
        new Delete().from(Sensor.class).execute();
    }

    /** Encrypts the text the way a sender does, but with a key that is not ours. */
    private static String encryptedWithAnotherKey(String text) {
        final byte[] otherKey = CipherUtils.getRandomKey();
        return Base64.encodeToString(CipherUtils.encryptBytes(text.getBytes(StandardCharsets.UTF_8), otherKey),
                Base64.NO_WRAP);
    }
}
