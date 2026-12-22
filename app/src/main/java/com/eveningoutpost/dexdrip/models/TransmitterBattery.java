package com.eveningoutpost.dexdrip.models;

import android.provider.BaseColumns;

import com.activeandroid.annotation.Column;
import com.activeandroid.annotation.Table;
import com.activeandroid.query.Delete;
import com.activeandroid.query.Select;
import com.eveningoutpost.dexdrip.g5model.BatteryInfoRxMessage;

import java.util.ArrayList;
import java.util.List;

// Time series of transmitter battery reads (G5/G6 OB1 collector),
// one row per ~12h battery query, used for the battery voltage graph
@Table(name = "TransmitterBattery", id = BaseColumns._ID)
public class TransmitterBattery extends PlusModel {

    private static final String TAG = "TransmitterBattery";
    private static final long DEDUPE_WINDOW_MS = 10 * 60_000L;
    private static final int RETENTION_DAYS = 730;
    private static boolean patched = false;

    static final String[] schema = {
            "CREATE TABLE TransmitterBattery (_id INTEGER PRIMARY KEY AUTOINCREMENT);",
            "ALTER TABLE TransmitterBattery ADD COLUMN timestamp INTEGER;",
            "ALTER TABLE TransmitterBattery ADD COLUMN transmitter_id TEXT;",
            "ALTER TABLE TransmitterBattery ADD COLUMN voltage_a INTEGER;",
            "ALTER TABLE TransmitterBattery ADD COLUMN voltage_b INTEGER;",
            "ALTER TABLE TransmitterBattery ADD COLUMN resistance INTEGER;",
            "ALTER TABLE TransmitterBattery ADD COLUMN runtime INTEGER;",
            "ALTER TABLE TransmitterBattery ADD COLUMN temperature INTEGER;",
            "ALTER TABLE TransmitterBattery ADD COLUMN status INTEGER;",
            "CREATE INDEX index_TransmitterBattery_timestamp on TransmitterBattery(timestamp);"};

    @Column(name = "timestamp")
    public long timestamp;

    @Column(name = "transmitter_id")
    public String transmitter_id;

    @Column(name = "voltage_a")
    public int voltage_a;

    @Column(name = "voltage_b")
    public int voltage_b;

    @Column(name = "resistance")
    public int resistance;

    @Column(name = "runtime")
    public int runtime;

    @Column(name = "temperature")
    public int temperature;

    @Column(name = "status")
    public int status;

    public static void record(final String txId, final BatteryInfoRxMessage msg) {
        record(txId, msg, JoH.tsl());
    }

    static void record(final String txId, final BatteryInfoRxMessage msg, final long timestamp) {
        if (txId == null || msg == null) return;
        if (msg.voltagea < 1 && msg.voltageb < 1) return; // skip transmitter-reset 0V readings
        try {
            final TransmitterBattery last = last(txId);
            if (last != null && Math.abs(timestamp - last.timestamp) < DEDUPE_WINDOW_MS) {
                return;
            }
            final TransmitterBattery tb = new TransmitterBattery();
            tb.timestamp = timestamp;
            tb.transmitter_id = txId;
            tb.voltage_a = msg.voltagea;
            tb.voltage_b = msg.voltageb;
            tb.resistance = msg.resist;
            tb.runtime = msg.runtime;
            tb.temperature = msg.temperature;
            tb.status = msg.status;
            tb.saveit();
            if (JoH.pratelimit("tx-battery-cleanup", 86400)) {
                cleanup(RETENTION_DAYS);
            }
        } catch (Exception e) {
            UserError.Log.e(TAG, "Exception in record: " + e);
        }
    }

    public static TransmitterBattery last(final String txId) {
        try {
            return new Select()
                    .from(TransmitterBattery.class)
                    .where("transmitter_id = ?", txId)
                    .orderBy("timestamp desc")
                    .executeSingle();
        } catch (Exception e) {
            fixup();
            return null;
        }
    }

    public static List<TransmitterBattery> latestForGraph(final String txId, final long startTime) {
        try {
            return new Select()
                    .from(TransmitterBattery.class)
                    .where("transmitter_id = ?", txId)
                    .where("timestamp >= " + Math.max(startTime, 0))
                    .orderBy("timestamp asc")
                    .limit(2000)
                    .execute();
        } catch (Exception e) {
            fixup();
            return new ArrayList<>();
        }
    }

    public static void cleanup(final int retentionDays) {
        try {
            new Delete()
                    .from(TransmitterBattery.class)
                    .where("timestamp < ?", JoH.tsl() - (retentionDays * 86_400_000L))
                    .execute();
        } catch (Exception e) {
            fixup();
        }
    }

    private static void fixup() {
        patched = fixUpTable(schema, patched);
    }

    private Long saveit() {
        fixup();
        return save();
    }
}
