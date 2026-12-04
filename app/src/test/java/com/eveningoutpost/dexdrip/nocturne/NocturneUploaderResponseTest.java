package com.eveningoutpost.dexdrip.nocturne;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.BloodTest;
import com.eveningoutpost.dexdrip.models.Treatments;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.nightscoutfoundation.nocturne.ApiClient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import static com.google.common.truth.Truth.assertThat;

/**
 * Drives the real upload calls against a mock Nocturne server to pin how
 * {@link NocturneUploader} treats the server's responses. The server adds
 * fields over time (e.g. {@code legacyApiId}); a 2xx must count as success
 * however the response body looks, or the queue re-sends readings the server
 * already stored.
 */
public class NocturneUploaderResponseTest extends RobolectricTestWithConfig {

    // Response captured from a device log (2026-12-01): legacyApiId was unknown
    // to SDK 0.2.4, whose strict model validation threw on it.
    private static final String SGV_WITH_LEGACY_API_ID = "{"
            + "\"id\":\"0193b2c4-5f6e-7a8b-9c0d-1e2f3a4b5c6d\","
            + "\"timestamp\":\"2026-12-01T08:15:00+00:00\","
            + "\"mills\":1796112900000,"
            + "\"utcOffset\":600,"
            + "\"device\":\"xDrip-DexcomG7\","
            + "\"app\":\"xDrip+\","
            + "\"dataSource\":\"DexcomG7\","
            + "\"patientDeviceId\":null,"
            + "\"syncIdentifier\":null,"
            + "\"legacyApiId\":\"01a23315688a7bb09f616b6e\","
            + "\"mgdl\":178,"
            + "\"direction\":\"Flat\","
            + "\"trendRate\":0.1,"
            + "\"delta\":0.5"
            + "}";

    // A field no SDK version knows, standing in for the next server addition.
    private static final String FUTURE_FIELD = "\"someFieldAddedLater\":{\"nested\":[1,2,3]}";

    private MockWebServer server;
    private NocturneUploader uploader;

    @Before
    public void setUpServer() throws Exception {
        server = new MockWebServer();
        server.start();
        final String basePath = server.url("/").toString().replaceAll("/$", "");
        uploader = new NocturneUploader(new ApiClient(new OkHttpClient()).setBasePath(basePath));
    }

    @After
    public void tearDownServer() throws Exception {
        server.shutdown();
    }

    private void respond(final int code, final String body) {
        server.enqueue(new MockResponse()
                .setResponseCode(code)
                .addHeader("Content-Type", "application/json")
                .setBody(body));
    }

    private static BgReading reading() {
        final BgReading reading = new BgReading();
        reading.timestamp = 1796112900000L;
        reading.calculated_value = 178;
        return reading;
    }

    @Test
    public void uploadSgv_responseWithLegacyApiId_succeeds() throws Exception {
        respond(201, "[" + SGV_WITH_LEGACY_API_ID + "]");

        assertThat(uploader.uploadSgv(Collections.singletonList(reading()))).isTrue();

        final RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/api/v4/glucose/sensor/bulk");
        final String body = request.getBody().readUtf8();
        assertThat(body).contains("\"mgdl\":178");
        assertThat(body).doesNotContain("unknownProperties");
    }

    @Test
    public void uploadSgv_responseWithUnknownFieldAndEnumValue_succeeds() {
        respond(201, "[" + SGV_WITH_LEGACY_API_ID
                .replace("\"Flat\"", "\"SomeFutureDirection\"")
                .replace("}", "," + FUTURE_FIELD + "}") + "]");

        assertThat(uploader.uploadSgv(Collections.singletonList(reading()))).isTrue();
    }

    @Test
    public void uploadSgv_unparseableSuccessBody_stillSucceeds() {
        // The server stored the readings; re-sending them would only duplicate.
        respond(201, "{\"not\":\"the documented array\"}");

        assertThat(uploader.uploadSgv(Collections.singletonList(reading()))).isTrue();
    }

    @Test
    public void uploadSgv_serverError_fails() {
        respond(500, "{\"error\":\"boom\"}");

        assertThat(uploader.uploadSgv(Collections.singletonList(reading()))).isFalse();
    }

    @Test
    public void uploadCalibrations_responseWithUnknownField_succeeds() {
        respond(201, "{\"id\":\"c1\",\"slope\":1.0," + FUTURE_FIELD + "}");
        final com.eveningoutpost.dexdrip.models.Calibration cal = new com.eveningoutpost.dexdrip.models.Calibration();
        cal.timestamp = 1796112900000L;
        cal.slope = 1.0;

        assertThat(uploader.uploadCalibrations(Collections.singletonList(cal))).isTrue();
    }

    @Test
    public void uploadBloodTests_responseWithUnknownField_succeeds() {
        respond(201, "{\"id\":\"m1\",\"mgdl\":120," + FUTURE_FIELD + "}");
        final BloodTest bt = new BloodTest();
        bt.timestamp = 1796112900000L;
        bt.mgdl = 120;
        bt.source = "Contour";

        assertThat(uploader.uploadBloodTests(Collections.singletonList(bt))).isTrue();
    }

