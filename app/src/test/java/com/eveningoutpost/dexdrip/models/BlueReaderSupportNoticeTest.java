package com.eveningoutpost.dexdrip.models;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.services.DexCollectionService;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utilitymodels.NotificationChannels;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.util.UUID;

import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

/**
 * Tests for the message that asks someone who uses a blueReader to tell us, before support for it is removed. Packets
 * arrive through {@link DexCollectionService}, the way they do from a connected device.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
// JoH is instrumented so that ShadowSystemClock.advanceBy() reaches JoH.tsl(), which the weekly limit reads
@Config(instrumentedPackages = {"com.eveningoutpost.dexdrip.models.JoH"})
public class BlueReaderSupportNoticeTest extends RobolectricTestWithConfig {

    private static final String READING = "150000 3900";
    private static final String LATER_READING = "160000 3900";

    private ServiceController<DexCollectionService> service;

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application); // force re-bind to current Robolectric app
        cleanUp();
        NotificationChannels.setupAllChannels(); // as when the app starts
        startCalibratedSensor();
        service = Robolectric.buildService(DexCollectionService.class).create();
    }

    @After
    public void tearDown() {
        service.destroy();
        Inevitable.kill("foreground-status"); // ForegroundServiceStarter.start() schedules it on its own thread
        cleanUp();
    }

    private static void cleanUp() {
        JoH.clearRatelimit("bluereader-support-notice");
        Pref.removeItem("blueReader_turn_off");
        new Delete().from(Calibration.class).execute();
        BgReading.deleteALL();
        Sensor.deleteAll();
        new Delete().from(ActiveBluetoothDevice.class).execute();
        new Delete().from(TransmitterData.class).execute();
    }

    // ===== Who sees it ===============================================================================================

    /** A reading from a blueReader shows the message, and tapping it opens the place to answer. */
    @Test
    public void readingFromBlueReader_showsTheMessage() {
        // :: Setup
        connectedTo("blueReader");

        // :: Act
        receive(READING);

        // :: Verify
        Notification notice = notice();
        assertThat(notice).isNotNull();
        assertThat(notice.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
                .isEqualTo(xdrip.gs(R.string.bluereader_support_will_be_removed));
        Intent opens = shadowOf(notice.contentIntent).getSavedIntent();
        assertThat(opens.getAction()).isEqualTo(Intent.ACTION_VIEW);
        assertThat(opens.getDataString()).isEqualTo(
                "https://github.com/NightscoutFoundation/xDrip/discussions/new?category=general&title=I+still+use+a+blueReader");
        assertThat(notice.flags & Notification.FLAG_AUTO_CANCEL).isNotEqualTo(0); // gone once tapped
    }

    /** Someone who uses another bridge never sees it. */
    @Test
    public void readingFromAnotherBridge_showsNothing() {
        // :: Setup
        connectedTo("LimiTTer");

        // :: Act
        receive(READING);

        // :: Verify
        assertThat(TransmitterData.last().raw_data).isEqualTo(150000d); // the reading itself did arrive
        assertThat(notice()).isNull();
    }

    // ===== How often =================================================================================================

    /** Dismissed, it stays away for the rest of the week, however many readings arrive. */
    @Test
    public void dismissed_staysAwayForAWeek() {
        // :: Setup
        connectedTo("blueReader");
        receive(READING);
        assertThat(notice()).isNotNull();
        dismiss();
        ShadowSystemClock.advanceBy(Duration.ofDays(6));

        // :: Act
        receive(LATER_READING);

        // :: Verify
        assertThat(notice()).isNull();
    }

    /** Someone who still uses it a week later is asked again. */
    @Test
    public void stillInUseAfterAWeek_showsTheMessageAgain() {
        // :: Setup
        connectedTo("blueReader");
        receive(READING);
        dismiss();
        ShadowSystemClock.advanceBy(Duration.ofDays(8));

        // :: Act
        receive(LATER_READING);

        // :: Verify
        assertThat(notice()).isNotNull();
    }

    // ===== What stays the same =======================================================================================

    /** The message makes no sound and does not vibrate, so it cannot be mistaken for an alert. */
    @Test
    public void theMessageIsSilent() {
        // :: Setup
        connectedTo("blueReader");

        // :: Act
        receive(READING);

        // :: Verify
        Notification notice = notice();
        assertThat(notice.sound).isNull();
        assertThat(notice.vibrate).isNull();
        NotificationChannel channel = notificationManager().getNotificationChannel(notice.getChannelId());
        assertThat(channel.getSound()).isNull();
        assertThat(channel.shouldVibrate()).isFalse();
    }

    /** The reading that brings the message is stored like any other. */
    @Test
    public void theReadingIsStillStored() {
        // :: Setup
        connectedTo("blueReader");

        // :: Act
        receive(READING);

        // :: Verify
        assertThat(notice()).isNotNull();
        assertThat(BgReading.last(true).raw_data).isEqualTo(150d);
    }

    /** With Safety switch off on, a low battery still turns the blueReader off when the message is shown. */
    @Test
    public void lowBatteryStillTurnsTheBlueReaderOff() {
        // :: Setup
        connectedTo("blueReader");
        Pref.setBoolean("blueReader_turn_off", true);
        byte[] lowBattery = "150000 3300".getBytes();

        // :: Act
        byte[] reply = blueReader.decodeblueReaderPacket(lowBattery, lowBattery.length);

        // :: Verify
        assertThat(notice()).isNotNull();
        assertThat(new String(reply)).isEqualTo("k");
    }

    // ===== Internal Helpers ==========================================================================================

    private void receive(String packet) {
        service.get().setSerialDataToTransmitterRawData(packet.getBytes(), packet.length());
    }

    private static void connectedTo(String deviceName) {
        ActiveBluetoothDevice device = new ActiveBluetoothDevice();
        device.name = deviceName;
        device.address = "00:11:22:33:44:55";
        device.connected = true;
        device.save();
    }

    private static void startCalibratedSensor() {
        Sensor sensor = new Sensor();
        sensor.started_at = JoH.tsl() - 3 * Constants.HOUR_IN_MS;
        sensor.uuid = UUID.randomUUID().toString();
        sensor.save();
        for (int minutesAgo = 15; minutesAgo >= 5; minutesAgo -= 5) {
            addReading(sensor, minutesAgo);
        }
        Calibration.initialCalibration(150, 150, RuntimeEnvironment.application);
    }

    private static void addReading(Sensor sensor, int minutesAgo) {
        BgReading reading = new BgReading();
        reading.raw_data = 140;
        reading.age_adjusted_raw_value = 140;
        reading.calculated_value = 140;
        reading.timestamp = JoH.tsl() - minutesAgo * Constants.MINUTE_IN_MS;
        reading.sensor = sensor;
        reading.save();
    }

    private static Notification notice() {
        return shadowOf(notificationManager()).getNotification(Constants.BLUEREADER_SUPPORT_NOTIFICATION_ID);
    }

    private static void dismiss() {
        notificationManager().cancel(Constants.BLUEREADER_SUPPORT_NOTIFICATION_ID);
    }

    private static NotificationManager notificationManager() {
        return (NotificationManager) xdrip.getAppContext().getSystemService(Context.NOTIFICATION_SERVICE);
    }
}
