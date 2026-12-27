package com.eveningoutpost.dexdrip.utilitymodels;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import static com.google.common.truth.Truth.assertWithMessage;

/**
 * The blueReader settings page is gone, but the code that reads the settings is still there. Nobody can change them
 * any more, so whatever was chosen earlier must go back to the default when xDrip starts.
 *
 * @author Asbjørn Aarrestad - 2026.12
 */
public class BlueReaderRetiredSettingsTest extends RobolectricTestWithConfig {

    // ===== Setup =====================================================================================================

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        clearStore();
    }

    /**
     * The migrations write many other settings too, and all test classes share the store. {@link Pref} can still hold
     * the store of an earlier test, so the one of this test is cleared as well.
     */
    @After
    public void clearStore() {
        Pref.getInstance().edit().clear().commit();
        PreferenceManager.getDefaultSharedPreferences(RuntimeEnvironment.application).edit().clear().commit();
    }

    // ===== Start of xDrip ============================================================================================

    /**
     * Someone who changed every blueReader setting before the page was removed gets the defaults back.
     */
    @Test
    public void changedSettingsGoBackToDefaults() {
        // :: Setup
        Pref.setBoolean("blueReader_restdays_on_home", false);
        Pref.setBoolean("blueReader_turn_off", true);
        Pref.setInt("blueReader_turn_off_value", 20);
        Pref.setBoolean("blueReader_suppressuglystatemsg", true);
        Pref.setBoolean("blueReader_writebatterylog", true);

        // :: Act
        startXdrip();

        // :: Verify
        assertDefaults();
    }

    /**
     * A new installation never had the settings page, and gets the same values as the page used to give.
     */
    @Test
    public void newInstallationGetsDefaults() {
        // :: Act
        startXdrip();

        // :: Verify
        assertDefaults();
    }

    // ===== Helpers ===================================================================================================

    /**
     * What xDrip does with its settings every time it starts.
     */
    private static void startXdrip() {
        xdrip.loadDefaultPreferences(RuntimeEnvironment.application);
        new IdempotentMigrations(RuntimeEnvironment.application).performAll();
    }

    /**
     * Each value is read with the opposite fallback, so a missing setting fails too.
     */
    private static void assertDefaults() {
        assertWithMessage("rest days are shown on the home screen")
                .that(Pref.getBoolean("blueReader_restdays_on_home", false)).isTrue();
        assertWithMessage("the blueReader is not switched off at a low battery")
                .that(Pref.getBoolean("blueReader_turn_off", true)).isFalse();
        assertWithMessage("the battery limit")
                .that(Pref.getInt("blueReader_turn_off_value", -1)).isEqualTo(5);
        assertWithMessage("the ugly state message is not suppressed")
                .that(Pref.getBoolean("blueReader_suppressuglystatemsg", true)).isFalse();
        assertWithMessage("the battery log is not written")
                .that(Pref.getBoolean("blueReader_writebatterylog", true)).isFalse();
    }
}
