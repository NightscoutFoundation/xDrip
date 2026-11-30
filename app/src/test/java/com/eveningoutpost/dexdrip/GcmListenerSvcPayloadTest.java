package com.eveningoutpost.dexdrip;

import android.util.Base64;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Treatments;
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
 * payload is still accepted, because some actions are sent without one.
 * <p>
 * Messages are delivered the way xDrip Cloud delivers them: through an injectable service, with
 * the channel in {@code yfrom}.
 *
 * @author Asbjørn Aarrestad - 2026.11
 */
public class GcmListenerSvcPayloadTest extends RobolectricTestWithConfig {

    private static final String SHORT_UUID = "short-uuid";
    private static final String SIXTEEN_CHAR_UUID = "sixteen-char-id1";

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
    }

    /** Clears the store and the treatments, then caches "not a follower", so later tests never see one. */
    @After
    public void tearDown() {
        Treatments.delete_all();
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

    /** A delete-all sent without a payload still deletes the treatments, as the sender sends it that way. */
    @Test
    public void deleteAllWithoutPayloadDeletesTreatments() {
        // :: Setup
        Treatments.create(10, 1, JoH.tsl());

        // :: Act
        receive("dat", "");

        // :: Verify
        assertThat(Treatments.last()).isNull();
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

    /** Encrypts the text the way a sender does, but with a key that is not ours. */
    private static String encryptedWithAnotherKey(String text) {
        final byte[] otherKey = CipherUtils.getRandomKey();
        return Base64.encodeToString(CipherUtils.encryptBytes(text.getBytes(StandardCharsets.UTF_8), otherKey),
                Base64.NO_WRAP);
    }
}
