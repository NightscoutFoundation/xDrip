package com.eveningoutpost.dexdrip.services;

import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.ActiveBluetoothDevice;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.TransmitterData;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.StatusItem;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import static com.google.common.truth.Truth.assertThat;
import static com.google.common.truth.Truth.assertWithMessage;

/**
 * What the user sees from {@link DexCollectionService} for a bridge that is no longer supported, and that the bridges
 * which are still supported are not mistaken for it.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class DexCollectionServiceBridgeTest extends RobolectricTestWithConfig {

    /** A reading as a text bridge sends it: raw value, sensor battery, bridge battery in percent, sensor age. */
    private static final byte[] READING = "150000 4300 65 1440".getBytes(StandardCharsets.US_ASCII);

    private ServiceController<DexCollectionService> service;

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application); // force re-bind to current Robolectric app
        new Delete().from(TransmitterData.class).execute();
        new Delete().from(ActiveBluetoothDevice.class).execute();
        stopSensorsLeftByOtherTests();
        DexCollectionType.setDexCollectionType(DexCollectionType.LimiTTer);
        service = Robolectric.buildService(DexCollectionService.class).create();
    }

    /** Stops the service and removes what the test stored, so it cannot reach into the next test. */
    @After
    public void tearDown() {
        service.destroy();
        new Delete().from(TransmitterData.class).execute();
        new Delete().from(ActiveBluetoothDevice.class).execute();
        Pref.removeItem("bridge_battery");
        Pref.removeItem("nfc_sensor_age");
        Pref.removeItem("dex_collection_method");
        Inevitable.kill("foreground-status"); // ForegroundServiceStarter.start() schedules it on its own thread
    }

    // ===== Bridge that is no longer supported ========================================================================

    /** The status page says that the device is no longer supported. */
    @Test
    public void statusPageSaysBlueReaderIsNoLongerSupported() {
        // :: Setup
        ActiveBluetoothDevice.setDevice("blueReader", "00:11:22:33:44:55");

        // :: Act
        final List<StatusItem> rows = discontinuedRows();

        // :: Verify
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).name).isEqualTo("blueReader Discontinued");
        assertThat(rows.get(0).value).contains("no longer supported");
        assertThat(rows.get(0).highlight).isEqualTo(StatusItem.Highlight.CRITICAL);
    }

    /** What the device sends is not stored as a reading. */
    @Test
    public void readingFromBlueReaderIsNotStored() {
        // :: Setup
        ActiveBluetoothDevice.setDevice("blueReader", "00:11:22:33:44:55");

        // :: Act
        service.get().setSerialDataToTransmitterRawData(READING, READING.length);

        // :: Verify
        assertThat(TransmitterData.last()).isNull();
    }

    /** The stored battery level from before the update is cleared, because it is not updated any more. */
    @Test
    public void oldBatteryLevelIsClearedWhenBlueReaderSendsData() {
        // :: Setup
        ActiveBluetoothDevice.setDevice("blueReader", "00:11:22:33:44:55");
        Pref.setInt("bridge_battery", 80);

        // :: Act
        service.get().setSerialDataToTransmitterRawData(READING, READING.length);

        // :: Verify
        assertThat(Pref.getInt("bridge_battery", -1)).isEqualTo(0);
    }

    // ===== Bridges that are still supported ==========================================================================

    /** A reading from a text bridge is still stored, and its battery level is still kept. */
    @Test
    public void readingFromTextBridgeIsStored() {
        // :: Setup
        ActiveBluetoothDevice.setDevice("LimiTTer", "00:11:22:33:44:55");

        // :: Act
        service.get().setSerialDataToTransmitterRawData(READING, READING.length);

        // :: Verify
        assertThat(TransmitterData.last()).isNotNull();
        assertThat(TransmitterData.last().raw_data).isEqualTo(150000.0);
        assertThat(Pref.getInt("bridge_battery", -1)).isEqualTo(65);
    }

    /** The bridges that are still supported do not get the message. */
    @Test
    public void supportedBridgesAreNotReportedAsUnsupported() {
        for (final String name : new String[]{"LimiTTer", "BLU12345", "miaomiao", "Tomato", "Atom", "xBridge", null}) {
            // :: Setup
            ActiveBluetoothDevice.setDevice(name, "00:11:22:33:44:55");

            // :: Act
            final List<StatusItem> rows = discontinuedRows();

            // :: Verify
            assertWithMessage("device name " + name).that(rows).isEmpty();
        }
    }

    /** With no device chosen there is nothing to report. */
    @Test
    public void noDeviceIsNotReportedAsUnsupported() {
        // :: Setup
        // no device: setUp has cleared the table

        // :: Act
        final List<StatusItem> rows = discontinuedRows();

        // :: Verify
        assertThat(rows).isEmpty();
    }

    // =================================================================================================================

    private static List<StatusItem> discontinuedRows() {
        return DexCollectionService.megaStatus().stream()
                .filter(row -> row.name != null && row.name.contains("Discontinued"))
                .collect(Collectors.toList());
    }

    private static void stopSensorsLeftByOtherTests() {
        final List<Sensor> running = new Select().from(Sensor.class).where("stopped_at = 0").execute();
        for (final Sensor sensor : running) {
            sensor.stopped_at = JoH.tsl();
            sensor.save();
        }
    }
}
