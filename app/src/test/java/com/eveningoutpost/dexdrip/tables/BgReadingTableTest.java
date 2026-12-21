package com.eveningoutpost.dexdrip.tables;

import static com.google.common.truth.Truth.assertWithMessage;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.Collections;

public class BgReadingTableTest extends RobolectricTestWithConfig {

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        Pref.removeItem("dex_collection_method");
        PersistentStore.setLong("last_collector_change", 0);
    }

    @After
    public void tearDown() {
        Pref.removeItem("dex_collection_method");
        PersistentStore.setLong("last_collector_change", 0);
    }

    private View renderRow(BgReading reading) {
        BgReadingTable.BgReadingAdapter adapter =
                new BgReadingTable.BgReadingAdapter(context, Collections.singletonList(reading));
        return adapter.getView(0, null, new FrameLayout(context));
    }

    @Test
    public void currentRawCollector_showsRawAndAgedRaw() {
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);

        BgReading bg = new BgReading();
        bg.timestamp = 1_000_000L;
        bg.calculated_value = 120.0;
        bg.raw_data = 115.0;
        bg.age_adjusted_raw_value = 118.5;

        View row = renderRow(bg);
        TextView slope = row.findViewById(R.id.raw_data_slope);
        TextView aged = row.findViewById(R.id.raw_data_value);

        assertWithMessage("Current raw collector shows Raw label")
                .that(slope.getText().toString()).startsWith("Raw: 115");
        assertWithMessage("Age-adjusted raw reading shows Aged raw")
                .that(aged.getText().toString()).startsWith("Aged raw: 118.5");
    }

    @Test
    public void currentOfficialCollector_showsOfficialAndHidesAgedRaw() {
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);

        BgReading bg = new BgReading();
        bg.timestamp = 2_000_000L;
        bg.calculated_value = 120.0;
        bg.raw_data = 120.0;
        bg.age_adjusted_raw_value = 120.0;

        View row = renderRow(bg);
        TextView slope = row.findViewById(R.id.raw_data_slope);
        TextView aged = row.findViewById(R.id.raw_data_value);

        assertWithMessage("Official collector shows Official label")
                .that(slope.getText().toString()).startsWith("Official: 120");
        assertWithMessage("Official collector hides Aged raw")
                .that(aged.getText().toString()).isEmpty();
    }

    @Test
    public void readingBeforeCollectorSwitch_showsIncomingAndPreservesAgedRaw() {
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        PersistentStore.setLong("last_collector_change", 1_500_000L);

        BgReading oldAnubis = new BgReading();
        oldAnubis.timestamp = 1_000_000L;
        oldAnubis.calculated_value = 120.0;
        oldAnubis.raw_data = 115.0;
        oldAnubis.age_adjusted_raw_value = 118.5;

        View row = renderRow(oldAnubis);
        TextView slope = row.findViewById(R.id.raw_data_slope);
        TextView aged = row.findViewById(R.id.raw_data_value);

        assertWithMessage("Pre-switch reading shows Incoming label")
                .that(slope.getText().toString()).startsWith("Incoming: 115");
        assertWithMessage("Pre-switch age-adjusted reading keeps Aged raw")
                .that(aged.getText().toString()).startsWith("Aged raw: 118.5");
    }
}
