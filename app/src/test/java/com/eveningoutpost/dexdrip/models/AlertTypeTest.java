package com.eveningoutpost.dexdrip.models;

import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.eveningoutpost.dexdrip.RobolectricTestWithConfig;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.xdrip;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.RuntimeEnvironment;

import java.util.Date;

import static com.google.common.truth.Truth.assertThat;

/**
 * Characterization tests for {@link AlertType}, covering each method that reads from
 * {@code PreferenceManager.getDefaultSharedPreferences()}, so the android.preference →
 * androidx.preference import swap is proven behaviour-preserving.
 *
 * @author Asbjørn Aarrestad
 */
public class AlertTypeTest extends RobolectricTestWithConfig {

    // --- Setup ---

    @Before
    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application); // force re-bind to current Robolectric app
    }

    @org.junit.After
    public void tearDown() {
        AlertType.remove_all();
    }

    // --- get_highest_active_alert ---

    /** Characterization: returns null while alerts are snoozed via alerts_disabled_until. */
    @Test
    public void get_highest_active_alert_returnsNullWhenAlertsDisabled() {
        // :: Setup
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext());
        prefs.edit().putLong("alerts_disabled_until", new Date().getTime() + 60_000).commit();

        // :: Act
        AlertType highestActiveAlert = AlertType.get_highest_active_alert(xdrip.getAppContext(), 100);

        // :: Verify
        assertThat(highestActiveAlert).isNull();
    }

    // --- toSettings ---

    /** Characterization: toSettings serialises the alert table into the saved_alerts preference. */
    @Test
    public void toSettings_writesSavedAlertsPreference() {
        // :: Act
        boolean result = AlertType.toSettings(xdrip.getAppContext());

        // :: Verify
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext());
        assertThat(result).isTrue();
        assertThat(prefs.contains("saved_alerts")).isTrue();
    }

    // --- fromSettings ---

    /** Characterization: fromSettings returns true (no-op) when no saved_alerts string is present. */
    @Test
    public void fromSettings_returnsTrueWhenNothingSaved() {
        // :: Setup
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext());
        prefs.edit().putString("saved_alerts", "").commit();

        // :: Act
        boolean result = AlertType.fromSettings(xdrip.getAppContext());

        // :: Verify
        assertThat(result).isTrue();
    }

    /** Non-Dexcom ultra-low readings (<= 14 mg/dL) still trigger active low alerts. */
    @Test
    public void get_highest_active_alert_ultraLowNonDexcom_triggersLowAlert() {
        // :: Setup
        AlertType.remove_all();
        AlertType.add_alert(null, "Low", false, 70, true, 10, null, 0, 0, true, true, 20, true, true);
        DexCollectionType.setDexCollectionType(DexCollectionType.LibreReceiver);
        Pref.setString("dex_collection_method", DexCollectionType.LibreReceiver.name());

        // :: Act
        AlertType alert = AlertType.get_highest_active_alert(xdrip.getAppContext(), 5.0);

        // :: Verify
        assertThat(alert).isNotNull();
        assertThat(alert.name).isEqualTo("Low");
    }

    /** Error marker (-1) and non-positive readings do not trigger low alerts. */
    @Test
    public void get_highest_active_alert_errorMarker_returnsNull() {
        // :: Setup
        AlertType.remove_all();
        AlertType.add_alert(null, "Low", false, 70, true, 10, null, 0, 0, true, true, 20, true, true);

        // :: Act
        AlertType alert = AlertType.get_highest_active_alert(xdrip.getAppContext(), BgReading.BG_READING_ERROR_VALUE);

        // :: Verify
        assertThat(alert).isNull();
    }

    /** Dexcom special status codes (<= 14) do not trigger false low alerts. */
    @Test
    public void get_highest_active_alert_dexcomSpecialCode_returnsNull() {
        // :: Setup
        AlertType.remove_all();
        AlertType.add_alert(null, "Low", false, 70, true, 10, null, 0, 0, true, true, 20, true, true);
        DexCollectionType.setDexCollectionType(DexCollectionType.DexcomG5);
        Pref.setString("dex_collection_method", DexCollectionType.DexcomG5.name());

        // :: Act
        AlertType alert = AlertType.get_highest_active_alert(xdrip.getAppContext(), 5.0);

        // :: Verify
        assertThat(alert).isNull();
    }

}