    @Test
    public void uploadTreatments_carbsResponseWithUnknownField_succeeds() throws Exception {
        respond(201, "{\"id\":\"k1\",\"carbs\":30," + FUTURE_FIELD + "}");
        final Treatments t = new Treatments();
        t.timestamp = 1796112900000L;
        t.eventType = "<none>";
        t.carbs = 30;
        t.uuid = "uuid-carbs";

        assertThat(uploader.uploadTreatments(Collections.singletonList(t))).isTrue();
        assertThat(server.takeRequest().getPath()).isEqualTo("/api/v4/nutrition/carbs");
    }

    @Test
    public void uploadTreatments_noteResponseWithUnknownField_succeeds() {
        respond(201, "{\"id\":\"n1\",\"text\":\"hi\"," + FUTURE_FIELD + "}");
        final Treatments t = new Treatments();
        t.timestamp = 1796112900000L;
        t.eventType = "<none>";
        t.notes = "hi";
        t.uuid = "uuid-note";

        assertThat(uploader.uploadTreatments(Collections.singletonList(t))).isTrue();
    }

    private static final String BASAL_DELETE_PATH = "/api/v4/insulin/basal-injections/by-sync-id";

    /**
     * Serves deletes by sync identifier from an in-memory set of stored basal
     * injections: 204 removes a stored one, 404 for anything else. Every other
     * resource reports 404, as it would for a basal-only treatment.
     */
    private List<String> serveBasalDeletes(final Set<String> storedBasalSyncIds, final int basalErrorCode) {
        final List<String> requests = Collections.synchronizedList(new ArrayList<>());
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(final RecordedRequest request) {
                requests.add(request.getMethod() + " " + request.getPath());
                final HttpUrl url = request.getRequestUrl();
                if ("DELETE".equals(request.getMethod()) && url != null
                        && BASAL_DELETE_PATH.equals(url.encodedPath())) {
                    if (basalErrorCode != 0) {
                        return new MockResponse().setResponseCode(basalErrorCode);
                    }
                    final String syncId = url.queryParameter("syncIdentifier");
                    if (syncId != null && storedBasalSyncIds.remove(syncId)) {
                        return new MockResponse().setResponseCode(204);
                    }
                }
                return new MockResponse().setResponseCode(404);
            }
        });
        return requests;
    }

    @Test
    public void deleteTreatments_basalInjection_reachesBasalDeleteEndpoint() {
        final Set<String> stored = new HashSet<>(Collections.singletonList("uuid-basal"));
        final List<String> requests = serveBasalDeletes(stored, 0);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-basal"))).isTrue();

        assertThat(requests).contains("DELETE " + BASAL_DELETE_PATH + "?dataSource=xdrip&syncIdentifier=uuid-basal");
        assertThat(stored).isEmpty();
    }

    @Test
    public void deleteTreatments_severalBasalInjections_deletesEverySuffixedSyncId() {
        // A treatment with several long-acting doses uploads them as uuid, uuid-2,
        // uuid-3 (see suffixedSyncId); the server matches sync ids exactly.
        final Set<String> stored = new HashSet<>(Arrays.asList("uuid-multi", "uuid-multi-2", "uuid-multi-3"));
        serveBasalDeletes(stored, 0);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-multi"))).isTrue();

        assertThat(stored).isEmpty();
    }

    @Test
    public void deleteTreatments_basalAlreadyGone_succeeds() {
        final List<String> requests = serveBasalDeletes(new HashSet<>(), 0);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-gone"))).isTrue();

        assertThat(requests).contains("DELETE " + BASAL_DELETE_PATH + "?dataSource=xdrip&syncIdentifier=uuid-gone");
    }

    @Test
    public void deleteTreatments_basalServerError_failsForRetry() {
        serveBasalDeletes(new HashSet<>(), 500);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-err"))).isFalse();
    }

    private static final String BOLUS_DELETE_PATH = "/api/v4/insulin/boluses/by-sync-id";

    private static String record(final String path, final String syncId) {
        return path + " " + syncId;
    }

    /**
     * Serves deletes by sync identifier from an in-memory set of stored
     * {@link #record}s: 204 removes a stored one, 404 for anything else. A
     * record in {@code failOnce} answers 500 the first time it is deleted.
     * With {@code applyBeforeFailing} the server deletes it anyway, as when
     * only the response is lost on the way back.
     */
    private List<String> serveDeletes(final Set<String> stored, final Set<String> failOnce,
                                      final boolean applyBeforeFailing) {
        final List<String> requests = Collections.synchronizedList(new ArrayList<>());
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(final RecordedRequest request) {
                requests.add(request.getMethod() + " " + request.getPath());
                final HttpUrl url = request.getRequestUrl();
                if (!"DELETE".equals(request.getMethod()) || url == null) {
                    return new MockResponse().setResponseCode(404);
                }
                final String key = record(url.encodedPath(), url.queryParameter("syncIdentifier"));
                if (failOnce.remove(key)) {
                    if (applyBeforeFailing) stored.remove(key);
                    return new MockResponse().setResponseCode(500);
                }
                return new MockResponse().setResponseCode(stored.remove(key) ? 204 : 404);
            }
        });
        return requests;
    }

    /** A fresh uploader on the same server, as the next queue run would build. */
    private NocturneUploader nextRun() {
        final String basePath = server.url("/").toString().replaceAll("/$", "");
        return new NocturneUploader(new ApiClient(new OkHttpClient()).setBasePath(basePath));
    }

    @Test
    public void deleteTreatments_severalBoluses_deletesEverySuffixedSyncId() {
        // A treatment with several rapid-acting doses uploads them as uuid,
        // uuid-2, uuid-3 (see suffixedSyncId), just like basal injections.
        final Set<String> stored = new HashSet<>(Arrays.asList(
                record(BOLUS_DELETE_PATH, "uuid-bolus"),
                record(BOLUS_DELETE_PATH, "uuid-bolus-2"),
                record(BOLUS_DELETE_PATH, "uuid-bolus-3")));
        serveDeletes(stored, new HashSet<>(), false);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-bolus"))).isTrue();

        assertThat(stored).isEmpty();
    }

    @Test
    public void deleteTreatments_basalDeleteFailsPartway_retryDeletesTheRest() {
        final Set<String> stored = new HashSet<>(Arrays.asList(
                record(BASAL_DELETE_PATH, "uuid-part"),
                record(BASAL_DELETE_PATH, "uuid-part-2"),
                record(BASAL_DELETE_PATH, "uuid-part-3")));
        serveDeletes(stored, new HashSet<>(Collections.singletonList(record(BASAL_DELETE_PATH, "uuid-part-2"))), false);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-part"))).isFalse();
        assertThat(stored).containsExactly(
                record(BASAL_DELETE_PATH, "uuid-part-2"),
                record(BASAL_DELETE_PATH, "uuid-part-3"));

        // The bare uuid is gone by now, so a retry that starts there sees 404.
        assertThat(nextRun().deleteTreatments(Collections.singletonList("uuid-part"))).isTrue();
        assertThat(stored).isEmpty();
    }

    @Test
    public void deleteTreatments_basalDeleteAppliedButResponseLost_retryDeletesTheRest() {
        final Set<String> stored = new HashSet<>(Arrays.asList(
                record(BASAL_DELETE_PATH, "uuid-lost"),
                record(BASAL_DELETE_PATH, "uuid-lost-2"),
                record(BASAL_DELETE_PATH, "uuid-lost-3")));
        serveDeletes(stored, new HashSet<>(Collections.singletonList(record(BASAL_DELETE_PATH, "uuid-lost-2"))), true);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-lost"))).isFalse();
        assertThat(stored).containsExactly(record(BASAL_DELETE_PATH, "uuid-lost-3"));

        assertThat(nextRun().deleteTreatments(Collections.singletonList("uuid-lost"))).isTrue();
        assertThat(stored).isEmpty();
    }

    @Test
    public void deleteTreatments_bolusDeleteFailsPartway_retryDeletesTheRest() {
        final Set<String> stored = new HashSet<>(Arrays.asList(
                record(BOLUS_DELETE_PATH, "uuid-bpart"),
                record(BOLUS_DELETE_PATH, "uuid-bpart-2"),
                record(BOLUS_DELETE_PATH, "uuid-bpart-3")));
        serveDeletes(stored, new HashSet<>(Collections.singletonList(record(BOLUS_DELETE_PATH, "uuid-bpart-3"))), false);

        assertThat(uploader.deleteTreatments(Collections.singletonList("uuid-bpart"))).isFalse();
        assertThat(nextRun().deleteTreatments(Collections.singletonList("uuid-bpart"))).isTrue();

        assertThat(stored).isEmpty();
    }

    @Test
    public void deleteTreatments_afterARecoveredRetry_nextDeleteStartsAtTheBareUuid() {
        final Set<String> stored = new HashSet<>(Arrays.asList(
                record(BASAL_DELETE_PATH, "uuid-again"),
                record(BASAL_DELETE_PATH, "uuid-again-2")));
        final List<String> requests = serveDeletes(stored,
                new HashSet<>(Collections.singletonList(record(BASAL_DELETE_PATH, "uuid-again-2"))), false);
        uploader.deleteTreatments(Collections.singletonList("uuid-again"));
        nextRun().deleteTreatments(Collections.singletonList("uuid-again"));
        assertThat(stored).isEmpty();

        // The resume point is cleared once the series is done, so the queue
        // re-sending the same delete (e.g. after another stream failed) probes
        // from the start again instead of from a stale index.
        requests.clear();
        assertThat(nextRun().deleteTreatments(Collections.singletonList("uuid-again"))).isTrue();
        assertThat(requests).contains("DELETE " + BASAL_DELETE_PATH + "?dataSource=xdrip&syncIdentifier=uuid-again");
    }
}
