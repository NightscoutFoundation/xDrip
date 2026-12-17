package com.eveningoutpost.dexdrip;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.g5model.DexTimeKeeper;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.TransmitterBattery;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.ActivityWithMenu;

import java.util.ArrayList;
import java.util.List;

import lecho.lib.hellocharts.model.Axis;
import lecho.lib.hellocharts.model.AxisValue;
import lecho.lib.hellocharts.model.Line;
import lecho.lib.hellocharts.model.LineChartData;
import lecho.lib.hellocharts.model.PointValue;
import lecho.lib.hellocharts.model.Viewport;
import lecho.lib.hellocharts.util.ChartUtils;
import lecho.lib.hellocharts.view.LineChartView;

import static com.eveningoutpost.dexdrip.xdrip.gs;

// Shows the recorded transmitter battery voltages (A/B) over the life
// of the current transmitter battery, fed by TransmitterBattery records
public class TransmitterBatteryGraph extends ActivityWithMenu {

    private static final int COLOR_VOLTAGE_A = ChartUtils.COLOR_BLUE;
    private static final int COLOR_VOLTAGE_B = ChartUtils.COLOR_ORANGE;
    private static final int POINT_MARKER_THRESHOLD = 30;
    private static final int VOLTAGE_LABELS = 12;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tx_battery_graph);
        JoH.fixActionBar(this);
        ((TextView) findViewById(R.id.txBatteryLegendA)).setTextColor(COLOR_VOLTAGE_A);
        ((TextView) findViewById(R.id.txBatteryLegendB)).setTextColor(COLOR_VOLTAGE_B);
    }

    @Override
    public String getMenuName() {
        return getString(R.string.tx_battery_history);
    }

    @Override
    protected void onResume() {
        super.onResume();
        setupChart();
    }

    private void setupChart() {
        final String txId = Pref.getString("dex_txid", "NULL");
        final long windowStart = resolveWindowStart(txId);
        final List<TransmitterBattery> records = TransmitterBattery.latestForGraph(txId, windowStart);

        final TextView header = (TextView) findViewById(R.id.txBatteryGraphHeader);
        final int days = DexTimeKeeper.getTransmitterAgeInDays(txId);
        header.setText(txId + (days >= 0 ? "  " + getString(R.string.tx_battery_day_prefix) + " " + days : ""));

        final LineChartView chart = (LineChartView) findViewById(R.id.txBatteryChart);
        final TextView empty = (TextView) findViewById(R.id.txBatteryGraphEmpty);

        if (records.size() < 2) {
            chart.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        chart.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);

        final List<Line> lines = buildLines(records, windowStart);
        final long origin = windowStart > 0 ? windowStart : records.get(0).timestamp;
        final float maxDays = (JoH.tsl() - origin) / 86_400_000f;
        final int firstDay = (int) ((records.get(0).timestamp - origin) / 86_400_000L);

        int minVoltage = Integer.MAX_VALUE;
        int maxVoltage = Integer.MIN_VALUE;
        for (TransmitterBattery record : records) {
            minVoltage = Math.min(minVoltage, Math.min(record.voltage_a, record.voltage_b));
            maxVoltage = Math.max(maxVoltage, Math.max(record.voltage_a, record.voltage_b));
        }
        final int step = voltageStep(maxVoltage - minVoltage);
        final int bottom = Math.floorDiv(minVoltage, step) * step;
        final int top = Math.max(bottom + step, -Math.floorDiv(-maxVoltage, step) * step);

        final LineChartData data = new LineChartData(lines);
        data.setAxisXBottom(buildDayAxis(firstDay, maxDays));
        data.setAxisYLeft(buildVoltageAxis(bottom, top, step));
        chart.setViewportCalculationEnabled(true);
        chart.setLineChartData(data);

        // start the x axis at the whole day of the first reading, so the left
        // edge always has a label, and extend it to now, so the right edge is
        // always today; the y axis goes half a step beyond the outer labels,
        // so they are not clipped
        final Viewport viewport = new Viewport(chart.getMaximumViewport());
        viewport.left = firstDay;
        viewport.right = Math.max(viewport.right, maxDays);
        viewport.bottom = bottom - step / 2f;
        viewport.top = top + step / 2f;
        chart.setViewportCalculationEnabled(false);
        chart.setMaximumViewport(viewport);
        chart.setCurrentViewport(viewport);
    }

    // Window = start of the current transmitter battery life as anchored by
    // DexTimeKeeper (re-anchored on battery swaps of modified transmitters), 0 = show all
    static long resolveWindowStart(final String txId) {
        final long start = DexTimeKeeper.getTxStartTimestamp(txId);
        return start > 0 ? start : 0;
    }

    // returns [voltage A line, voltage B line], x in days since origin
    static List<Line> buildLines(final List<TransmitterBattery> records, final long windowStart) {
        final List<PointValue> valuesA = new ArrayList<>();
        final List<PointValue> valuesB = new ArrayList<>();
        final long origin = windowStart > 0 ? windowStart
                : (records.isEmpty() ? 0 : records.get(0).timestamp);
        for (TransmitterBattery record : records) {
            final float x = (record.timestamp - origin) / 86_400_000f;
            valuesA.add(new PointValue(x, record.voltage_a));
            valuesB.add(new PointValue(x, record.voltage_b));
        }
        final boolean markers = records.size() < POINT_MARKER_THRESHOLD;
        final List<Line> lines = new ArrayList<>();
        lines.add(styleLine(new Line(valuesA), COLOR_VOLTAGE_A, markers));
        lines.add(styleLine(new Line(valuesB), COLOR_VOLTAGE_B, markers));
        return lines;
    }

    private static Line styleLine(final Line line, final int color, final boolean markers) {
        line.setColor(color);
        line.setHasLines(true);
        line.setHasPoints(markers);
        line.setPointRadius(3);
        line.setHasLabels(false);
        return line;
    }

    // integer day tick marks from the first day, at most ~9 labels, the last one is today
    static Axis buildDayAxis(final int firstDay, final float maxDays) {
        final int today = Math.max(firstDay, (int) maxDays);
        final int step = Math.max(1, Math.round((maxDays - firstDay) / 8f));
        final List<AxisValue> axisValues = new ArrayList<>();
        for (int day = firstDay; today - day >= step / 2f; day += step) {
            axisValues.add(dayLabel(day));
        }
        axisValues.add(dayLabel(today));
        final Axis axis = new Axis(axisValues);
        axis.setName(gs(R.string.tx_battery_axis_day));
        return axis;
    }

    private static AxisValue dayLabel(final int day) {
        return new AxisValue(day).setLabel(day + gs(R.string.tx_battery_day_suffix));
    }

    // whole-number voltage labels, same units as the Dex Status page
    static Axis buildVoltageAxis(final int bottom, final int top, final int step) {
        final List<AxisValue> axisValues = new ArrayList<>();
        for (int voltage = bottom; voltage <= top; voltage += step) {
            axisValues.add(new AxisValue(voltage).setLabel(String.valueOf(voltage)));
        }
        return new Axis(axisValues).setHasLines(true).setMaxLabelChars(5);
    }

    // smallest of 1, 2, 5, 10, 20, 50 ... giving at most ~12 labels
    static int voltageStep(final int range) {
        int magnitude = 1;
        while (true) {
            for (int factor : new int[]{1, 2, 5}) {
                final int step = factor * magnitude;
                if (step * VOLTAGE_LABELS >= range) return step;
            }
            magnitude *= 10;
        }
    }
}
