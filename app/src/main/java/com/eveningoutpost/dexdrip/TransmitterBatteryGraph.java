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

        final LineChartData data = new LineChartData(lines);
        data.setAxisXBottom(buildDayAxis(maxDays));
        data.setAxisYLeft(new Axis().setHasLines(true).setMaxLabelChars(5));
        chart.setViewportCalculationEnabled(true);
        chart.setLineChartData(data);

        // extend the x axis to now, so the right edge is always today
        final Viewport viewport = new Viewport(chart.getMaximumViewport());
        viewport.right = Math.max(viewport.right, maxDays);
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

    // integer day tick marks, at most ~9 labels, the last one is today
    static Axis buildDayAxis(final float maxDays) {
        final int today = (int) maxDays;
        final int step = Math.max(1, Math.round(maxDays / 8f));
        final List<AxisValue> axisValues = new ArrayList<>();
        for (int day = 0; today - day >= step / 2f; day += step) {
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
}
