package com.eveningoutpost.dexdrip.utilitymodels;

// jamorham

import android.app.Activity;

import com.eveningoutpost.dexdrip.g5model.DexPairKeeper;
import com.eveningoutpost.dexdrip.g5model.Ob1G5StateMachine;
import com.eveningoutpost.dexdrip.GcmActivity;
import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.BloodTest;
import com.eveningoutpost.dexdrip.models.Calibration;
import com.eveningoutpost.dexdrip.models.DesertSync;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.services.ActivityRecognizedService;
import com.eveningoutpost.dexdrip.services.G5BaseService;
import com.eveningoutpost.dexdrip.services.Ob1G5CollectionService;
import com.eveningoutpost.dexdrip.services.UiBasedCollector;
import com.eveningoutpost.dexdrip.cgm.medtrum.MedtrumCollectionService;
import com.eveningoutpost.dexdrip.cloud.backup.BackupActivity;
import com.eveningoutpost.dexdrip.insulin.opennov.data.SaveCompleted;
import com.eveningoutpost.dexdrip.plugin.Registry;
import com.eveningoutpost.dexdrip.profileeditor.BasalProfileEditor;
import com.eveningoutpost.dexdrip.ui.activities.DatabaseAdmin;
import com.eveningoutpost.dexdrip.ui.dialog.G6CalibrationCodeDialog;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.utils.SdcardImportExport;

import static com.eveningoutpost.dexdrip.Home.get_engineering_mode;
import static com.eveningoutpost.dexdrip.Home.staticRefreshBGCharts;

public class VoiceCommands {


