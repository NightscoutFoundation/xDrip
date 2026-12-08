package com.eveningoutpost.dexdrip.calibrations;

import static com.google.common.truth.Truth.assertThat;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.cgm.li3.Li3Store;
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
        Pref.removeItem(Li3Store.PREF_CALIBRATION);
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
        PluggableCalibration.invalidatePluginCache();
    }

    // ================================================================================================================

    /** With Li3 calibration on, no plugin is used, for stored readings or for display. */
    @Test
    public void plugin_li3CalibrationOn_none() {
        // :: Setup
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, true);

        // :: Act
        CalibrationAbstract plugin = PluggableCalibration.getCalibrationPluginFromPreferences();

        // :: Verify
        assertThat(plugin).isNull();
    }

    /** The plugin is not used even when it was looked up before the setting was turned on. */
    @Test
    public void plugin_li3CalibrationTurnedOnAfterLookup_none() {
        // :: Setup
        PluggableCalibration.getCalibrationPluginFromPreferences();
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, true);

        // :: Act
        CalibrationAbstract plugin = PluggableCalibration.getCalibrationPluginFromPreferences();

        // :: Verify
        assertThat(plugin).isNull();
    }

    /** With Li3 calibration off, the chosen plugin is used as before. */
    @Test
    public void plugin_li3CalibrationOff_chosenPlugin() {
        // :: Act
        CalibrationAbstract plugin = PluggableCalibration.getCalibrationPluginFromPreferences();

        // :: Verify
        assertThat(plugin).isInstanceOf(FixedSlopeExample.class);
    }

    /** Another collector keeps the chosen plugin, whatever the Li3 setting says. */
    @Test
    public void plugin_otherCollector_chosenPlugin() {
        // :: Setup
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        Pref.setBoolean(Li3Store.PREF_CALIBRATION, true);

        // :: Act
        CalibrationAbstract plugin = PluggableCalibration.getCalibrationPluginFromPreferences();

        // :: Verify
        assertThat(plugin).isInstanceOf(FixedSlopeExample.class);
    }
}
