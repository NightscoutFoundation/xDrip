package com.eveningoutpost.dexdrip.models;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.g5model.BatteryInfoRxMessage;

import org.junit.After;
import org.junit.Test;

import java.util.List;

import static com.google.common.truth.Truth.assertThat;

public class TransmitterBatteryTest extends RobolectricTestWithConfig {

    private static final String TX_ID = "8ABC12";

    @After
    public void cleanup() {
        // Clean up to avoid interference between tests (rows otherwise persist
        // across test methods in the same ActiveAndroid-backed sqlite db)
        new Delete().from(TransmitterBattery.class).execute();
    }

    // Build a 10-byte rev2 battery packet: opcode 0x23, status,
    // voltage A + B as little-endian shorts, filler, temperature.
    static BatteryInfoRxMessage msg(final int status, final int va, final int vb, final int temperature) {
        final byte[] packet = new byte[]{
                0x23,
                (byte) status,
                (byte) (va & 0xff), (byte) ((va >> 8) & 0xff),
                (byte) (vb & 0xff), (byte) ((vb >> 8) & 0xff),
                0x10, 0x1D,
                (byte) temperature,
                0x4E};
        return new BatteryInfoRxMessage(packet);
    }

    @Test
    public void dedupeWithinTenMinutes() {
        final long now = 1_784_000_000_000L;
        TransmitterBattery.record(TX_ID, msg(0, 307, 289, 29), now);
        TransmitterBattery.record(TX_ID, msg(0, 306, 288, 29), now + 5 * 60_000L);

        assertThat(TransmitterBattery.latestForGraph(TX_ID, 0).size()).isEqualTo(1);
        assertThat(TransmitterBattery.last(TX_ID).voltage_a).isEqualTo(307);

        TransmitterBattery.record(TX_ID, msg(0, 306, 288, 29), now + 11 * 60_000L);
        assertThat(TransmitterBattery.latestForGraph(TX_ID, 0).size()).isEqualTo(2);
    }

    @Test
    public void zeroVoltageReadingsAreSkipped() {
        final long now = 1_784_000_000_000L;
        TransmitterBattery.record(TX_ID, msg(0, 307, 289, 29), now);
        TransmitterBattery.record(TX_ID, msg(0, 0, 0, 0), now + 11 * 60_000L);

        assertThat(TransmitterBattery.latestForGraph(TX_ID, 0).size()).isEqualTo(1);
        assertThat(TransmitterBattery.last(TX_ID).voltage_a).isEqualTo(307);
    }

    @Test
    public void dedupeHandlesOutOfOrderTimestamps() {
        final long now = 1_784_000_000_000L;
        TransmitterBattery.record(TX_ID, msg(0, 307, 289, 29), now);
        TransmitterBattery.record(TX_ID, msg(0, 306, 288, 29), now - 5 * 60_000L);

        assertThat(TransmitterBattery.latestForGraph(TX_ID, 0).size()).isEqualTo(1);

        TransmitterBattery.record(TX_ID, msg(0, 305, 287, 29), now - 20 * 60_000L);
        assertThat(TransmitterBattery.latestForGraph(TX_ID, 0).size()).isEqualTo(2);
    }

    @Test
    public void cleanupRemovesOnlyOldRecords() {
        final long now = JoH.tsl();
        TransmitterBattery.record(TX_ID, msg(0, 310, 293, 30), now - 800L * 86_400_000L);
        TransmitterBattery.record(TX_ID, msg(0, 309, 292, 30), now);

        TransmitterBattery.cleanup(730);

        final List<TransmitterBattery> remaining = TransmitterBattery.latestForGraph(TX_ID, 0);
        assertThat(remaining.size()).isEqualTo(1);
        assertThat(remaining.get(0).voltage_a).isEqualTo(309);
    }
}