    public static void processVoiceCommand(final String allWords, final Activity mActivity) {
        switch (allWords) {
            case "delete last calibration":
            case "clear last calibration":
                Calibration.clearLastCalibration();
                break;
            case "force google reboot":
                SdcardImportExport.forceGMSreset();
                break;
            case "enable engineering mode":
                Pref.setBoolean("engineering_mode", true);
                JoH.static_toast_long("Engineering mode enabled - be careful");
                break;
            case "enable fake data source":
                if (get_engineering_mode()) {
                    Pref.setString(DexCollectionType.DEX_COLLECTION_METHOD, DexCollectionType.Mock.toString());
                    JoH.static_toast_long("YOU ARE NOW USING FAKE DATA!!!");
                    MockDataSource.defaults();
                    Pref.setBoolean("fake_data_pre_calibrated", true);
                    CollectionServiceStarter.restartCollectionServiceBackground();
                }
                break;
            case "fake data source automatic calibration":
                if (get_engineering_mode()) {
                    Pref.setBoolean("fake_data_pre_calibrated", true);
                    JoH.static_toast_long("Fake data pre-calibration ON");
                }
                break;
            case "fake data source manual calibration":
                if (get_engineering_mode()) {
                    Pref.setBoolean("fake_data_pre_calibrated", false);
                    JoH.static_toast_long("Fake data pre-calibration OFF");
                }
                break;
            case "break fake data source":
                if (get_engineering_mode()) {
                    JoH.static_toast_long("Breaking fake data source");
                    MockDataSource.breakRaw();
                }
                break;
            case "repair fake data source":
                if (get_engineering_mode()) {
                    JoH.static_toast_long("Repairing fake data source");
                    MockDataSource.fixRaw();
                }
                break;
            case "speed up fake data source":
                if (get_engineering_mode()) {
                    JoH.static_toast_long("Speeding up fake data source");
                    MockDataSource.speedUp();
                }
                break;
            case "amplify fake data source":
                if (get_engineering_mode()) {
                    JoH.static_toast_long("Amplifying fake data source");
                    MockDataSource.amplify();
                }
                break;
            case "fake data source one minute":
                if (get_engineering_mode()) {
                    JoH.static_toast_long("One-minute fake data interval");
                    MockDataSource.setInterval(1);
                }
                break;
            case "set sensor code":
                G6CalibrationCodeDialog.ask(mActivity, null);
                break;
            case "multiple start":
                Ob1G5StateMachine.twoPartUpdate();
                JoH.static_toast_long("Multiple start test");
                break;
            case "hard reset transmitter":
                G5BaseService.setHardResetTransmitterNow();
                JoH.static_toast_long("Will attempt to reset transmitter on next poll!! Can take 15 minutes to process");
                break;
            case "remove transmitter bonding":
                Ob1G5CollectionService.unBondAndStop = true;
                JoH.static_toast_long("Attempt to unbond and shutdown collector");
                break;
            case "clear transmitter queue":
                Ob1G5StateMachine.emptyQueue();
                JoH.static_toast_long("Clearing transmitter command queue");
                break;
            case "reset heart rate sync":
                PersistentStore.setLong("nightscout-rest-heartrate-synced-time", 0);
                JoH.static_toast_long("Cleared heart rate sync data");
                break;
            case "reset step count sync":
                PersistentStore.setLong("nightscout-rest-steps-synced-time", 0);
                JoH.static_toast_long("Cleared step count sync data");
                break;
            case "reset motion count sync":
                PersistentStore.setLong("nightscout-rest-motion-synced-time", 0);
                JoH.static_toast_long("Cleared motion count sync data");
                break;
            case "vehicle mode test":
                ActivityRecognizedService.spoofActivityRecogniser(mActivity, JoH.tsl() + "^" + 0);
                staticRefreshBGCharts();
                break;
            case "vehicle mode quit":
                ActivityRecognizedService.spoofActivityRecogniser(mActivity, JoH.tsl() + "^" + 3);
                staticRefreshBGCharts();
                break;
            case "vehicle mode walk":
                ActivityRecognizedService.spoofActivityRecogniser(mActivity, JoH.tsl() + "^" + 2);
                staticRefreshBGCharts();
                break;
            case "delete random glucose data":
                BgReading.deleteRandomData();
                JoH.static_toast_long("Deleting random glucose data");
                staticRefreshBGCharts();
                break;
            case "test ui based collector":
                UiBasedCollector.switchToAndEnable(mActivity);
                JoH.static_toast_long("Enabling UI based collector");
                break;
            case "test cloud backup":
                JoH.startActivity(BackupActivity.class);
                break;
            case "delete selected glucose meter":
            case "delete selected glucose metre":
                Pref.setString("selected_bluetooth_meter_address", "");
                break;
            case "delete all finger stick data":
            case "delete all fingerstick data":
                BloodTest.cleanup(-100000);
                break;
            case "delete all persistent store":
                SdcardImportExport.deletePersistentStore();
                break;
            case "delete uploader queue":
                UploaderQueue.emptyQueue();
                break;
            case "basal profile editor":
            case "basil profile editor":
                JoH.startActivity(BasalProfileEditor.class);
                break;
            case "clear battery warning":
                try {
                    final Sensor sensor = Sensor.currentSensor();
                    if (sensor != null) {
                        sensor.latest_battery_level = 0;
                        sensor.save();
                    }
                } catch (Exception e) {
                    // do nothing
                }
                break;
            case "enable dead sensor":
                if (get_engineering_mode()) {
                    Pref.setBoolean("allow_testing_with_dead_sensor", true);
                    JoH.static_toast_long("testing with dead sensor enabled - be careful");
                }
                break;
            case "disable dead sensor":
                Pref.setBoolean("allow_testing_with_dead_sensor", false);
                JoH.static_toast_long("testing with dead sensor disabled");
                break;
            case "clear all pair keeper":
                DexPairKeeper.clearAll();
                JoH.static_toast_long("Cleared all pair keeper data");
                break;
            case "restart g5 session":
                Ob1G5StateMachine.restartSensorWithTimeTravel();
                JoH.static_toast_long("Attempting to restart sensor session");
                break;
            case "restart g5 session nearly ended":
                Ob1G5StateMachine.restartSensorWithTimeTravel((JoH.tsl() - Constants.DAY_IN_MS * 1) + Constants.MINUTE_IN_MS * 20);
                break;
            case "stop g5 session":
                Ob1G5StateMachine.stopSensor();
                JoH.static_toast_long("Attempting to stop sensor session");
                break;
            case "start g5 session":
                Ob1G5StateMachine.startSensor(JoH.tsl());
                JoH.static_toast_long("Attempting to start sensor session");
                break;
            case "clear last update check time":
                UpdateActivity.clearLastCheckTime();
                JoH.static_toast_long(allWords);
                break;
            case "clean up excessive high readings":
                BgReading.cleanupOutOfRangeValues();
                Home.staticRefreshBGChartsOnIdle();
                break;
            case "stop sensor on master":
                if (get_engineering_mode()) {
                    JoH.static_toast_long(allWords);
                    GcmActivity.push_stop_master_sensor();
                }
                break;
            case "start sensor on master":
                JoH.static_toast_long(allWords);
                GcmActivity.push_start_master_sensor();
                break;
            case "enable extension parameter":
                Ob1G5StateMachine.enableExtensionParameter();
                JoH.static_toast_long("Enabling extension parameter");
                break;
            case "disable extension parameter":
                Ob1G5StateMachine.disableExtensionParameter();
                JoH.static_toast_long("Disabling extension parameter");
                break;
            case "test medtrum calibrate":
                MedtrumCollectionService.calibratePing();
                break;
            case "delete all desert sync data":
                JoH.static_toast_long("deleted all desert sync data");
                DesertSync.deleteAll();
                break;
            case "delete all pen data":
                JoH.static_toast_long("deleted all pen sync data");
                SaveCompleted.deleteAll();
                break;
            case "start usb configuration":
                JoH.startActivity(MtpConfigureActivity.class);
                break;
            case "erase all plugins":
                Registry.eraseAll();
                JoH.static_toast_long("Erasing all plugins");
                break;
            case "database administration":
                JoH.startActivity(DatabaseAdmin.class);
                break;
            case "simulate crash":
                throw new RuntimeException("Test crash");
        }

    }


}
