package com.eveningoutpost.dexdrip.utilitymodels;

import static com.google.common.truth.Truth.assertWithMessage;

import android.content.Context;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

public class CollectionServiceStarterTest extends RobolectricTestWithConfig {

    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        PersistentStore.setString("last_active_collector", "");
        PersistentStore.setLong("last_collector_change", 0);
    }

    @After
    public void tearDown() {
        PersistentStore.setString("last_active_collector", "");
        PersistentStore.setLong("last_collector_change", 0);
    }

    private void invokeStart(String method) throws Exception {
        Constructor<CollectionServiceStarter> ctor =
                CollectionServiceStarter.class.getDeclaredConstructor(Context.class);
        ctor.setAccessible(true);
        CollectionServiceStarter starter = ctor.newInstance(context);

        Method startMethod = CollectionServiceStarter.class
                .getDeclaredMethod("start", Context.class, String.class);
        startMethod.setAccessible(true);
        startMethod.invoke(starter, context, method);
    }

    @Test
    public void tracksCollectorSwitches_andIgnoresDisabledAndInitialStart() throws Exception {
        // Initial collector on fresh install/upgrade does not set last_collector_change
        invokeStart("DexcomG5");
        assertWithMessage("Initial start leaves last_collector_change at 0")
                .that(PersistentStore.getLong("last_collector_change")).isEqualTo(0L);
        assertWithMessage("Records initial collector")
                .that(PersistentStore.getString("last_active_collector")).isEqualTo("DexcomG5");

        // Switching to Disabled does not update last_collector_change or overwrite last_active_collector
        invokeStart("Disabled");
        assertWithMessage("Disabled does not set last_collector_change")
                .that(PersistentStore.getLong("last_collector_change")).isEqualTo(0L);
        assertWithMessage("Disabled preserves last_active_collector")
                .that(PersistentStore.getString("last_active_collector")).isEqualTo("DexcomG5");

        // Switching back to same collector does not update last_collector_change
        invokeStart("DexcomG5");
        assertWithMessage("Re-enabling same collector leaves last_collector_change at 0")
                .that(PersistentStore.getLong("last_collector_change")).isEqualTo(0L);

        // Switching to a different collector records last_collector_change
        invokeStart("Li3");
        assertWithMessage("Switching to different collector records timestamp")
                .that(PersistentStore.getLong("last_collector_change")).isGreaterThan(0L);
        assertWithMessage("Updates last_active_collector to new collector")
                .that(PersistentStore.getString("last_active_collector")).isEqualTo("Li3");
    }
}
