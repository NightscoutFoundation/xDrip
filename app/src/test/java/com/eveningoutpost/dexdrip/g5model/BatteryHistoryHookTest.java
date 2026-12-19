package com.eveningoutpost.dexdrip.g5model;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.TransmitterBattery;

import org.junit.After;
import org.junit.Test;

import static com.google.common.truth.Truth.assertThat;

public class BatteryHistoryHookTest extends RobolectricTestWithConfig {

    @After
    public void cleanup() {
        // Clean up to avoid interference with other tests (rows otherwise persist
        // across test classes in the same ActiveAndroid-backed sqlite db)
        new Delete().from(TransmitterBattery.class).execute();
    }

    @Test
    public void setStoredBatteryBytesRecordsHistory() {
        // 10-byte rev2 packet: opcode 0x23, status 0x00, va=307 (0x0133), vb=289 (0x0121)
        final byte[] packet = new byte[]{0x23, 0x00, 0x33, 0x01, 0x21, 0x01, 0x10, 0x1D, 0x05, 0x4E};

        final boolean result = Ob1G5StateMachine.setStoredBatteryBytes("8ABC12", packet);

        assertThat(result).isTrue();
        final TransmitterBattery last = TransmitterBattery.last("8ABC12");
        assertThat(last).isNotNull();
        assertThat(last.voltage_a).isEqualTo(307);
        assertThat(last.voltage_b).isEqualTo(289);
    }
}
