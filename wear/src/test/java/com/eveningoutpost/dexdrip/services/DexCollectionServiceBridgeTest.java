package com.eveningoutpost.dexdrip.services;

import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.ActiveBluetoothDevice;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.TransmitterData;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.android.controller.ServiceController;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static com.google.common.truth.Truth.assertThat;

/**
 * What the watch's {@link DexCollectionService} does with data from a bridge that is no longer supported, and that a
 * bridge which is still supported is not mistaken for it.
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
    }

    // ===== Bridge that is no longer supported ========================================================================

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

    // =================================================================================================================

    private static void stopSensorsLeftByOtherTests() {
        final List<Sensor> running = new Select().from(Sensor.class).where("stopped_at = 0").execute();
        for (final Sensor sensor : running) {
            sensor.stopped_at = JoH.tsl();
            sensor.save();
        }
    }
}
