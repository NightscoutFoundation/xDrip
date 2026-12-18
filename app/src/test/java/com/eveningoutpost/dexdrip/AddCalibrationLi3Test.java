package com.eveningoutpost.dexdrip;

import static com.eveningoutpost.dexdrip.utilitymodels.Constants.HOUR_IN_MS;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.MINUTE_IN_MS;
import static com.google.common.truth.Truth.assertThat;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.DialogInterface;
import android.widget.EditText;
import android.widget.TextView;

import com.activeandroid.query.Delete;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.BloodTest;
import com.eveningoutpost.dexdrip.models.Calibration;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.UploaderQueue;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;

import org.junit.After;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

/**
 * Tests for the dialog {@link AddCalibration} and {@link CalibrationOverride} show when a Li3 finger-stick is outside
 * the calibration limits: the user reads it and taps OK, instead of a toast that is gone before it is read.
 *
 * @author Asbjørn Aarrestad - 2026-12-09
 */
public class AddCalibrationLi3Test extends RobolectricTestWithConfig {

    private static final String INTERCEPT_REFUSAL = "Calibration was rejected as it was out of the acceptable range. "
            + "Li3 calibration allows an intercept from -20 to 10 mg/dL.";

    private long now;

    @Override
    public void setUp() {
        super.setUp();
        xdrip.setContextAlways(RuntimeEnvironment.application);
        clearStoredData();
        DexCollectionType.setDexCollectionType(DexCollectionType.Li3);
        Pref.setString("units", "mgdl");
        now = JoH.tsl();
        Sensor.create(now - 12 * HOUR_IN_MS);
        reading(100);
    }

    @After
    public void tearDown() {
        // Each stored reading queues a notify-and-sync task; left queued, it starts services in the next test class
        String id = "NotifySyncBgr-0";
        for (int n = 1; Inevitable.waiting(id); n++) {
            Inevitable.kill(id);
            id = id + "-" + n;
        }
        Pref.removeItem(DexCollectionType.DEX_COLLECTION_METHOD);
        Pref.removeItem("units");
        clearStoredData();
    }

    // ================================================ Add Calibration ================================================

    /** A finger-stick outside the limits shows a dialog saying it was not used, and the screen waits for OK. */
    @Test
    public void save_li3Outside_showsDialog() {
        // :: Setup
        Activity screen = Robolectric.buildActivity(AddCalibration.class).create().get();

        // :: Act
        save(screen, "160");

        // :: Verify
        AlertDialog dialog = ((AlertDialog) ShadowDialog.getLatestDialog());
        assertThat(dialog).isNotNull();
        assertThat(((TextView) dialog.findViewById(android.R.id.message)).getText().toString())
                .isEqualTo(INTERCEPT_REFUSAL);
        assertThat(screen.isFinishing()).isFalse();
    }

    /** Tapping OK on the dialog closes the screen. */
    @Test
    public void save_li3OutsideThenOk_closes() {
        // :: Setup
        Activity screen = Robolectric.buildActivity(AddCalibration.class).create().get();
        save(screen, "160");

        // :: Act
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS);

        // :: Verify
        assertThat(screen.isFinishing()).isTrue();
    }

    /** A finger-stick within the limits is used and the screen closes without a dialog. */
    @Test
    public void save_li3Within_noDialog() {
        // :: Setup
        Activity screen = Robolectric.buildActivity(AddCalibration.class).create().get();

        // :: Act
        save(screen, "110");

        // :: Verify
        assertThat(((AlertDialog) ShadowDialog.getLatestDialog())).isNull();
        assertThat(Calibration.lastValid()).isNotNull();
        assertThat(screen.isFinishing()).isTrue();
    }

    // ============================================== Override Calibration =============================================

    /** An override outside the limits shows the dialog and keeps the calibration it would have replaced. */
    @Test
    public void override_li3Outside_showsDialogKeepsCalibration() {
        // :: Setup
        Calibration.create(110, xdrip.getAppContext());
        Activity screen = Robolectric.buildActivity(CalibrationOverride.class).create().get();

        // :: Act
        save(screen, "160");

        // :: Verify
        AlertDialog dialog = ((AlertDialog) ShadowDialog.getLatestDialog());
        assertThat(dialog).isNotNull();
        assertThat(((TextView) dialog.findViewById(android.R.id.message)).getText().toString())
                .isEqualTo(INTERCEPT_REFUSAL);
        Calibration kept = Calibration.lastValid();
        assertThat(kept).isNotNull();
        assertThat(kept.bg).isEqualTo(110.0);
    }

    /**
     * An override against a LOW reading is not used, and the calibration it would have replaced stays in use: the
     * readings keep their offset.
     */
    @Test
    public void override_li3LastReadingLow_keepsCalibration() {
        // :: Setup
        Calibration.create(110, xdrip.getAppContext());
        BgReading.bgReadingInsertFromGluPro(39, now + MINUTE_IN_MS, "Li3");
        Activity screen = Robolectric.buildActivity(CalibrationOverride.class).create().get();

        // :: Act
        save(screen, "60");

        // :: Verify
        Calibration kept = Calibration.lastValid();
        assertThat(kept).isNotNull();
        assertThat(kept.bg).isEqualTo(110.0);
    }

    /** An override with a value xDrip does not accept at all keeps the calibration it would have replaced. */
    @Test
    public void override_li3InvalidValue_keepsCalibration() {
        // :: Setup
        Calibration.create(110, xdrip.getAppContext());
        Activity screen = Robolectric.buildActivity(CalibrationOverride.class).create().get();

        // :: Act
        save(screen, "1000");

        // :: Verify
        Calibration kept = Calibration.lastValid();
        assertThat(kept).isNotNull();
        assertThat(kept.bg).isEqualTo(110.0);
    }

    // ================================================================================================================

    private static void save(Activity screen, String value) {
        ((EditText) screen.findViewById(R.id.bg_value)).setText(value);
        screen.findViewById(R.id.save_calibration_button).performClick();
        ShadowLooper.idleMainLooper();
    }

    /** Stores a reading that carries the sensor's value as its raw value, as Li3 stores it. */
    private void reading(double value) {
        BgReading reading = BgReading.bgReadingInsertFromGluPro(value, now, "Li3");
        reading.raw_data = value;
        reading.filtered_data = value;
        reading.age_adjusted_raw_value = value;
        reading.save();
    }

    private static void clearStoredData() {
        Calibration.deleteAll();
        BgReading.deleteALL();
        Sensor.deleteAll();
        new Delete().from(BloodTest.class).execute();
        new Delete().from(UploaderQueue.class).execute();
    }
}
