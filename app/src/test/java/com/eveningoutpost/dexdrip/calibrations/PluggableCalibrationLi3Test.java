package com.eveningoutpost.dexdrip.calibrations;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

/**
 * Tests that a calibration plugin is not used while Li3 is calibrated with finger-sticks: a plugin computes its own
 * slope and intercept, which would get past the Li3 limits.
 *
 * @author Asbjørn Aarrestad - 2026-12-08
 */
public class PluggableCalibrationLi3Test extends RobolectricTestWithConfig {

    private static final String PLUGIN_PREF = "current_calibration_plugin";

    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        Pref.setString(PLUGIN_PREF, PluggableCalibration.Type.FixedSlopeExample.toString());
        PluggableCalibration.invalidatePluginCache();
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
    }

    @After
    public void tearDown() {
        Pref.removeItem(PLUGIN_PREF);
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
        PluggableCalibration.invalidatePluginCache();
    }

    // ================================================================================================================

    /** While Li3 is the collector, no plugin is used, for stored readings or for display. */
    @Test
    public void plugin_li3_none() {
        // :: Act
        CalibrationAbstract plugin = PluggableCalibration.getCalibrationPluginFromPreferences();

        // :: Verify
        assertThat(plugin).isNull();
    }

    /** The plugin is not used even when it was looked up while another collector was selected. */
    @Test
    public void plugin_li3SelectedAfterLookup_none() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        PluggableCalibration.getCalibrationPluginFromPreferences();
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);

        // :: Act
        CalibrationAbstract plugin = PluggableCalibration.getCalibrationPluginFromPreferences();

        // :: Verify
        assertThat(plugin).isNull();
    }

    /** Another collector keeps the chosen plugin. */
    @Test
    public void plugin_otherCollector_chosenPlugin() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);

        // :: Act
        CalibrationAbstract plugin = PluggableCalibration.getCalibrationPluginFromPreferences();

        // :: Verify
        assertThat(plugin).isInstanceOf(FixedSlopeExample.class);
    }
}
