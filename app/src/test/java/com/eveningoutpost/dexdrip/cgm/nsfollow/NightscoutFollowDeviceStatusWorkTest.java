package com.eveningoutpost.dexdrip.cgm.nsfollow;

import static com.eveningoutpost.dexdrip.Await.awaitAtMost;
import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.PumpStatus;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * Integration tests for device status fetching within {@link NightscoutFollow#work}.
 * Verifies that the devicestatus call is enqueued, rate-limited, and applies
 * battery and reservoir to {@link PumpStatus}.
 *
 * @author Asbjørn Aarrestad
 */
public class NightscoutFollowDeviceStatusWorkTest extends RobolectricTestWithConfig {

    private MockWebServer server;

    /** Paths of every request the dispatcher has served, in arrival order. */
    private final List<String> requestPaths = new CopyOnWriteArrayList<>();

    @Before
    public void setUpServer() throws Exception {
        super.setUp();
        server = new MockWebServer();
        server.start();
        Pref.setString("nsfollow_url", server.url("/").toString());
        // Reset PumpStatus to unset state
        PumpStatus.setBattery(-1);
        PumpStatus.setReservoir(-1);
        PumpStatus.setBolusIoB(-1);
        // Clear rate limiter so devicestatus fetch is not throttled
        JoH.clearRatelimit("nsfollow-devicestatus");
        // uploaderCharging is a static volatile Boolean that Robolectric does not reset between
        // tests. The charging tests wait for it to become non-null, so a value left over from a
        // sibling test would satisfy that wait instantly and hand a stale value to the assertion.
        NightscoutFollowService.clearUploaderStatus();
    }

    /**
     * Configure the server with a path-aware dispatcher so that concurrent requests
     * receive the correct responses regardless of arrival order. Every path served is
     * recorded in {@link #requestPaths}, which unlike {@code takeRequest()} does not
     * consume the request and can therefore be polled while waiting.
     *
     * @param deviceStatusBody JSON body to return for {@code /devicestatus} requests
     */
    private void usePathDispatcher(final String deviceStatusBody) {
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                requestPaths.add(String.valueOf(request.getPath()));
                if (request.getPath() != null && request.getPath().contains("devicestatus")) {
                    return new MockResponse().setBody(deviceStatusBody);
                }
                return new MockResponse().setBody("[]");
            }
        });
    }

    @After
    public void tearDownServer() throws Exception {
        server.shutdown();
        NightscoutFollow.resetInstance();
    }

    // ===== Rate limiting =========================================================================

    @Test
    public void work_sendsDeviceStatusRequest_whenNotRateLimited() {
        // :: Setup
        usePathDispatcher("[{\"uploaderBattery\":77,\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> requestPaths.toString().contains("devicestatus"));

        // :: Verify — a devicestatus request was among those sent. Waiting on the same
        // condition is not vacuous: if it never arrives the wait expires and this fails.
        assertThat(requestPaths.toString()).contains("devicestatus");
    }

    @Test
    public void work_doesNotSendDeviceStatusRequest_whenRateLimited() throws Exception {
        // :: Setup — trigger the rate limiter
        JoH.ratelimit("nsfollow-devicestatus", 5 * 60);  // sets the latch

        server.enqueue(new MockResponse().setBody("[]"));   // entries
        server.enqueue(new MockResponse().setBody("[]"));   // treatments

        // :: Act
        NightscoutFollow.work(false);
        // Anchor on the entries request, which is always sent, before counting. Without this
        // the count can be 0, the loop below never runs, and the test passes vacuously.
        awaitAtMost(() -> server.getRequestCount() > 0);

        // :: Verify — devicestatus request was NOT made (only entries/treatments hit the server)
        int requestCount = server.getRequestCount();
        assertThat(requestCount).isAtLeast(1);
        for (int i = 0; i < requestCount; i++) {
            final RecordedRequest r = server.takeRequest(1, TimeUnit.SECONDS);
            assertThat(r).isNotNull();
            assertThat(r.getPath()).doesNotContain("devicestatus");
        }
    }

    // ===== PumpStatus population =================================================================

    @Test
    public void work_appliesBatteryToPumpStatus_whenDeviceStatusReturned() throws Exception {
        // :: Setup — use path dispatcher so concurrent requests get correct responses
        usePathDispatcher("[{\"uploaderBattery\":88,\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> PumpStatus.getBattery() == 88.0);

        // :: Verify
        assertThat(PumpStatus.getBattery()).isWithin(0.001).of(88.0);
    }

    @Test
    public void work_appliesReservoirToPumpStatus_whenDeviceStatusReturned() throws Exception {
        // :: Setup — use path dispatcher so concurrent requests get correct responses
        usePathDispatcher("[{\"pump\":{\"reservoir\":14.5},\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> PumpStatus.getReservoirString().contains("14.5"));

        // :: Verify
        assertThat(PumpStatus.getReservoirString()).contains("14.5");
    }

    @Test
    public void work_appliesBolusIobToPumpStatus_whenDeviceStatusReturned() throws Exception {
        // :: Setup
        usePathDispatcher("[{\"pump\":{\"iob\":{\"bolusiob\":1.25}},\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> Math.abs(PumpStatus.getBolusIoB() - 1.25) < 0.001);

        // :: Verify
        assertThat(PumpStatus.getBolusIoB()).isWithin(0.001).of(1.25);
    }

    @Test
    public void work_appliesIobFallbackToPumpStatus_whenBolusiobAbsent() throws Exception {
        // :: Setup
        usePathDispatcher("[{\"pump\":{\"iob\":{\"iob\":0.0}},\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> PumpStatus.getBolusIoB() == 0.0);

        // :: Verify — 0.0 must not be treated as missing
        assertThat(PumpStatus.getBolusIoB()).isWithin(0.001).of(0.0);
    }

    @Test
    public void work_appliesBatteryFromNestedUploaderField() throws Exception {
        // :: Setup — modern REST format with nested uploader.battery
        usePathDispatcher("[{\"uploader\":{\"battery\":65},\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> PumpStatus.getBattery() == 65.0);

        // :: Verify
        assertThat(PumpStatus.getBattery()).isWithin(0.001).of(65.0);
    }

    @Test
    public void work_routesChargingFalse_toService() throws Exception {
        // :: Setup — AAPS-style payload matching actual NS response shape
        usePathDispatcher("[{\"uploaderBattery\":33,\"isCharging\":false,"
                + "\"pump\":{\"battery\":{},\"reservoir\":75},\"uploader\":{},"
                + "\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> NightscoutFollowService.uploaderCharging != null);

        // :: Verify — false is non-null, charging row will show "No"
        assertThat(NightscoutFollowService.uploaderCharging).isFalse();
    }

    @Test
    public void work_routesChargingTrue_toService() throws Exception {
        // :: Setup
        usePathDispatcher("[{\"uploaderBattery\":80,\"isCharging\":true,\"date\":1700000000000}]");

        // :: Act
        NightscoutFollow.work(false);
        awaitAtMost(() -> NightscoutFollowService.uploaderCharging != null);

        // :: Verify
        assertThat(NightscoutFollowService.uploaderCharging).isTrue();
    }
}
