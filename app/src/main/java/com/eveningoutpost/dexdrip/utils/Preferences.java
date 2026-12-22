package com.eveningoutpost.dexdrip.utils;


import static com.eveningoutpost.dexdrip.EditAlertActivity.unitsConvert2Disp;
import static com.eveningoutpost.dexdrip.models.JoH.showNotification;
import static com.eveningoutpost.dexdrip.models.JoH.tolerantParseDouble;
import static com.eveningoutpost.dexdrip.services.Ob1G5CollectionService.clearDataWhenTransmitterIdEntered;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.OUT_OF_RANGE_GLUCOSE_ENTRY_ID;
import static com.eveningoutpost.dexdrip.utils.DexCollectionType.getBestCollectorHardwareName;
import static com.eveningoutpost.dexdrip.xdrip.gs;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.preference.CheckBoxPreference;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreference;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import com.bytehamster.lib.preferencesearch.SearchConfiguration;
import com.bytehamster.lib.preferencesearch.SearchPreferenceFragment;
import com.bytehamster.lib.preferencesearch.SearchPreferenceResult;
import com.bytehamster.lib.preferencesearch.SearchPreferenceResultListener;
import com.eveningoutpost.dexdrip.BasePreferenceActivity;
import com.eveningoutpost.dexdrip.GcmActivity;
import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.NFCReaderX;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.WidgetUpdateService;
import com.eveningoutpost.dexdrip.alert.Registry;
import com.eveningoutpost.dexdrip.calibrations.PluggableCalibration;
import com.eveningoutpost.dexdrip.cgm.carelinkfollow.CareLinkFollowService;
import com.eveningoutpost.dexdrip.cgm.carelinkfollow.auth.CareLinkAuthType;
import com.eveningoutpost.dexdrip.cgm.dex.TxIdHelper;
import com.eveningoutpost.dexdrip.cgm.li3.Li3Nfc;
import com.eveningoutpost.dexdrip.cgm.nsfollow.NightscoutFollow;
import com.eveningoutpost.dexdrip.cgm.sharefollow.ShareFollowService;
import com.eveningoutpost.dexdrip.cgm.webfollow.Cpref;
import com.eveningoutpost.dexdrip.cgm.carelinkfollow.auth.CareLinkAuthenticator;
import com.eveningoutpost.dexdrip.cgm.carelinkfollow.auth.CareLinkCredentialStore;
import com.eveningoutpost.dexdrip.cloud.jamcm.CloudTls;
import com.eveningoutpost.dexdrip.cloud.jamcm.Pusher;
import com.eveningoutpost.dexdrip.cloud.nightlite.NightLiteClient;
import com.eveningoutpost.dexdrip.cloud.nightlite.NightLiteEntry;
import com.eveningoutpost.dexdrip.cloud.nightlite.NightLiteQR;
import com.eveningoutpost.dexdrip.healthconnect.HealthConnectEntry;
import com.eveningoutpost.dexdrip.healthconnect.HealthGamut;
import com.eveningoutpost.dexdrip.insulin.inpen.InPenEntry;
import com.eveningoutpost.dexdrip.nocturne.NocturneConnectHelper;
import com.eveningoutpost.dexdrip.models.DesertSync;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Profile;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.models.UserError.ExtraLogTags;
import com.eveningoutpost.dexdrip.models.UserError.Log;
import com.eveningoutpost.dexdrip.models.UserNotification;
import com.eveningoutpost.dexdrip.profileeditor.ProfileEditor;
import com.eveningoutpost.dexdrip.receiver.InfoContentProvider;
import com.eveningoutpost.dexdrip.services.ActivityRecognizedService;
import com.eveningoutpost.dexdrip.services.BluetoothGlucoseMeter;
import com.eveningoutpost.dexdrip.services.DexCollectionService;
import com.eveningoutpost.dexdrip.services.G5BaseService;
import com.eveningoutpost.dexdrip.services.PlusSyncService;
import com.eveningoutpost.dexdrip.services.UiBasedCollector;
import com.eveningoutpost.dexdrip.services.broadcastservice.BroadcastService;
import com.eveningoutpost.dexdrip.tidepool.AuthFlowOut;
import com.eveningoutpost.dexdrip.tidepool.TidepoolUploader;
import com.eveningoutpost.dexdrip.tidepool.UploadChunk;
import com.eveningoutpost.dexdrip.ui.LockScreenWallPaper;
import com.eveningoutpost.dexdrip.ui.dialog.GenericConfirmDialog;
import com.eveningoutpost.dexdrip.utilitymodels.BgGraphBuilder;
import com.eveningoutpost.dexdrip.utilitymodels.CollectionServiceStarter;
import com.eveningoutpost.dexdrip.utilitymodels.ColorPicker;
import com.eveningoutpost.dexdrip.utilitymodels.ColorPickerDialogFragment;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.Experience;
import com.eveningoutpost.dexdrip.utilitymodels.Inevitable;
import com.eveningoutpost.dexdrip.utilitymodels.Intents;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.ShotStateStore;
import com.eveningoutpost.dexdrip.utilitymodels.SpeechUtil;
import com.eveningoutpost.dexdrip.utilitymodels.UpdateActivity;
import com.eveningoutpost.dexdrip.utilitymodels.WholeHouse;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.PebbleUtil;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.PebbleWatchSync;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.watchface.InstallPebbleClassicTrendWatchface;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.watchface.InstallPebbleSnoozeControlApp;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.watchface.InstallPebbleTrendClayWatchFace;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.watchface.InstallPebbleTrendWatchFace;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.watchface.InstallPebbleWatchFace;
import com.eveningoutpost.dexdrip.utils.framework.IncomingCallsReceiver;
import com.eveningoutpost.dexdrip.utils.settings.EditTextAttributes;
import com.eveningoutpost.dexdrip.utils.settings.PreferenceGroups;
import com.eveningoutpost.dexdrip.utils.settings.RingtonePickerPreference;
import com.eveningoutpost.dexdrip.utils.settings.SubScreenNavigator;
import com.eveningoutpost.dexdrip.watch.lefun.LeFunEntry;
import com.eveningoutpost.dexdrip.watch.miband.MiBand;
import com.eveningoutpost.dexdrip.watch.miband.MiBandEntry;
import com.eveningoutpost.dexdrip.watch.miband.MiBandService;
import com.eveningoutpost.dexdrip.watch.thinjam.BlueJay;
import com.eveningoutpost.dexdrip.watch.thinjam.BlueJayAdapter;
import com.eveningoutpost.dexdrip.watch.thinjam.BlueJayEntry;
import com.eveningoutpost.dexdrip.wearintegration.Amazfitservice;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;
import com.eveningoutpost.dexdrip.webservices.XdripWebService;
import com.eveningoutpost.dexdrip.xDripWidget;
import com.eveningoutpost.dexdrip.xdrip;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import com.nightscout.core.barcode.NSBarcodeConfig;

import net.tribe7.common.base.Joiner;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.net.URI;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.val;

/**
 * The settings screen, an activity that presents a set of application settings. On
 * handset devices, settings are presented as a single list. On tablets,
 * settings are split by category, with category headers shown to the left of
 * the list of settings.
 * <p/>
 * See <a href="http://developer.android.com/design/patterns/settings.html">
 * Android Design: Settings</a> for design guidelines and the <a
 * href="http://developer.android.com/guide/topics/ui/settings.html">Settings
 * API Guide</a> for more information on developing a Settings UI.
 */
public class Preferences extends BasePreferenceActivity implements SearchPreferenceResultListener {
    private static final String TAG = "jamorham PREFS";
    private static byte[] staticKey;
    private volatile AllPrefsFragment preferenceFragment;

    private static Preference units_pref;
    private static String static_units;
    private static Preference profile_insulin_sensitivity_default;
    private static Preference profile_carb_ratio_default;

    private static ListPreference locale_choice;
    private static Preference force_english;
    private static Preference nfc_expiry_days;

    private static AllPrefsFragment pFragment;
    private BroadcastReceiver mibandStatusReceiver;

    // The following three variables enable us to create a common state from the input,
    // whether we scan from camera or a file, and continue with the same following
    // set of commands to avoid code duplication.
    private volatile String scanFormat = null; // The format of the scan
    private volatile String scanContents = null; // Text content of the scan coming either from camera or file
    private volatile byte[] scanRawBytes = null; // Raw bytes of the scan

    /** The name the search page puts on the back stack. */
    private static final String SEARCH_PAGE = "SearchPreferenceFragment";

    private void refreshFragments() {
        refreshFragments(null);
    }
    public static final double MIN_GLUCOSE_INPUT = 40; // The smallest acceptable input glucose value in mg/dL
    public static final double MAX_GLUCOSE_INPUT = 400; // The largest acceptable input glucose value in mg/dL

    private void refreshFragments(final String jumpTo) {
        if (this.preferenceFragment != null && this.preferenceFragment.isAdded()) {
            this.preferenceFragment.navigator.leave(); // the old screen closed its sub-screen dialogs here
        }
        this.preferenceFragment = new AllPrefsFragment(jumpTo);
        this.preferenceFragment.setParent(this);
        pFragment = this.preferenceFragment;
        final FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        for (final Fragment shown : getSupportFragmentManager().getFragments()) {
            if (shown instanceof DialogFragment) {
                transaction.remove(shown); // the old screen closed its setting dialogs here too
            }
        }
        transaction.replace(android.R.id.content, this.preferenceFragment).commit();
    }

    public static List<String> getAllPreferenceKeys(final PreferenceGroup parent) {
        final List<Preference> source = getAllPreferences(parent);
        final List<String> results = new ArrayList<>(source.size());
        for (final Preference preference : source) {
            results.add(preference.getKey());
        }
        return results;
    }

    public static List<Preference> getAllPreferences(final PreferenceGroup parent) {
        final int preferenceCount = parent.getPreferenceCount();
        final List<Preference> results = new ArrayList<>(preferenceCount);
        for (int i = 0; i < preferenceCount; i++) {
            final Preference preference = parent.getPreference(i);
            results.add(preference);
            if (preference instanceof PreferenceGroup) {
                // recurse
                results.addAll(getAllPreferences((PreferenceGroup)preference));
            }
        }
        return results;
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    @Override
    public void onSearchResultClicked(@NonNull SearchPreferenceResult searchPreferenceResult) {
        try {
            final AllPrefsFragment fragment = this.preferenceFragment;
            final Preference found = fragment == null ? null : fragment.findPreference(searchPreferenceResult.getKey());
            // the search page put itself on the back stack; popping it leaves no extra back step behind
            if (!getSupportFragmentManager().popBackStackImmediate(SEARCH_PAGE,
                    FragmentManager.POP_BACK_STACK_INCLUSIVE)) {
                searchPreferenceResult.closeSearchPage(this);
            }
            if (found == null) {
                Log.e(TAG, "Search result is no longer in the settings: " + searchPreferenceResult.getKey());
                return;
            }
            fragment.showScreensLeadingTo(found);
            searchPreferenceResult.highlight(fragment, Color.YELLOW);
        } catch (RuntimeException e) {
            Log.wtf(TAG, "Got error trying to highlight search results: " + e);
            JoH.static_toast_long("" + e);
        }
    }


    public interface OnServiceTaskCompleted {
        void onTaskCompleted(byte[] result);
    }

    public class ServiceCallback implements OnServiceTaskCompleted {
        @Override
        public void onTaskCompleted(byte[] result) {
            if (result.length > 0) {
                if ((staticKey == null) || (staticKey.length != 16)) {
                    toast("Error processing security key");
                } else {
                    byte[] plainbytes = JoH.decompressBytesToBytes(CipherUtils.decryptBytes(result, staticKey));
                    staticKey = null;
                    Log.d(TAG, "Plain bytes size: " + plainbytes.length);
                    if (plainbytes.length > 0) {
                        SdcardImportExport.storePreferencesFromBytes(plainbytes, getApplicationContext());
                    } else {
                        toast("Error processing data - empty");
                    }
                }
            } else {
                toast("Error processing settings - no data - try again?");
            }
        }
    }


    private void toast(final String msg) {
        try {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
                }
            });
            android.util.Log.d(TAG, "Toast msg: " + msg);
        } catch (Exception e) {
            android.util.Log.e(TAG, "Couldn't display toast: " + msg);
        }
    }

    private void installxDripPlusPreferencesFromQRCode(SharedPreferences prefs, String data) {
        Log.d(TAG, "installing preferences from QRcode");
        try {
            Map<String, String> prefsmap = QRcodeUtils.decodeString(data);
            if (prefsmap != null) {
                if (prefsmap.containsKey(getString(R.string.all_settings_wizard))) {
                    if (prefsmap.containsKey(getString(R.string.wizard_key))
                            && prefsmap.containsKey(getString(R.string.wizard_uuid))) {
                        GenericConfirmDialog.show(this, gs(R.string.are_you_sure), gs(R.string.import_qr_code_wizard_warning), () -> {
                            staticKey = CipherUtils.hexToBytes(prefsmap.get(getString(R.string.wizard_key)));

                            new WebAppHelper(new ServiceCallback()).executeOnExecutor(xdrip.executor, getString(R.string.wserviceurl) + "/joh-getsw/" + prefsmap.get(getString(R.string.wizard_uuid)));
                        });
                    } else {
                        Log.d(TAG, "Incorrectly formatted wizard pref");
                    }
                    return;
                }

                val sb = getMapKeysString(prefsmap);
                val msg = getString(R.string.import_qr_code_warning) + sb;

                GenericConfirmDialog.show(this, gs(R.string.are_you_sure), msg, () -> {
                    final SharedPreferences.Editor editor = prefs.edit();
                    int changes = 0;
                    for (Map.Entry<String, String> entry : prefsmap.entrySet()) {
                        String key = entry.getKey();
                        String value = entry.getValue();
                        //            Log.d(TAG, "Saving preferences: " + key + " = " + value);
                        if (value.equals("true") || (value.equals("false"))) {
                            editor.putBoolean(key, Boolean.parseBoolean(value));
                            changes++;
                        } else if (!value.equals("null")) {
                            editor.putString(key, value);
                            changes++;
                        }
                    }
                    editor.apply();
                    refreshFragments();
                    ExtraLogTags.readPreference(Pref.getStringDefaultBlank("extra_tags_for_logging"));
                    Toast.makeText(getApplicationContext(), "Loaded " + Integer.toString(changes) + " preferences from QR code", Toast.LENGTH_LONG).show();
                    PlusSyncService.clearandRestartSyncService(getApplicationContext());
                    DesertSync.settingsChanged(); // refresh
                    InfoContentProvider.ping("pref");
                    if (prefs.getString("dex_collection_method", "").equals("Follower")) {
                        PlusSyncService.clearandRestartSyncService(getApplicationContext());
                        GcmActivity.last_sync_request = 0;
                        GcmActivity.requestBGsync();
                    }
                });

            } else {
                android.util.Log.e(TAG, "Got null prefsmap during decode");
            }
        } catch (Exception e) {
            Log.e(TAG, "Got exception installing preferences");
        }

    }

    public static String getMapKeysString(final Map<String, ?> prefsmap) {
        val sb = new StringBuilder();
        val keysSet = prefsmap.keySet();
        val keyList = new ArrayList<>(keysSet);
        Collections.sort(keyList);
        for (val entry : keyList) {
            sb.append(entry);
            sb.append("\n");
        }
        return sb.toString();
    }


    public static Boolean getBooleanPreferenceViaContextWithoutException(Context context, String key, Boolean defaultValue) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(key, defaultValue);

        } catch (ClassCastException ex) {
            return defaultValue;
        }
    }


    @Override
    protected synchronized void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data); // delivers results to the settings fragment
        // Let's reset variables just to be sure
        scanFormat = null;
        scanContents = null;
        scanRawBytes = null;
        if (requestCode == Constants.HEALTH_CONNECT_RESPONSE_ID) {
            if (HealthConnectEntry.enabled()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    if (JoH.ratelimit("health-connect-bump", 2)) {
                        HealthGamut.init(this);
                    }
                }
            }
        }

        if (requestCode == Constants.ZXING_FILE_REQ_CODE) { // If we are scanning an image file, not using the camera
            // The core of the following section, selecting the file, converting it into a bitmap, and then to a bitstream, is from:
            // https://stackoverflow.com/questions/55427308/scaning-qrcode-from-image-not-from-camera-using-zxing
            if (data == null || data.getData() == null) {
                Log.e("TAG", "No file was selected");
                return;
            }
            Uri uri = data.getData();
            try {
                InputStream inputStream = getContentResolver().openInputStream(uri);
                Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
                if (bitmap == null) {
                    Log.e("TAG", "uri is not a bitmap," + uri.toString());
                    return;
                }
                int width = bitmap.getWidth(), height = bitmap.getHeight();
                int[] pixels = new int[width * height];
                bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
                bitmap.recycle();
                bitmap = null;
                RGBLuminanceSource source = new RGBLuminanceSource(width, height, pixels);
                BinaryBitmap bBitmap = new BinaryBitmap(new HybridBinarizer(source));
                MultiFormatReader reader = new MultiFormatReader();
                try {
                    Result result = reader.decode(bBitmap);
                    scanFormat = result.getBarcodeFormat().toString();
                    scanContents = result.getText(); // The text content  of the scanned file
                    scanRawBytes = result.getRawBytes();
                } catch (NotFoundException e) {
                    Log.e("TAG", "decode exception", e);
                }
            } catch (FileNotFoundException e) {
                Log.e("TAG", "can not open file" + uri.toString(), e);
            }
        } else if (requestCode == Constants.ZXING_CAM_REQ_CODE) { // If we are scanning from camera
            IntentResult scanResult = IntentIntegrator.parseActivityResult(requestCode, resultCode, data);
            scanFormat = scanResult.getFormatName();
            scanContents = scanResult.getContents(); // The text content of the scan from camera
            scanRawBytes = scanResult.getRawBytes();
        }
        // We now have scan format, scan text content, and scan raw bytes in the corresponding variables.
        // Everything after this is applied whether we scanned with camera or from a file.

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (scanContents == null) { // If we have no scan content
            UserError.Log.d(TAG, "No scan results ");
            return;
        }

        if (scanFormat.equals("QR_CODE")) { // The scan is a QR code

            if (QRcodeUtils.hasDecoderMarker(scanContents)) {
                installxDripPlusPreferencesFromQRCode(prefs, scanContents);
                return;
            }

            try {
                if (BlueJay.processQRCode(scanRawBytes)) {
                    refreshFragments();
                    return;
                }
            } catch (Exception e) {
                // meh
            }


            final NSBarcodeConfig barcode = new NSBarcodeConfig(scanContents);
            if (barcode.hasMongoConfig()) {
                if (barcode.getMongoUri().isPresent()) {
                    SharedPreferences.Editor editor = prefs.edit();
                    editor.putString("cloud_storage_mongodb_uri", barcode.getMongoUri().get());
                    editor.putString("cloud_storage_mongodb_collection", barcode.getMongoCollection().or("entries"));
                    editor.putString("cloud_storage_mongodb_device_status_collection", barcode.getMongoDeviceStatusCollection().or("devicestatus"));
                    editor.putBoolean("cloud_storage_mongodb_enable", true);
                    editor.apply();
                }
                if (barcode.hasApiConfig()) {
                    SharedPreferences.Editor editor = prefs.edit();
                    editor.putBoolean("cloud_storage_api_enable", true);
                    editor.putString("cloud_storage_api_base", Joiner.on(' ').join(barcode.getApiUris()));
                    editor.apply();
                } else {
                  //  prefs.edit().putBoolean("cloud_storage_api_enable", false).apply(); // no need to disable
                }
            }
            if (barcode.hasApiConfig()) {
                SharedPreferences.Editor editor = prefs.edit();
                editor.putBoolean("cloud_storage_api_enable", true);
                editor.putString("cloud_storage_api_base", Joiner.on(' ').join(barcode.getApiUris()));
                editor.apply();
            } else {
               // prefs.edit().putBoolean("cloud_storage_api_enable", false).apply(); // no need to disable
            }

            if (barcode.hasMqttConfig()) {
                if (barcode.getMqttUri().isPresent()) {
                    URI uri = URI.create(barcode.getMqttUri().or(""));
                    if (uri.getUserInfo() != null) {
                        String[] userInfo = uri.getUserInfo().split(":");
                        if (userInfo.length == 2) {
                            String endpoint = uri.getScheme() + "://" + uri.getHost() + ":" + uri.getPort();
                            if (userInfo[0].length() > 0 && userInfo[1].length() > 0) {
                                SharedPreferences.Editor editor = prefs.edit();
                                editor.putString("cloud_storage_mqtt_endpoint", endpoint);
                                editor.putString("cloud_storage_mqtt_user", userInfo[0]);
                                editor.putString("cloud_storage_mqtt_password", userInfo[1]);
                                editor.putBoolean("cloud_storage_mqtt_enable", true);
                                editor.apply();
                            }
                        }
                    }
                }
            } else {
              //  SharedPreferences.Editor editor = prefs.edit();
               // editor.putBoolean("cloud_storage_mqtt_enable", false); // no need to disable
              //  editor.apply();
            }

            try {
                final NightLiteQR barcode2 = new NightLiteQR(scanContents);
                if (barcode2.hasNsLiteConfig()) {
                    UserError.Log.d(TAG, "NightLite QR code detected");
                    if (NightLiteEntry.setApi(barcode2.getApiUris())) {
                        JoH.static_toast_long("NightLite enabled");
                        NightLiteClient.doUpload();
                    }
                }
            } catch (Exception e) {
                UserError.Log.e(TAG, "Error processing NightLite QR code: " + e);
            }


        } else if (scanFormat.equals("CODE_128")) {
            Log.d(TAG, "Setting serial number to: " + scanContents);
            prefs.edit().putString("share_key", scanContents).apply();
        }
        refreshFragments();
    }


    @Override
    public void onCreate(Bundle savedInstanceState) {
        try {
            setTheme(R.style.SettingsTheme);
        } catch (Exception e) {
            Log.e(TAG, "Failed to set theme");
        }
        super.onCreate(savedInstanceState);

        refreshFragments(getIntent() != null ? getIntent().getAction() : null);
        processExtraData();

        // cannot be in onResume as we display dialog to set
        try {
            PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(preferenceFragment.lockListener.prefListener);
        } catch (Exception e) {
            Log.e(TAG,"Got exception registering lockListener: "+e+ " "+(preferenceFragment.lockListener == null));
        }

        mibandStatusReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
            final MiBandService.MIBAND_INTEND_STATES state = MiBandService.MIBAND_INTEND_STATES.valueOf(intent.getStringExtra("state"));
            switch (state) {
                case UPDATE_PREF_SCREEN:
                    preferenceFragment.updateMiBandScreen();
                    break;
                case UPDATE_PREF_DATA:
                    preferenceFragment.updateMibandPreferencesData();
                    break;
                }
            }
        };

        UiBasedCollector.onEnableCheckPermission(this);
    }

    @Override
    public void onStop() { // Everything here runs when xDrip is minimized or stopped.
        super.onStop();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        try {
            if (!prefs.getBoolean("engineering_mode", false)) { // If engineering mode has been disabled
                try {
                } catch (Exception e) {
                    //
                }
            }
        } catch (Exception e) {
            //
        }
    }


    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getMenuInflater().inflate(R.menu.menu_preferences, menu);
        }
        return super.onCreateOptionsMenu(menu);
    }

    public void showSearch(MenuItem item) {
        if (JoH.ratelimit("preference-search-button",1)) {
            this.preferenceFragment.showSearchFragment();
        }
    }


    private final SharedPreferences.OnSharedPreferenceChangeListener uiPrefListener = UiBasedCollector.getListener(this);

    private final SharedPreferences.OnSharedPreferenceChangeListener xDripCloudListener = (sharedPreferences, key) -> {
        if (key != null && (key.equals("use_xdrip_cloud_sync") || key.equals(CloudTls.PREF_TLS))) {
            Pusher.requestReconnect();
            CollectionServiceStarter.restartCollectionServiceBackground();
        }
    };

    @Override
    protected void onResume()
    {
        super.onResume();
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(ActivityRecognizedService.prefListener);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && DexCollectionType.hasBluetooth() && !WholeHouse.isRpi()) {
            LocationHelper.requestLocationForBluetooth(this); // double check!
        }
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(LeFunEntry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(Cpref.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(MiBandEntry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(BroadcastService.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(BlueJayEntry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(uiPrefListener);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(Registry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(xDripCloudListener);
        LocalBroadcastManager.getInstance(this).registerReceiver(mibandStatusReceiver,
                new IntentFilter(Intents.PREFERENCE_INTENT));
    }

    @Override
    protected void onPause()
    {
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(ActivityRecognizedService.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(LeFunEntry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(Cpref.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(MiBandEntry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(BroadcastService.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(BlueJayEntry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(uiPrefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(Registry.prefListener);
        PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(xDripCloudListener);
        LocalBroadcastManager.getInstance(this).unregisterReceiver(mibandStatusReceiver);
        pFragment = null;
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        try {
            PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(preferenceFragment.lockListener.prefListener);
        } catch (Exception e) {
            //
        }
        super.onDestroy();
    }

    @Override
    protected void onPostCreate(Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
//        addPreferencesFromResource(R.xml.pref_general);

    }

    /**
     * Back closes the search page first, then goes back one sub-screen, as the old sub-screen dialogs did.
     */
    @Override
    public void onBackPressed() {
        final AllPrefsFragment fragment = this.preferenceFragment;
        final boolean searchShown = getSupportFragmentManager().findFragmentById(android.R.id.content)
                instanceof SearchPreferenceFragment;
        if (!searchShown && fragment != null && fragment.navigator.back()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void onNewIntent(Intent intent)
    {
        if (intent.getAction() != null) {
            try {
                refreshFragments(getIntent() != null ? getIntent().getAction() : null);
            } catch (Exception e) {
                //
            }
        }
        setIntent(intent);
        if (!processExtraData()) {
            super.onNewIntent(intent);
        }
    }

    private boolean processExtraData() {
        final Intent intent = getIntent();
        if (intent != null) {
            final Bundle bundle = intent.getExtras();
            if (bundle != null) {
                final String str = bundle.getString("refresh");
                if (str != null) {
                    refreshProfileRatios();
                    return true;
                }
            }
        }
        return false;
    }

    private static void refreshProfileRatios() {
        profile_carb_ratio_default.setTitle(format_carb_ratio(profile_carb_ratio_default.getTitle().toString(), ProfileEditor.minMaxCarbs(ProfileEditor.loadData(false))));
        profile_insulin_sensitivity_default.setTitle(format_insulin_sensitivity(profile_insulin_sensitivity_default.getTitle().toString(), ProfileEditor.minMaxSens(ProfileEditor.loadData(false))));
    }

    private static void restartPebble() {
        xdrip.getAppContext().startService(new Intent(xdrip.getAppContext(), PebbleWatchSync.class));
    }

    private static Preference.OnPreferenceChangeListener sBindPreferenceSummaryToValueListener = new Preference.OnPreferenceChangeListener() {
        @Override
        public boolean onPreferenceChange(Preference preference, Object value) {
            String stringValue = value.toString();
            if (preference instanceof ListPreference) {
                ListPreference listPreference = (ListPreference) preference;
                int index = listPreference.findIndexOfValue(stringValue);
                preference.setSummary(
                        index >= 0
                                ? listPreference.getEntries()[index]
                                : null);

            } else if (preference instanceof RingtonePickerPreference) {
                // For ringtone preferences, look up the correct display value
                // using RingtoneManager.
                if (TextUtils.isEmpty(stringValue)) {
                    // Empty values correspond to 'silent' (no ringtone).
                    preference.setSummary(R.string.pref_ringtone_silent);

                } else {
                    Ringtone ringtone = RingtoneManager.getRingtone(
                            preference.getContext(), Uri.parse(stringValue));

                    if (ringtone == null) {
                        // Clear the summary if there was a lookup error.
                        preference.setSummary(null);
                    } else {
                        // Set the summary to reflect the new ringtone display
                        // name.
                        String name = ringtone.getTitle(preference.getContext());
                        preference.setSummary(name);
                    }
                }

            } else {
                // For all other preferences, set the summary to the value's
                // simple string representation.
                preference.setSummary(stringValue);
            }
            return true;
        }
    };
    private static Preference.OnPreferenceChangeListener sBindNumericPreferenceSummaryToValueListener = new Preference.OnPreferenceChangeListener() {
        @Override
        public boolean onPreferenceChange(Preference preference, Object value) {
            String stringValue = value.toString();
            if (isNumeric(stringValue)) {
                preference.setSummary(stringValue);
                return true;
            }
            return false;
        }
    };

    private static Preference.OnPreferenceChangeListener sBindNumericUnitizedPreferenceSummaryToValueListener = new Preference.OnPreferenceChangeListener() { // This listener adds glucose unit in addition to the value to the summary and rejects out-of-range inputs
        @Override
        public boolean onPreferenceChange(Preference preference, Object value) {
            String stringValue = value.toString();
            if (isNumeric(stringValue)) {
                final boolean domgdl = Pref.getString("units", "mgdl").equals("mgdl"); // Identify which unit is chosen
                double submissionMgdl = domgdl ? tolerantParseDouble(stringValue) : tolerantParseDouble(stringValue) * Constants.MMOLL_TO_MGDL;
                if (submissionMgdl > MAX_GLUCOSE_INPUT || submissionMgdl < MIN_GLUCOSE_INPUT) {
                    JoH.static_toast_long(xdrip.gs(R.string.the_value_must_be_between_min_and_max, unitsConvert2Disp(domgdl, MIN_GLUCOSE_INPUT), unitsConvert2Disp(domgdl, MAX_GLUCOSE_INPUT)));
                    return false; // Reject input if out of range
                }
                preference.setSummary(stringValue + "  " + (domgdl ? "mg/dl" : "mmol/l")); // Set the summary to show the value followed by the chosen unit
                return true; // Accept input as it is numeric and in range
            }
            return false; // Reject input if not numeric
        }
    };
    private static Preference.OnPreferenceChangeListener sBindPreferenceTitleAppendToValueListenerUpdateChannel = new Preference.OnPreferenceChangeListener() {
        @Override
        public boolean onPreferenceChange(Preference preference, Object value) {

            boolean do_update = false;
            // detect not first run
            if (preference.getTitle().toString().contains("(")) {
                do_update = true;
            }

            preference.setTitle(preference.getTitle().toString().replaceAll("  \\([a-z0-9A-Z]+\\)$", "") + "  (" + value.toString() + ")");
            if (do_update) {
                preference.getSharedPreferences().edit().putString(preference.getKey(), value.toString()).apply(); // update prefs now
                UpdateActivity.last_check_time = -2;
                UpdateActivity.checkForAnUpdate(preference.getContext());
            }
            return true;
        }
    };

    private static Preference.OnPreferenceChangeListener sBindPreferenceTitleAppendToIntegerValueListener = new Preference.OnPreferenceChangeListener() {
        @Override
        public boolean onPreferenceChange(Preference preference, Object value) {

            boolean do_update = false;
            // detect not first run
            if (preference.getTitle().toString().contains("(")) {
                do_update = true;
            }

            preference.setTitle(preference.getTitle().toString().replaceAll("  \\([a-z0-9A-Z]+\\)$", "") + "  (" + value.toString() + ")");
            if (do_update) {
                preference.getSharedPreferences().edit().putInt(preference.getKey(), (int)value).apply(); // update prefs now
            }
            return true;
        }
    };

    private static Preference.OnPreferenceChangeListener sBindPreferenceTitleAppendToStringValueListener = new Preference.OnPreferenceChangeListener() {
        @Override
        public boolean onPreferenceChange(Preference preference, Object value) {

            boolean do_update = false;
            // detect not first run
            if (preference.getTitle().toString().contains("(")) {
                do_update = true;
            }

            preference.setTitle(preference.getTitle().toString().replaceAll("  \\([a-z0-9A-Z.]+\\)$", "") + "  (" + value.toString() + ")");
            if (do_update) {
                preference.getSharedPreferences().edit().putString(preference.getKey(), (String) value).apply(); // update prefs now
            }
            return true;
        }
    };

    private static Preference.OnPreferenceChangeListener sBindPreferenceTitleAppendToMacValueListener = new Preference.OnPreferenceChangeListener() {
        @Override
        public boolean onPreferenceChange(Preference preference, Object value) {

            boolean do_update = false;
            // detect not first run
            if (preference.getTitle().toString().contains("(")) {
                do_update = true;
            }
            String title =  preference.getTitle().toString().replaceAll("  \\([a-z0-9A-Z.:]+\\)$", "");
            if (!value.toString().isEmpty())
                title = title + "  (" + value.toString() + ")";
            preference.setTitle(title);
            if (do_update) {
                preference.getSharedPreferences().edit().putString(preference.getKey(), (String) value).apply(); // update prefs now
            }
            return true;
        }
    };



    private static String format_carb_ratio(String oldValue, String newValue) {
        return oldValue.replaceAll(" \\(.*\\)$", "") + "  (" + newValue + "g per Unit)";
    }

    private static String format_carb_absorption_rate(String oldValue, String newValue) {
        return oldValue.replaceAll(" \\(.*\\)$", "") + "  (" + newValue + "g per hour)";
    }

    private static String format_insulin_sensitivity(String oldValue, String newValue) {
        try {
            return oldValue.replaceAll("  \\(.*\\)$", "") + "  (" + newValue + " " + static_units + " per U)";
        } catch (Exception e) {
            return "ERROR - Invalid number";
        }
    }

    /*private static void do_format_insulin_sensitivity(Preference preference, SharedPreferences prefs, boolean from_change, String newValue) {
        if (newValue == null) {
            newValue = prefs.getString("profile_insulin_sensitivity_default", "54");
        }
        try {
            Profile.setSensitivityDefault(Double.parseDouble(newValue));
        } catch (Exception e) {
            Log.e(TAG, "Invalid insulin sensitivity: " + newValue);
        }

        EditTextPreference thispref = (EditTextPreference) preference;
                thispref.setText(newValue);
        if (from_change) {
            preference.getSharedPreferences().edit().putString("profile_insulin_sensitivitiy", newValue);
        }

        preference.setTitle(format_insulin_sensitivity(preference.getTitle().toString(), newValue));
    }*/


    private static void bindPreferenceSummaryToValue(Preference preference) {
        try {
            preference.setOnPreferenceChangeListener(sBindPreferenceSummaryToValueListener);
            sBindPreferenceSummaryToValueListener.onPreferenceChange(preference,
                    PreferenceManager
                            .getDefaultSharedPreferences(preference.getContext())
                            .getString(preference.getKey(), ""));
        } catch (Exception e) {
            Log.e(TAG, "Got exception binding preference summary: " + e.toString());
        }
    }

    private static void bindPreferenceTitleAppendToValueUpdateChannel(Preference preference) {
        try {
            preference.setOnPreferenceChangeListener(sBindPreferenceTitleAppendToValueListenerUpdateChannel);
            sBindPreferenceTitleAppendToValueListenerUpdateChannel.onPreferenceChange(preference,
                    PreferenceManager
                            .getDefaultSharedPreferences(preference.getContext())
                            .getString(preference.getKey(), ""));
        } catch (Exception e) {
            Log.e(TAG, "Got exception binding preference title: " + e.toString());
        }
    }

    private static void bindPreferenceTitleAppendToStringValue(Preference preference) {
        try {
            preference.setOnPreferenceChangeListener(sBindPreferenceTitleAppendToStringValueListener);
            sBindPreferenceTitleAppendToStringValueListener.onPreferenceChange(preference,
                    PreferenceManager
                            .getDefaultSharedPreferences(preference.getContext())
                            .getString(preference.getKey(), ""));
        } catch (Exception e) {
            Log.e(TAG, "Got exception binding preference title: " + e.toString());
        }
    }

    private static void bindPreferenceTitleAppendToMacValue(Preference preference) {
        try {
            preference.setOnPreferenceChangeListener(sBindPreferenceTitleAppendToMacValueListener);
            sBindPreferenceTitleAppendToMacValueListener.onPreferenceChange(preference,
                    PreferenceManager
                            .getDefaultSharedPreferences(preference.getContext())
                            .getString(preference.getKey(), ""));
        } catch (Exception e) {
            Log.e(TAG, "Got exception binding preference title: " + e.toString());
        }
    }


    private static void bindPreferenceTitleAppendToIntegerValue(Preference preference) {
        try {
            preference.setOnPreferenceChangeListener(sBindPreferenceTitleAppendToIntegerValueListener);
            sBindPreferenceTitleAppendToIntegerValueListener.onPreferenceChange(preference,
                    PreferenceManager
                            .getDefaultSharedPreferences(preference.getContext())
                            .getInt(preference.getKey(), 0));
        } catch (Exception e) {
            Log.e(TAG, "Got exception binding preference title: " + e.toString());
        }
    }

    private static void bindPreferenceTitleAppendToIntegerValueFromLogSlider(Preference preference, NamedSliderProcessor ref, String name, boolean unitize) {

        final Preference.OnPreferenceChangeListener listener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object value) {

                boolean do_update = false;
                // detect not first run
                if (preference.getTitle().toString().contains("(")) {
                    do_update = true;
                }
                final int result = ref.interpolate(name, (int)value);

                preference.setTitle(preference.getTitle().toString().replaceAll("  \\([a-z0-9A-Z \\.]+\\)$", "") + "  (" + (unitize ? BgGraphBuilder.unitized_string_static_no_interpretation_short(result) : result) + ")");
                if (do_update) {
                    preference.getSharedPreferences().edit().putInt(preference.getKey(), (int) value).apply(); // update prefs now
                }
                return true;
            }
        };

        try {
            preference.setOnPreferenceChangeListener(listener);
            listener.onPreferenceChange(preference,
                    PreferenceManager
                            .getDefaultSharedPreferences(preference.getContext())
                            .getInt(preference.getKey(), 0));
        } catch (Exception e) {
            Log.e(TAG, "Got exception binding preference title: " + e.toString());
        }
    }

    private static void bindPreferenceSummaryAppendToIntegerValueFromLogSlider(Preference preference, NamedSliderProcessor ref, String name, boolean unitize) {

        final Preference.OnPreferenceChangeListener listener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object value) {

                boolean do_update = false;
                // detect not first run
                if (preference.getSummary().toString().contains("(")) {
                    do_update = true;
                }
                final int result = ref.interpolate(name, (int)value);

                preference.setSummary(preference.getSummary().toString().replaceAll("  \\([a-z0-9A-Z \\.]+\\)$", "") + "  (" + (unitize ? BgGraphBuilder.unitized_string_static_no_interpretation_short(result) : result) + ")");
                if (do_update) {
                    preference.getSharedPreferences().edit().putInt(preference.getKey(), (int) value).apply(); // update prefs now
                }
                return true;
            }
        };

        try {
            preference.setOnPreferenceChangeListener(listener);
            listener.onPreferenceChange(preference,
                    PreferenceManager
                            .getDefaultSharedPreferences(preference.getContext())
                            .getInt(preference.getKey(), 0));
        } catch (Exception e) {
            Log.e(TAG, "Got exception binding preference summary: " + e.toString());
        }
    }


    private static void bindPreferenceSummaryToValueAndEnsureNumeric(Preference preference) {
        preference.setOnPreferenceChangeListener(sBindNumericPreferenceSummaryToValueListener);
        sBindPreferenceSummaryToValueListener.onPreferenceChange(preference,
                PreferenceManager
                        .getDefaultSharedPreferences(preference.getContext())
                        .getString(preference.getKey(), ""));
    }

    private static void bindPreferenceSummaryToUnitizedValueAndEnsureNumeric(Preference preference) { // Use this to show the value as well as the corresponding glucose unit as the summary, and reject out-of-range inputs
        preference.setOnPreferenceChangeListener(sBindNumericUnitizedPreferenceSummaryToValueListener);
        sBindNumericUnitizedPreferenceSummaryToValueListener.onPreferenceChange(preference,
                PreferenceManager
                        .getDefaultSharedPreferences(preference.getContext())
                        .getString(preference.getKey(), ""));
    }

    private static void bindPreferenceSummaryToValueAndWarnIfMuted(final Activity activity, final Preference preference) { // Volume profile summary and mute alert warning
        bindPreferenceSummaryToValue(preference);
        if (preference == null) return;
        preference.setOnPreferenceChangeListener((pref, newValue) -> {
            final String value = String.valueOf(newValue);
            if (!"Silent".equals(value) && !"vibrate only".equals(value)) {
                return sBindPreferenceSummaryToValueListener.onPreferenceChange(pref, newValue);
            }
            GenericConfirmDialog.show(activity, xdrip.gs(R.string.alert_volume_profile), xdrip.gs(R.string.volume_profile_will_be_muted,
                    xdrip.gs(R.string.volume_profile_silent),
                    xdrip.gs(R.string.volume_profile_vibrate_only),
                    xdrip.gs(R.string.override_silent_mode)), () -> {
                ((ListPreference) pref).setValue(value);
                sBindPreferenceSummaryToValueListener.onPreferenceChange(pref, value);
            });
            return false;   // defer the save to the confirm callback
        });
    }

    public static void applyPrefSettingRange(String pref_key, String def, Double min, Double max) { // Correct a preference glucose setting if the value is out of range
        val notificationId = OUT_OF_RANGE_GLUCOSE_ENTRY_ID;
        String mySettingString = Pref.getString(pref_key, def);
        final boolean doMgdl = (Pref.getString("units", "mgdl").equals("mgdl"));
        double mySettingMgdl = doMgdl ? tolerantParseDouble(mySettingString) : tolerantParseDouble(mySettingString) * Constants.MMOLL_TO_MGDL; // The preference value in mg/dL
        if (mySettingMgdl > max) { // If the preference value is greater than max
            if (!doMgdl && mySettingString.equals(def)) { // If the setting value in mmol/L is the same as the default, which is in mg/dL, we correct the value next.
                // This will only happen if user has chosen mmol/L and updates to a version that has a new preference setting with default in mg/dL
                UserError.Log.d(TAG, "Setting  " + pref_key + "  to default converted to mmol/L");
                Pref.setString(pref_key, JoH.qs(tolerantParseDouble(def) * Constants.MGDL_TO_MMOLL, 1)); // Set the preference to the default value converted to mmol/L
            } else { // The preference has been set to a value greater than the max allowed.  Let's fix it and notify.
                // This will only happen if user has entered a preference setting value out of range before the listener range limit update has been merged.
                mySettingString = doMgdl ? max + "" : JoH.qs(max * Constants.MGDL_TO_MMOLL, 1) + "";
                Pref.setString(pref_key, mySettingString); // Set the preference to max
                UserError.Log.uel(TAG, xdrip.gs(R.string.pref_was_greater_than_max, pref_key)); // Inform the user that xDrip is changing the setting value
                showNotification(pref_key, xdrip.gs(R.string.setting_pref_to_max), null, notificationId, null, false, false, null, null, null, true);
            }
        } else if (mySettingMgdl < min) { // If the preference value is less than min, correct it and notify.
            // This will only happen if user has entered a preference setting value out of range before the listener range limit update has been merged.
            mySettingString = doMgdl ? min + "" : JoH.qs(min * Constants.MGDL_TO_MMOLL, 1) + "";
            Pref.setString(pref_key, mySettingString); // Set the preference to min
            UserError.Log.uel(TAG, xdrip.gs(R.string.pref_was_less_than_min, pref_key)); // Inform the user that xDrip is changing the setting value
            showNotification(pref_key, xdrip.gs(R.string.setting_pref_to_min), null, notificationId, null, false, false, null, null, null, true);

        }
    }

    @RequiredArgsConstructor
    public static class AllPrefsFragment extends PreferenceFragmentCompat {

        /** androidx's tag for a setting's dialog, which it checks to open only one at a time. */
        private static final String DIALOG_TAG = "androidx.preference.PreferenceFragment.DIALOG";
        private static final int RC_RINGTONE = 0x5E7;

        final String jumpTo;
        /** The NFC settings {@link #show_nfc_settings_for} can take off the screen, kept to put them back. */
        private final Map<String, Preference> nfcSettingsByKey = new HashMap<>();
        /** Opens nested screens in this page's list, keeping the whole tree live. */
        final SubScreenNavigator navigator = new SubScreenNavigator(this, this::onCreateAdapter);
        /** The sound setting whose picker is open. */
        private String ringtoneKey;

        @Setter
        Preferences parent;
        SharedPreferences prefs;
        SearchConfiguration searchConfiguration;

        public LockScreenWallPaper.PrefListener lockListener = new LockScreenWallPaper.PrefListener();
        private Preference miband2_screen;
        private Preference miband3_4_screen;
        private Preference miband_send_readings_as_notification;
        private Preference miband_authkey;
        private Preference miband_nightmode_category;
        private Preference miband_nightmode_interval;
        private Preference miband_graph_category;

        // default constructor is required in addition on some platforms
        public AllPrefsFragment() {
            this(null);
        }

        private void setSummary(String pref_name) {
     /*       try {
                // is there a cleaner way to bind these values when setting programatically?
                final String pref_val = this.prefs.getString(pref_name, "");
                findPreference(pref_name).setSummary(pref_val);
                EditTextPreference thispref = (EditTextPreference) findPreference(pref_name);
                thispref.setText(pref_val);
            } catch (Exception e) {
                Log.e(TAG, "Exception during setSummary: " + e.toString());
            }
            */
            setSummary_static(this, pref_name);
        }

        private static void setSummary_static(AllPrefsFragment allPrefsFragment, String pref_name) {
            try {
                // is there a cleaner way to bind these values when setting programatically?
                final String pref_val = allPrefsFragment.prefs.getString(pref_name, "");
                allPrefsFragment.findPreference(pref_name).setSummary(pref_val);
                EditTextPreference thispref = (EditTextPreference) allPrefsFragment.findPreference(pref_name);
                thispref.setText(pref_val);
            } catch (Exception e) {
                Log.e(TAG, "Exception during setSummary: " + e.toString());
            }
        }



        @SuppressLint("ApplySharedPref")
        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            this.prefs = PreferenceManager.getDefaultSharedPreferences(getActivity());
            final DexCollectionType collectionType = DexCollectionType.getType(this.prefs.getString("dex_collection_method", "BluetoothWixel"));

            static_units = this.prefs.getString("units", "mgdl");
            addPreferencesFromResource(R.xml.pref_license);
            addPreferencesFromResource(R.xml.pref_general);
            bindPreferenceSummaryToValueAndEnsureNumeric(findPreference("highValue"));
            bindPreferenceSummaryToValueAndEnsureNumeric(findPreference("lowValue"));
            units_pref = findPreference("units");
            bindPreferenceSummaryToValue(units_pref);

            addPreferencesFromResource(R.xml.pref_notifications);
            bindPreferenceSummaryToValueAndWarnIfMuted(getActivity(), findPreference("bg_alert_profile"));

            bindPreferenceSummaryToValue(findPreference("calibration_notification_sound"));
            bindPreferenceSummaryToValueAndEnsureNumeric(findPreference("calibration_snooze"));
            bindPreferenceSummaryToValueAndEnsureNumeric(findPreference("bg_unclear_readings_minutes"));
            bindPreferenceSummaryToValueAndEnsureNumeric(findPreference("disable_alerts_stale_data_minutes"));
            bindPreferenceSummaryToValue(findPreference("falling_bg_val"));
            bindPreferenceSummaryToValue(findPreference("rising_bg_val"));
            bindPreferenceSummaryToValue(findPreference("other_alerts_sound"));
            bindPreferenceSummaryToUnitizedValueAndEnsureNumeric(findPreference("persistent_high_threshold"));
            bindPreferenceSummaryToUnitizedValueAndEnsureNumeric(findPreference("forecast_low_threshold"));

            addPreferencesFromResource(R.xml.pref_data_source);

            addPreferencesFromResource(R.xml.pref_data_sync);
            setupBarcodeConfigScanner();
            setupBarcodeShareScanner();
            setupQrFromFile();
            bindPreferenceSummaryToValue(findPreference("cloud_storage_mongodb_uri"));
            bindPreferenceSummaryToValue(findPreference("cloud_storage_mongodb_collection"));
            bindPreferenceSummaryToValue(findPreference("cloud_storage_mongodb_device_status_collection"));

            final Preference nocturneConnectPref = findPreference("nocturne_connect");
            if (nocturneConnectPref != null) {
                nocturneConnectPref.setOnPreferenceClickListener(preference -> {
                    NocturneConnectHelper.startConnectFlow(getActivity());
                    return true;
                });
            }
            final Preference nocturneUrlPref = findPreference("nocturne_instance_url");
            if (nocturneUrlPref != null) {
                bindPreferenceSummaryToValue(nocturneUrlPref);
            }

            addPreferencesFromResource(R.xml.pref_advanced_settings);
            addPreferencesFromResource(R.xml.xdrip_plus_prefs);
            bindEditTextAttributes();

            bindPreferenceSummaryToValue(findPreference("persistent_high_threshold_mins"));
            bindPreferenceSummaryToValue(findPreference("persistent_high_repeat_mins"));

            bindPreferenceTitleAppendToValueUpdateChannel(findPreference("update_channel"));



            profile_insulin_sensitivity_default = findPreference("profile_insulin_sensitivity_default");
            profile_carb_ratio_default = findPreference("profile_carb_ratio_default");
            refreshProfileRatios();

            nfc_expiry_days = findPreference("nfc_expiry_days");
            locale_choice = (ListPreference) findPreference("forced_language");
            force_english = findPreference("force_english");


            update_force_english_title("");
            force_english.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                                                            @Override
                                                            public boolean onPreferenceChange(Preference preference, Object newValue) {
                                                                prefs.edit().putBoolean("force_english", (boolean) newValue).commit();
                                                                SdcardImportExport.hardReset();
                                                                return true;
                                                            }
                                                        }
            );
            locale_choice.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                                                            @Override
                                                            public boolean onPreferenceChange(Preference preference, Object newValue) {
                                                                prefs.edit().putString("forced_language", (String) newValue).commit();
                                                                update_force_english_title((String)newValue);
                                                                if (prefs.getBoolean("force_english", false)) {
                                                                    SdcardImportExport.hardReset();
                                                                }
                                                                return true;
                                                            }
                                                        }
            );

            findPreference("disable_all_sync").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    prefs.edit().putBoolean("disable_all_sync", (boolean) newValue).commit();
                    SdcardImportExport.hardReset();
                    return true;
                }

            });

            // this gets cached in a static final field at the moment so needs hard reset
            findPreference("g5-battery-warning-level").setOnPreferenceChangeListener((preference, newValue) -> {
                prefs.edit().putString("g5-battery-warning-level", (String) newValue).commit();
                G5BaseService.resetTransmitterBatteryStatus();
                SdcardImportExport.hardReset();
                return true;
            });

            try {
                final Activity activity = this.getActivity();
                findPreference("lefun_option_call_notifications").setOnPreferenceChangeListener((preference, newValue) -> {
                    prefs.edit().putBoolean("lefun_option_call_notifications", (Boolean) newValue).apply();
                    IncomingCallsReceiver.checkPermission(activity);
                    return true;
                });
            } catch (Exception e) {
                //
            }

            try {
                miband2_screen = findPreference("miband2_screen");
                miband3_4_screen = findPreference("miband3_4_screen");
                miband_graph_category = findPreference("miband_graph_category");
                miband_send_readings_as_notification = findPreference(MiBandEntry.PREF_MIBAND_SEND_READINGS_AS_NOTIFICATION);
                miband_authkey = findPreference(MiBandEntry.PREF_MIBAND_AUTH_KEY);
                miband_nightmode_category = findPreference("miband_nightmode_category");
                miband_nightmode_interval = findPreference(MiBandEntry.PREF_MIBAND_NIGHTMODE_INTERVAL);

                miband_nightmode_interval.setOnPreferenceChangeListener(MiBandEntry.sBindMibandPreferenceChangeListener);
                MiBandEntry.sBindMibandPreferenceChangeListener.onPreferenceChange(miband_nightmode_interval,
                        PreferenceManager
                                .getDefaultSharedPreferences(miband_nightmode_interval.getContext())
                                .getInt(miband_nightmode_interval.getKey(), -1));

                findPreference(MiBandEntry.PREF_CALL_ALERTS).setOnPreferenceChangeListener((preference, newValue) -> {
                    IncomingCallsReceiver.checkPermission(this.getActivity());
                    return true;
                });

                findPreference(MiBandEntry.PREF_MIBAND_ENABLED).setOnPreferenceChangeListener((preference, newValue) -> {
                    if ((Boolean) newValue) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && (boolean) newValue) {
                            LocationHelper.requestLocationForBluetooth((Activity) preference.getContext());
                        }
                        checkReadPermission(this.getActivity());
                    }
                    return true;
                });

                updateMiBandScreen();

                bindPreferenceTitleAppendToMacValue(findPreference(MiBandEntry.PREF_MIBAND_MAC));

                findPreference(MiBandEntry.PREF_MIBAND_UPDATE_BG).setOnPreferenceClickListener(preference -> {
                    updateMiBandBG(preference.getContext());
                    return true;
                });

                if (!Home.get_engineering_mode()){
                    PreferenceScreen settings = (PreferenceScreen) findPreference(MiBandEntry.PREF_MIBAND_SETTINGS);
                    settings.removePreference(findPreference("debug_miband4"));
                }

            } catch (Exception e) {
                //
            }

            try {
                final Activity activity = this.getActivity();
                findPreference("bluejay_option_call_notifications").setOnPreferenceChangeListener((preference, newValue) -> {
                    prefs.edit().putBoolean("bluejay_option_call_notifications", (Boolean) newValue).apply();
                    IncomingCallsReceiver.checkPermission(activity);
                    return true;
                });
            } catch (Exception e) {
                //
            }


            final Preference profile_carb_absorption_default = findPreference("profile_carb_absorption_default");
            profile_carb_absorption_default.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    if (!isNumeric(newValue.toString())) {
                        return false;
                    }
                    preference.setTitle(format_carb_absorption_rate(preference.getTitle().toString(), newValue.toString()));
                    Profile.reloadPreferences(AllPrefsFragment.this.prefs);
                    Home.staticRefreshBGCharts();
                    return true;
                }
            });

            profile_carb_absorption_default.setTitle(format_carb_absorption_rate(profile_carb_absorption_default.getTitle().toString(), this.prefs.getString("profile_carb_absorption_default", "")));


            final Preference crash_reports = findPreference("enable_crashlytics");
            crash_reports.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    Toast.makeText(preference.getContext(),
                            "Crash Setting takes effect on next restart", Toast.LENGTH_LONG).show();
                    return true;
                }
            });

            bindTTSListener();
            final Preference collectionMethod = findPreference("dex_collection_method");
            final Preference runInForeground = findPreference("run_service_in_foreground");
            final Preference g5nonraw = findPreference("g5_non_raw_method");
            final Preference wifiRecievers = findPreference("wifi_recievers_addresses");
            final Preference predictiveBG = findPreference("predictive_bg");
            final Preference interpretRaw = findPreference("interpret_raw");
            final Preference bfappid = findPreference("bugfender_appid");
            final Preference nfcSettings = findPreference("xdrip_plus_nfc_settings");
            final Preference bluereadersettings = findPreference("xdrip_blueReader_advanced_settings");
            final Preference libre2settings = findPreference("xdrip_libre2_advanced_settings");
            //DexCollectionType collectionType = DexCollectionType.getType(findPreference("dex_collection_method").)

            final ListPreference currentCalibrationPlugin = (ListPreference)findPreference("current_calibration_plugin");
            final PreferenceCategory collectionCategory = (PreferenceCategory) findPreference("collection_category");

            final Preference shareKey = findPreference("share_key");
            shareKey.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    AllPrefsFragment.this.prefs.edit().remove("dexcom_share_session_id").apply();
                    return true;
                }
            });

            Preference.OnPreferenceChangeListener shareTokenResettingListener = new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    AllPrefsFragment.this.prefs.edit().remove("dexcom_share_session_id").apply();
                    return true;
                }
            };

            final Preference sharePassword = findPreference("dexcom_account_password");
            sharePassword.setOnPreferenceChangeListener(shareTokenResettingListener);
            final Preference shareAccountName = findPreference("dexcom_account_name");
            shareAccountName.setOnPreferenceChangeListener(shareTokenResettingListener);

            final Preference tidepoolTestLogin = findPreference("tidepool_test_login");
            tidepoolTestLogin.setOnPreferenceClickListener(preference -> {
                Inevitable.task("tidepool-upload", 200, AuthFlowOut::doTidePoolInitialLogin);
                return false;
            });

            try {
                final Preference tidePoolType = findPreference("tidepool_dev_servers");
                tidePoolType.setOnPreferenceChangeListener((preference, newValue) -> {
                    TidepoolUploader.resetInstance();
                    return true;
                });
                findPreference("tidepool_username")
                        .setOnPreferenceChangeListener((preference, newValue) -> {
                            TidepoolUploader.resetInstance();
                            if (!newValue.equals(Pref.getStringDefaultBlank("tidepool_username"))) {
                                Pref.setString("tidepool_username", (String) newValue);
                                AuthFlowOut.doTidePoolInitialLogin(true);
                            }
                            return true;
                        });
                findPreference("tidepool_password")
                        .setOnPreferenceChangeListener((preference, newValue) -> {
                            TidepoolUploader.resetInstance();
                            AuthFlowOut.doTidePoolInitialLogin(true);
                            return true;
                        });
            } catch (Exception e) {
                UserError.Log.e(TAG,"Could not attach listener for tidepool prefs: " + e);
            }


            final Preference nsFollowDownload = findPreference("nsfollow_download_treatments_screen");
            final Preference nsFollowUrl = findPreference("nsfollow_url");
            final Preference nsFollowSamplePeriod = findPreference("nsfollow_sample_period_in_minutes"); // Show the Nightscout follow sample period setting only when NS follow is the data source
            final Preference nsFollowLag = findPreference("nsfollow_lag"); // Show the Nightscout follow wake delay setting only when NS follow is the data source
            try {
                nsFollowUrl.setOnPreferenceChangeListener((preference, newValue) -> {
                    NightscoutFollow.resetInstance();
                    return true;
                });
            } catch (Exception e) {
                //
            }

            final Preference uiBasedExcList = findPreference("uibased_exclusion_list_screen");

            final Preference shFollowUser = findPreference("shfollow_user");
            final Preference shFollowPass = findPreference("shfollow_pass");
            final Preference shFollowServerUS = findPreference("dex_share_us_acct");

            if (collectionType == DexCollectionType.SHFollow) {
                final Preference.OnPreferenceChangeListener shFollowListener = new Preference.OnPreferenceChangeListener() {
                    @Override
                    public boolean onPreferenceChange(Preference preference, Object newValue) {
                        ShareFollowService.resetInstanceAndInvalidateSession();
                        CollectionServiceStarter.restartCollectionServiceBackground();
                        return true;
                    }
                };

                try {
                    shFollowUser.setOnPreferenceChangeListener(shFollowListener);
                    shFollowPass.setOnPreferenceChangeListener(shFollowListener);
                    shFollowServerUS.setOnPreferenceChangeListener(shFollowListener);
                } catch (Exception e) {
                    //
                }

            } else {
                try {
                    collectionCategory.removePreference(shFollowUser);
                    collectionCategory.removePreference(shFollowPass);
                    collectionCategory.removePreference(shFollowServerUS);
                } catch (Exception e) {
                    //
                }
            }

            final Preference xSyncFollowChime = findPreference("follower_chime");


            if (collectionType != DexCollectionType.WebFollow) {
                try {
                    final Preference webfollow = findPreference("xdrip_plus_web_follow_settings");
                    collectionCategory.removePreference(webfollow);
                } catch (Exception e) {
                    //
                }
            }

            //CareLink Follow preferences
            //final Preference carelinkFollowUser = findPreference("clfollow_user");
            //final Preference carelinkFollowPass = findPreference("clfollow_pass");
            final Preference carelinkFollowCountry = findPreference("clfollow_country");
            final Preference carelinkFollowPatient = findPreference("clfollow_patient");
            final Preference carelinkFollowLogin = findPreference("clfollow_login");
            final Preference carelinkFollowGracePeriod = findPreference("clfollow_grace_period");
            final Preference carelinkFollowMissedPollInterval = findPreference("clfollow_missed_poll_interval");
            final Preference carelinkFollowDownloadFingerBGs = findPreference("clfollow_download_finger_bgs");
            final Preference carelinkFollowDownloadBoluses = findPreference("clfollow_download_boluses");
            final Preference carelinkFollowDownloadMeals = findPreference("clfollow_download_meals");
            final Preference carelinkFollowDownloadNotifications = findPreference("clfollow_download_notifications");
            //Add CL prefs for CLFollower
            if (collectionType == DexCollectionType.CLFollow) {
                //Add CL prefs
                //collectionCategory.addPreference(carelinkFollowUser);
                //collectionCategory.addPreference(carelinkFollowPass);
                PreferenceGroups.add(collectionCategory, carelinkFollowCountry);
                PreferenceGroups.add(collectionCategory, carelinkFollowPatient);
                PreferenceGroups.add(collectionCategory, carelinkFollowLogin);
                PreferenceGroups.add(collectionCategory, carelinkFollowGracePeriod);
                PreferenceGroups.add(collectionCategory, carelinkFollowMissedPollInterval);
                PreferenceGroups.add(collectionCategory, carelinkFollowDownloadFingerBGs);
                PreferenceGroups.add(collectionCategory, carelinkFollowDownloadBoluses);
                PreferenceGroups.add(collectionCategory, carelinkFollowDownloadMeals);
                PreferenceGroups.add(collectionCategory, carelinkFollowDownloadNotifications);
                //Create prefChange handler
                final Preference.OnPreferenceChangeListener carelinkFollowListener = new Preference.OnPreferenceChangeListener() {
                    @Override
                    public boolean onPreferenceChange(Preference preference, Object newValue) {
                        CareLinkFollowService.resetInstanceAndInvalidateSession();
                        CollectionServiceStarter.restartCollectionServiceBackground();
                        return true;
                    }
                };
                //Pref click handler for Login
                final Preference.OnPreferenceClickListener carelinkLoginListener = new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        new Thread() {
                            public void run() {
                                try {
                                    String country = Pref.getString("clfollow_country", "").toLowerCase();
                                    if (country.equals("")) {
                                        JoH.static_toast(preference.getContext(), xdrip.gs(R.string.carelink_auth_country_required), Toast.LENGTH_LONG);
                                    } else {
                                        CareLinkAuthenticator authenticator = new CareLinkAuthenticator(country, CareLinkCredentialStore.getInstance());
                                        if (authenticator.authenticate(getActivity(), CareLinkAuthType.MobileApp)) {
                                            JoH.static_toast(preference.getContext(), xdrip.gs(R.string.carelink_auth_status_authenticated), Toast.LENGTH_LONG);
                                            CareLinkFollowService.resetInstanceAndInvalidateSession();
                                            CollectionServiceStarter.restartCollectionServiceBackground();
                                        }
                                        else {
                                            JoH.static_toast(preference.getContext(), xdrip.gs(R.string.carelink_auth_status_not_authenticated), Toast.LENGTH_LONG);
                                        }
                                    }
                                } catch (InterruptedException e) {

                                }
                            }
                        }.start();

                        return true;
                    }
                };
                //Register preference handlers
                try {
                    //carelinkFollowUser.setOnPreferenceChangeListener(carelinkFollowListener);
                    //carelinkFollowPass.setOnPreferenceChangeListener(carelinkFollowListener);
                    carelinkFollowCountry.setOnPreferenceChangeListener(carelinkFollowListener);
                    carelinkFollowPatient.setOnPreferenceChangeListener(carelinkFollowListener);
                    carelinkFollowLogin.setOnPreferenceClickListener(carelinkLoginListener);
                    //carelinkFollowGracePeriod.setOnPreferenceChangeListener(carelinkFollowListener);
                    //carelinkFollowMissedPollInterval.setOnPreferenceChangeListener(carelinkFollowListener);
                } catch (Exception e) {
                    //
                }
            //Remove CL prefs for NON CLFollower
            } else {
                try {
                    //collectionCategory.removePreference(carelinkFollowUser);
                    //collectionCategory.removePreference(carelinkFollowPass);
                    collectionCategory.removePreference(carelinkFollowCountry);
                    collectionCategory.removePreference(carelinkFollowPatient);
                    collectionCategory.removePreference(carelinkFollowLogin);
                    collectionCategory.removePreference(carelinkFollowGracePeriod);
                    collectionCategory.removePreference(carelinkFollowMissedPollInterval);
                    collectionCategory.removePreference(carelinkFollowDownloadFingerBGs);
                    collectionCategory.removePreference(carelinkFollowDownloadBoluses);
                    collectionCategory.removePreference(carelinkFollowDownloadMeals);
                    collectionCategory.removePreference(carelinkFollowDownloadNotifications);
                } catch (Exception e) {
                    //
                }
            }

            final Preference inpen_enabled = findPreference("inpen_enabled");
            try {
                inpen_enabled.setOnPreferenceChangeListener((preference, newValue) -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && (boolean) newValue) {
                        LocationHelper.requestLocationForBluetooth((Activity) preference.getContext()); // double check!
                    }
                    InPenEntry.startWithRefresh();
                    return true;
                });
            } catch (Exception e) {
                //
            }



            final Preference scanShare = findPreference("scan_share2_barcode");
            final EditTextPreference transmitterId = (EditTextPreference) findPreference("dex_txid");
           // final Preference closeGatt = findPreference("close_gatt_on_ble_disconnect");

            final Preference pebbleSync2 = findPreference("broadcast_to_pebble_type");
            final Preference pebbleSync1 = findPreference("broadcast_to_pebble");

            // Pebble Trend - START
            final Preference watchIntegration = findPreference("watch_integration");
            final PreferenceCategory watchCategory = (PreferenceCategory) findPreference("pebble_integration");
            //final ListPreference pebbleType = (ListPreference) findPreference("watch_integration");
            final Preference pebbleTrend = findPreference("pebble_display_trend");
            final Preference pebbleFilteredLine = findPreference("pebble_filtered_line");
            final Preference pebbleHighLine = findPreference("pebble_high_line");
            final Preference pebbleLowLine = findPreference("pebble_low_line");
            final Preference pebbleTrendPeriod = findPreference("pebble_trend_period");
            final Preference pebbleDelta = findPreference("pebble_show_delta");
            final Preference pebbleDeltaUnits = findPreference("pebble_show_delta_units");
            final Preference pebbleShowArrows = findPreference("pebble_show_arrows");
            final Preference pebbleVibrateNoSignal = findPreference("pebble_vibrate_no_signal");
            final Preference pebbleVibrateNoBluetooth = findPreference("pebble_vibrate_no_bluetooth");
            final Preference pebbleTinyDots = findPreference("pebble_tiny_dots");
            final EditTextPreference pebbleSpecialValue = (EditTextPreference) findPreference("pebble_special_value");
            bindPreferenceSummaryToValueAndEnsureNumeric(pebbleSpecialValue);
            final Preference pebbleSpecialText = findPreference("pebble_special_text");
            bindPreferenceSummaryToValue(pebbleSpecialText);
            // Pebble Trend - END

            bindPreferenceSummaryToValue(findPreference("node_wearG5"));//KS
            bindPreferenceSummaryToValue(findPreference("wear_logs_prefix"));
            bindPreferenceSummaryToValue(findPreference("disable_wearG5_on_missedreadings_level"));

            try {
                final Preference blueJayScreenTimeout = findPreference("bluejay_screen_timeout");
                BlueJayAdapter.sBindPreferenceTitleAppendToBlueJayTimeoutValueListener.onPreferenceChange(blueJayScreenTimeout,
                        PreferenceManager
                                .getDefaultSharedPreferences(blueJayScreenTimeout.getContext())
                                .getInt(blueJayScreenTimeout.getKey(), -1));
                blueJayScreenTimeout.setOnPreferenceChangeListener(BlueJayAdapter.sBindPreferenceTitleAppendToBlueJayTimeoutValueListener);

                findPreference("bluejay_run_as_phone_collector").setOnPreferenceChangeListener(BlueJayAdapter.changeToPhoneSlotListener);
                findPreference("bluejay_run_phone_collector").setOnPreferenceChangeListener(BlueJayAdapter.changeToPhoneCollectorListener);

            } catch (Exception e) {
                //
            }

            final Preference useCustomSyncKey = findPreference("use_custom_sync_key");
            final Preference CustomSyncKey = findPreference("custom_sync_key");

            final PreferenceCategory flairCategory = (PreferenceCategory) findPreference("xdrip_plus_display_colorset9_android5plus");
            //final PreferenceScreen updateScreen = (PreferenceScreen) findPreference("xdrip_plus_update_settings");
            final PreferenceScreen loggingScreen = (PreferenceScreen) findPreference("xdrip_logging_adv_settings");
            final PreferenceScreen motionScreen = (PreferenceScreen) findPreference("xdrip_plus_motion_settings");
            final PreferenceScreen nfcScreen = (PreferenceScreen) findPreference("xdrip_plus_nfc_settings");
            final PreferenceCategory otherCategory = (PreferenceCategory) findPreference("other_category");
            final PreferenceScreen calibrationAlertsScreen = (PreferenceScreen) findPreference("calibration_alerts_screen");
            final PreferenceCategory alertsCategory = (PreferenceCategory) findPreference("alerts_category");
            final Preference disableAlertsStaleDataMinutes = findPreference("disable_alerts_stale_data_minutes");
            final PreferenceScreen calibrationSettingsScreen = (PreferenceScreen) findPreference("xdrip_plus_calibration_settings");
            final PreferenceScreen colorScreen = (PreferenceScreen) findPreference("xdrip_plus_color_settings");
            final Preference old_school_calibration_mode = findPreference("old_school_calibration_mode");
            final Preference extraTagsForLogs = findPreference("extra_tags_for_logging");
            final Preference enableBF = findPreference("enable_bugfender");
            final PreferenceCategory displayCategory = (PreferenceCategory) findPreference("xdrip_plus_display_category");


            lockListener.setSummaryPreference(findPreference("pick_numberwall_start"));

            final Preference enableAmazfit = findPreference("pref_amazfit_enable_key");


            enableAmazfit.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
               @Override
               public boolean onPreferenceChange(Preference preference, Object newValue) {
                  final Context context = preference.getContext();
                  Boolean enabled = (boolean) newValue;
                   if (enabled==true) {
                       context.startService(new Intent(context, Amazfitservice.class));

                   }else {
                       context.stopService(new Intent(context, Amazfitservice.class));
                   }

                return true;
                }
            });

            // TODO build list of preferences to cause wear refresh from list
            findPreference("wear_sync").setOnPreferenceChangeListener((preference, newValue) -> {
                        WatchUpdaterService.startSelf();
                        return true;
                    }
            );

            // TODO build list of preferences to cause wear refresh from list
            findPreference("use_wear_heartrate").setOnPreferenceChangeListener((preference, newValue) -> {
                        WatchUpdaterService.startSelf();
                        return true;
                    }
            );

            findPreference("bluetooth_meter_enabled").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    if ((boolean) newValue) {
                        if (preference.getSharedPreferences().getString("selected_bluetooth_meter_address", "").length() > 5) {
                            BluetoothGlucoseMeter.start_service("auto");
                        } else {
                            return false;
                        }
                    } else {
                        BluetoothGlucoseMeter.stop_service();
                    }
                    return true;
                }
            });

            findPreference("scan_and_pair_meter").setSummary(prefs.getString("selected_bluetooth_meter_info", ""));

            findPreference("xdrip_webservice").setOnPreferenceChangeListener((preference, newValue) -> {
                preference.getSharedPreferences().edit().putBoolean(preference.getKey(), (boolean) newValue).apply(); // write early for method below
                XdripWebService.immortality(); // start or stop service when preference toggled
                return true;
            });

            findPreference("xdrip_webservice_open").setOnPreferenceChangeListener((preference, newValue) -> {
                preference.getSharedPreferences().edit().putBoolean(preference.getKey(), (boolean) newValue).apply(); // write early for method below
                XdripWebService.settingsChanged(); // refresh
                return true;
            });

            findPreference("desert_sync_enabled").setOnPreferenceChangeListener((preference, newValue) -> {
                preference.getSharedPreferences().edit().putBoolean(preference.getKey(), (boolean) newValue).apply(); // write early for method below
                DesertSync.settingsChanged(); // refresh
                return true;
            });



            if (enableBF != null ) enableBF.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                                                                              @Override
                                                                              public boolean onPreferenceChange(Preference preference, Object newValue) {
                                                                                  preference.getSharedPreferences().edit().putBoolean(preference.getKey(),(boolean)newValue).apply();
                                                                                  xdrip.initBF();
                                                                                  return true;
                                                                              }
                                                                          }

            );

            disableAlertsStaleDataMinutes.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    if (!isNumeric(newValue.toString())) {
                        return false;
                    }
                    if ((Integer.parseInt(newValue.toString())) < 10) {
                        Toast.makeText(preference.getContext(),
                                "Value must be at least 10 minutes", Toast.LENGTH_LONG).show();
                        return false;
                    }
                    preference.setSummary(newValue.toString());
                    return true;
                }
            });

            final Preference showShowcase = findPreference("show_showcase");
            showShowcase.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    if ((boolean)newValue)
                    {
                        ShotStateStore.resetAllShots();
                        JoH.static_toast(preference.getContext(),getString(R.string.interface_tips_from_start),Toast.LENGTH_LONG);
                    }
                    return true;
                }
            });




            units_pref.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {

                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {

                    handleUnitsChange(preference, newValue, pFragment);
                   /* try {
                        final Double highVal = Double.parseDouble(AllPrefsFragment.this.prefs.getString("highValue", "0"));
                        final Double lowVal = Double.parseDouble(AllPrefsFragment.this.prefs.getString("lowValue", "0"));
                        final Double default_insulin_sensitivity = Double.parseDouble(AllPrefsFragment.this.prefs.getString("profile_insulin_sensitivity_default", "54"));
                        final Double default_target_glucose = Double.parseDouble(AllPrefsFragment.this.prefs.getString("plus_target_range", "100"));

                        static_units = newValue.toString();
                        if (newValue.toString().equals("mgdl")) {
                            if (highVal < 36) {
                                AllPrefsFragment.this.prefs.edit().putString("highValue", Long.toString(Math.round(highVal * Constants.MMOLL_TO_MGDL))).apply();
                                AllPrefsFragment.this.prefs.edit().putString("profile_insulin_sensitivity_default", Long.toString(Math.round(default_insulin_sensitivity * Constants.MMOLL_TO_MGDL))).apply();
                                AllPrefsFragment.this.prefs.edit().putString("plus_target_range", Long.toString(Math.round(default_target_glucose * Constants.MMOLL_TO_MGDL))).apply();
                                ProfileEditor.convertData(Constants.MMOLL_TO_MGDL);
                                Profile.invalidateProfile();
                              }
                            if (lowVal < 36) {
                                AllPrefsFragment.this.prefs.edit().putString("lowValue", Long.toString(Math.round(lowVal * Constants.MMOLL_TO_MGDL))).apply();
                                AllPrefsFragment.this.prefs.edit().putString("profile_insulin_sensitivity_default", Long.toString(Math.round(default_insulin_sensitivity * Constants.MMOLL_TO_MGDL))).apply();
                                AllPrefsFragment.this.prefs.edit().putString("plus_target_range", Long.toString(Math.round(default_target_glucose * Constants.MMOLL_TO_MGDL))).apply();
                                ProfileEditor.convertData(Constants.MMOLL_TO_MGDL);
                                Profile.invalidateProfile();
                            }

                        } else {
                            if (highVal > 35) {
                                AllPrefsFragment.this.prefs.edit().putString("highValue", JoH.qs(highVal * Constants.MGDL_TO_MMOLL, 1)).apply();
                                AllPrefsFragment.this.prefs.edit().putString("profile_insulin_sensitivity_default", JoH.qs(default_insulin_sensitivity * Constants.MGDL_TO_MMOLL, 2)).apply();
                                AllPrefsFragment.this.prefs.edit().putString("plus_target_range", JoH.qs(default_target_glucose * Constants.MGDL_TO_MMOLL,1)).apply();
                                ProfileEditor.convertData(Constants.MGDL_TO_MMOLL);
                                Profile.invalidateProfile();
                            }
                            if (lowVal > 35) {
                                AllPrefsFragment.this.prefs.edit().putString("lowValue", JoH.qs(lowVal * Constants.MGDL_TO_MMOLL, 1)).apply();
                                AllPrefsFragment.this.prefs.edit().putString("profile_insulin_sensitivity_default", JoH.qs(default_insulin_sensitivity * Constants.MGDL_TO_MMOLL, 2)).apply();
                                AllPrefsFragment.this.prefs.edit().putString("plus_target_range", JoH.qs(default_target_glucose * Constants.MGDL_TO_MMOLL,1)).apply();
                                ProfileEditor.convertData(Constants.MGDL_TO_MMOLL);
                                Profile.invalidateProfile();
                            }
                        }
                        preference.setSummary(newValue.toString());
                        setSummary("highValue");
                        setSummary("lowValue");
                        if (profile_insulin_sensitivity_default != null) {
                            Log.d(TAG, "refreshing profile insulin sensitivity default display");
                            profile_insulin_sensitivity_default.setTitle(format_insulin_sensitivity(profile_insulin_sensitivity_default.getTitle().toString(), ProfileEditor.minMaxSens(ProfileEditor.loadData(false))));

//                            do_format_insulin_sensitivity(profile_insulin_sensitivity_default, AllPrefsFragment.this.prefs, false, null);
                        }
                        Profile.reloadPreferences(AllPrefsFragment.this.prefs);

                    } catch (Exception e) {
                        Log.e(TAG, "Got excepting processing high/low value preferences: " + e.toString());
                    }*/
                    return true;
                }
            });

            // jamorham xDrip+ prefs
            if (this.prefs.getString("custom_sync_key", "").equals("")) {
                this.prefs.edit().putString("custom_sync_key", CipherUtils.getRandomHexKey()).apply();
            }

            bindPreferenceSummaryToValue(findPreference("xplus_insulin_dia"));
            bindPreferenceSummaryToValue(findPreference("xplus_liver_sensitivity"));
            bindPreferenceSummaryToValue(findPreference("xplus_liver_maximpact"));

            bindPreferenceSummaryToValue(findPreference("low_predict_alarm_level"));
            Profile.validateTargetRange();
            bindPreferenceSummaryToValue(findPreference("plus_target_range"));

            useCustomSyncKey.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    Context context = preference.getContext();
                    PlusSyncService.clearandRestartSyncService(context);
                    return true;
                }
            });
            CustomSyncKey.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    preference.setSummary(newValue.toString());
                    Context context = preference.getContext();
                    PlusSyncService.clearandRestartSyncService(context);
                    return true;
                }
            });



            Log.d(TAG, collectionType.name());
            if (collectionType != DexCollectionType.DexcomShare) {
                collectionCategory.removePreference(shareKey);
                collectionCategory.removePreference(scanShare);
                otherCategory.removePreference(interpretRaw);
                PreferenceGroups.add(alertsCategory, calibrationAlertsScreen);
            } else {
                otherCategory.removePreference(predictiveBG);
                alertsCategory.removePreference(calibrationAlertsScreen);
                this.prefs.edit().putBoolean("calibration_notifications", false).apply();
            }

            if (collectionType != DexCollectionType.Medtrum) {
                try {
                    collectionCategory.removePreference(findPreference("medtrum_use_native"));
                    collectionCategory.removePreference(findPreference("medtrum_a_hex"));
                } catch (Exception e) {
                    //
                }
            }

            if (collectionType != DexCollectionType.NSFollow) {
                try {
                    collectionCategory.removePreference(nsFollowUrl);
                    collectionCategory.removePreference(nsFollowDownload);
                    collectionCategory.removePreference(nsFollowSamplePeriod);
                    collectionCategory.removePreference(nsFollowLag);
                } catch (Exception e) {
                    //
                }
            }

            if (collectionType != DexCollectionType.Follower) {
                try {
                    collectionCategory.removePreference(xSyncFollowChime);
                } catch (Exception e) {
                    //
                }
            }

            if (collectionType != DexCollectionType.UiBased) {
                try {
                    collectionCategory.removePreference(uiBasedExcList);
                } catch (Exception e) {
                    //
                }
            }

            if (getBestCollectorHardwareName().equals("G7")) { // Remove battery options, from G5/G6/Dex1/G7 Debug Settings, if we are using G7 or One+
                try {
                    PreferenceScreen screen = (PreferenceScreen) findPreference("xdrip_plus_g5_extra_settings");
                    Preference pref = getPreferenceManager().findPreference("dex_battery_category");
                    screen.removePreference(pref);
                } catch (Exception e) {
                    UserError.Log.wtf(TAG, "Failed to remove G7 battery options");
                }
            }

            //Remove CL prefs for NON CLFollower
            if (collectionType != DexCollectionType.CLFollow) {
                try {
                    collectionCategory.removePreference(carelinkFollowCountry);
                    collectionCategory.removePreference(carelinkFollowPatient);
                    //collectionCategory.removePreference(carelinkFollowPass);
                    //collectionCategory.removePreference(carelinkFollowUser);
                    collectionCategory.removePreference(carelinkFollowGracePeriod);
                    collectionCategory.removePreference(carelinkFollowMissedPollInterval);
                    collectionCategory.removePreference(carelinkFollowDownloadFingerBGs);
                    collectionCategory.removePreference(carelinkFollowDownloadMeals);
                    collectionCategory.removePreference(carelinkFollowDownloadNotifications);
                } catch (Exception e) {
                    //
                }
            }

            try {
                findPreference("nfc_scan_homescreen").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                    @Override
                    public boolean onPreferenceChange(Preference preference, Object newValue) {
                        NFCReaderX.handleHomeScreenScanPreference(xdrip.getAppContext(), (boolean) newValue && (NFCReaderX.useNFC()));
                        return true;
                    }
                });
            } catch (NullPointerException e) {
                Log.d(TAG, "Nullpointer looking for nfc_scan_homescreen");
            }
            try {
                findPreference("use_nfc_scan").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                    @Override
                    public boolean onPreferenceChange(final Preference preference, final Object newValue) {
                        final AlertDialog.Builder builder = new AlertDialog.Builder(preference.getContext());
                        if ((boolean) newValue) {

                            final boolean paranoidAboutNFC = false;
                            if (paranoidAboutNFC) {
                                // TODO changed Jul 2022 as this feature is well established to work and have been no reports of problems. Remove this block after Dec 2022 if no problems reported.
                                builder.setTitle("Stop! Are you sure?");
                                builder.setMessage("This can sometimes crash / break a sensor!\nWith some phones there can be problems, try on expiring sensor first for safety. You have been warned.");

                                builder.setPositiveButton("I AM SURE", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface dialog, int which) {
                                        dialog.dismiss();
                                        ((SwitchPreference) preference).setChecked(true);
                                        preference.getSharedPreferences().edit().putBoolean("use_nfc_scan", true).apply();
                                        NFCReaderX.handleHomeScreenScanPreference(xdrip.getAppContext(), (boolean) newValue && prefs.getBoolean("nfc_scan_homescreen", false));
                                    }
                                });
                                builder.setNegativeButton("NOPE", new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface dialog, int which) {
                                        dialog.dismiss();
                                    }
                                });
                                final AlertDialog alert = builder.create();
                                alert.show();

                            } else {
                                ((SwitchPreference) preference).setChecked(true);
                                preference.getSharedPreferences().edit().putBoolean("use_nfc_scan", true).apply();
                                NFCReaderX.handleHomeScreenScanPreference(xdrip.getAppContext(), (boolean) newValue && prefs.getBoolean("nfc_scan_homescreen", false));
                                return true;
                            }

                            return false;
                        } else {
                            NFCReaderX.handleHomeScreenScanPreference(xdrip.getAppContext(), (boolean) newValue && prefs.getBoolean("nfc_scan_homescreen", false));
                        }
                        return true;
                    }
                });
            } catch (NullPointerException e) {
                Log.d(TAG, "Nullpointer looking for nfc_scan");
            }

            try {
                findPreference("external_blukon_algorithm").setOnPreferenceChangeListener((preference, newValue) -> {
                    boolean isEnabled = ((Boolean) newValue).booleanValue();
                    findPreference("retrieve_blukon_history").setEnabled(!isEnabled);
                    return true;
                });
            } catch (NullPointerException e) {
                //
            }
            try {
                findPreference("ongoing_notification_aodchipstyle").setOnPreferenceChangeListener((preference, newValue) -> {
                    UserError.Log.d(TAG,"Restarting collector due to notification style change");
                    CollectionServiceStarter.restartCollectionServiceBackground();
                    return true;
                });
            } catch (Exception e) {
                //
            }

            final boolean engineering_mode = this.prefs.getBoolean("engineering_mode",false);

            if (!engineering_mode) {
                try {
                    displayCategory.removePreference(findPreference("bg_compensate_noise_ultrasensitive"));
                } catch (Exception e) {
                    //
                }
            }

            // Hide receiver serial number settings
            // Hiding a setting without deleting it makes it invisible to the user while it can still define the setting value.
            try {
                ((PreferenceScreen) findPreference("dexcom_server_upload_screen")).removePreference(findPreference("share_test_key"));
                ((PreferenceScreen) findPreference("dexcom_server_upload_screen")).removePreference(findPreference("share_key"));
            } catch (Exception e) {
                //
            }

            //if (engineering_mode) {
                // populate the list
                PluggableCalibration.setListPreferenceData(currentCalibrationPlugin);

                currentCalibrationPlugin.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                    @Override
                    public boolean onPreferenceChange(Preference preference, Object newValue) {
                        PluggableCalibration.invalidateCache(); // current
                        PluggableCalibration.invalidateCache(newValue.toString()); // next
                        PluggableCalibration.invalidatePluginCache(); // reset the object cache
                        return true;
                    }
                });
            //}

            if (!DexCollectionType.hasNfcScan(collectionType)) {
                collectionCategory.removePreference(nfcSettings);
            } else {
                // has libre
                if (!engineering_mode)
                    try {
                        nfcScreen.removePreference(findPreference("nfc_test_diagnostic"));
                    } catch (NullPointerException e) {
                        //
                    }
                set_nfc_expiry_change_listeners();
                update_nfc_expiry_preferences(null);
                show_nfc_settings_for(collectionType);
            }

            if (!DexCollectionService.getBestLimitterHardwareName().equals("BlueReader")) {
                collectionCategory.removePreference(bluereadersettings);
            } else {
                findPreference("blueReader_turn_off_value").setTitle(getString(R.string.blueReader_turnoffvalue) + " (" + prefs.getInt("blueReader_turn_off_value", 5) + ")");

                findPreference("blueReader_turn_off_value").setOnPreferenceChangeListener((preference, newValue) ->
                        {
                            prefs.edit().putInt("blueReader_turn_off_value", (Integer) newValue).commit();
                            preference.setTitle(getString(R.string.blueReader_turnoffvalue) + " (" + newValue + ")");
                            return true;
                        }
                );

            }


            try {

                try {
                    if (DexCollectionType.getDexCollectionType() != DexCollectionType.LibreReceiver) {
                        collectionCategory.removePreference(libre2settings);
                    }
                } catch (NullPointerException e) {
                    Log.wtf(TAG, "Nullpointer Libre2Settings: ", e);
                }

                try {
                    if (!DexCollectionType.hasWifi()) {
                        final String receiversIpAddresses = this.prefs.getString("wifi_recievers_addresses", "").trim();
                        // only hide if non wifi wixel mode and value not previously set to cope with
                        // dynamic mode changes. jamorham
                        if (receiversIpAddresses.equals("")) {
                            collectionCategory.removePreference(wifiRecievers);
                        }
                    }
                } catch (NullPointerException e) {
                    Log.wtf(TAG, "Nullpointer wifireceivers ", e);
                }

                if ((collectionType != DexCollectionType.DexbridgeWixel)
                        && (collectionType != DexCollectionType.WifiDexBridgeWixel)) {
                    try {
                        collectionCategory.removePreference(transmitterId);
                        // collectionCategory.removePreference(closeGatt);
                    } catch (NullPointerException e) {
                        Log.wtf(TAG, "Nullpointer removing txid ", e);
                    }
                }

                if (Build.VERSION.SDK_INT < 21) {
                    try {
                        colorScreen.removePreference(flairCategory);
                    } catch (Exception e) { //
                    }
                }
                if (Build.VERSION.SDK_INT < 23) {
                    try {
                        ((PreferenceGroup)findPreference("xdrip_plus_display_category")).removePreference(findPreference("xdrip_plus_number_icon"));
                    } catch (Exception e) { //
                    }
                }


                // don't show web deposit unless in engineering mode
                if (!Pref.getBooleanDefaultFalse("engineering_mode")) {
                    try {
                        final PreferenceScreen screen = (PreferenceScreen) findPreference("cloud_data_sync");
                        screen.removePreference(findPreference("cloud_storage_web_deposit"));
                    } catch (Exception e) {
                        //
                    }
                }

               // if (!Experience.gotData()) {
               //     try {
               //     collectionCategory.removePreference(runInForeground);
               //     } catch (Exception e) { //
               //     }
               // }

                // remove master ip input if we are the master
                if (Home.get_master()) {
                    final PreferenceScreen desert_sync_screen = (PreferenceScreen) findPreference("xdrip_plus_desert_sync_settings");
                    try {
                        desert_sync_screen.removePreference(findPreference("desert_sync_master_ip"));

                    } catch (Exception e) {
                        //
                    }
                }


                final PreferenceScreen g5_settings_screen = (PreferenceScreen) findPreference("xdrip_plus_g5_extra_settings");
                if (collectionType == DexCollectionType.DexcomG5) {
                    try {
                        PreferenceGroups.add(collectionCategory, transmitterId);

                        PreferenceGroups.add(collectionCategory, g5_settings_screen);
                        //collectionCategory.addPreference(g5nonraw);
                        //collectionCategory.addPreference(scanConstantly);
                        //collectionCategory.addPreference(reAuth);
                        //collectionCategory.addPreference(reBond);
                        //collectionCategory.addPreference(runOnMain);
                    } catch (NullPointerException e) {
                        Log.wtf(TAG, "Null pointer adding G5 prefs ", e);
                    }
                } else {
                    try {
                        // collectionCategory.removePreference(transmitterId);

                        collectionCategory.removePreference(g5_settings_screen);
                       // collectionCategory.removePreference(scanConstantly);
                       // collectionCategory.removePreference(g5nonraw);
                       // collectionCategory.removePreference(reAuth);
                       // collectionCategory.removePreference(reBond);
                       // collectionCategory.removePreference(runOnMain);
                    } catch (NullPointerException e) {
                        Log.wtf(TAG, "Null pointer removing G5 prefs ", e);
                    }
                }

                if (!engineering_mode) {
                    try {
                        if (!Experience.gotData()) getPreferenceScreen().removePreference(motionScreen);
                        calibrationSettingsScreen.removePreference(old_school_calibration_mode);
                    } catch (NullPointerException e) {
                        Log.wtf(TAG, "Nullpointer with engineering mode s ", e);
                    }
                }
                if ((!engineering_mode) || (!this.prefs.getBoolean("enable_bugfender", false))) {
                    loggingScreen.removePreference(bfappid);
                }

            } catch (NullPointerException e) {
                Log.wtf(TAG, "Got null pointer exception removing pref: ", e);
            }

            if (engineering_mode || this.prefs.getString("update_channel", "").matches("alpha|nightly")) {
                ListPreference update_channel = (ListPreference) findPreference("update_channel");
                update_channel.setEntryValues(getResources().getStringArray(R.array.UpdateChannelE));
                update_channel.setEntries(getResources().getStringArray(R.array.UpdateChannelDetailE));
            }

            final DecimalFormat df = new DecimalFormat("#.#");

            if (this.prefs.getString("units", "mgdl").compareTo("mmol") != 0) {
                df.setMaximumFractionDigits(0);
                pebbleSpecialValue.setDefaultValue("99");
                if (pebbleSpecialValue.getText().compareTo("5.5") == 0) {
                    pebbleSpecialValue.setText(df.format(Double.valueOf(pebbleSpecialValue.getText()) * Constants.MMOLL_TO_MGDL));
                }
            } else {
                df.setMaximumFractionDigits(1);
                pebbleSpecialValue.setDefaultValue("5.5");
                if (pebbleSpecialValue.getText().compareTo("99") == 0) {
                    pebbleSpecialValue.setText(df.format(Double.valueOf(pebbleSpecialValue.getText()) / Constants.MMOLL_TO_MGDL));
                }
            }

            try {
                findPreference("calibration_notifications").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                    @Override
                    public boolean onPreferenceChange(Preference preference, Object newValue) {
                        // clear any pending alerts
                        final UserNotification userNotification = UserNotification.lastCalibrationAlert();
                        if (userNotification != null) {
                            userNotification.delete();
                        }
                        return true;
                    }
                });
            } catch (Exception e) {
                //
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    findPreference("health_connect_enable").setOnPreferenceChangeListener((preference, newValue) -> {
                        if ((Boolean) newValue) {
                            Inevitable.task("check-health-connect", 300, () -> HealthGamut.init(getActivity()));
                        }
                        return true;
                    });
                } catch (Exception e) {
                    //
                }

                try {
                    findPreference("health_connect_manage").setOnPreferenceClickListener((preference) -> {
                        HealthGamut.init(getActivity()).openPermissionManager();
                        return true;
                    });
                } catch (Exception e) {
                    //
                }
            }


            bindPreferenceSummaryToValue(collectionMethod);
            bindPreferenceSummaryToValue(shareKey);

            final NamedSliderProcessor processor = new BgToSpeech();
            bindPreferenceSummaryAppendToIntegerValueFromLogSlider(findPreference("speak_readings_change_time"), processor, "time", false);
            bindPreferenceSummaryAppendToIntegerValueFromLogSlider(findPreference("speak_readings_change_threshold"), processor, "threshold", true);


            final NamedSliderProcessor tidepoolProcessor = new UploadChunk();
            bindPreferenceTitleAppendToIntegerValueFromLogSlider(findPreference("tidepool_window_latency"), tidepoolProcessor, "latency", false);


            wifiRecievers.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    preference.setSummary(newValue.toString());
                    return true;
                }
            });

            bindPreferenceTitleAppendToStringValue(findPreference("retention_days_bg_reading"));

            bindPreferenceTitleAppendToStringValue(findPreference("pendiq_pin"));

            try {
                bindPreferenceTitleAppendToStringValue(findPreference("inpen_prime_units"));
                bindPreferenceTitleAppendToStringValue(findPreference("inpen_prime_minutes"));
            } catch (Exception e) {
                //
            }

            try {
                bindPreferenceTitleAppendToStringValue(findPreference("opennov_prime_units"));
                bindPreferenceTitleAppendToStringValue(findPreference("opennov_prime_minutes"));
            } catch (Exception e) {
                //
            }

            // Pebble Trend -- START

            int currentPebbleSync = PebbleUtil.getCurrentPebbleSyncType();

            if (currentPebbleSync == 1) {
                watchCategory.removePreference(pebbleSpecialValue);
                watchCategory.removePreference(pebbleSpecialText);
            }

            if ((currentPebbleSync != 3) && (currentPebbleSync != 4) && (currentPebbleSync != 5)) {
                watchCategory.removePreference(pebbleTrend);
                watchCategory.removePreference(pebbleFilteredLine);
                watchCategory.removePreference(pebbleTinyDots);
                watchCategory.removePreference(pebbleHighLine);
                watchCategory.removePreference(pebbleLowLine);
                watchCategory.removePreference(pebbleTrendPeriod);
                watchCategory.removePreference(pebbleTrendPeriod);
                watchCategory.removePreference(pebbleDelta);
                watchCategory.removePreference(pebbleDeltaUnits);
                watchCategory.removePreference(pebbleShowArrows);
                watchCategory.removePreference(pebbleVibrateNoSignal);
            }

            // master switch for pebble
            pebbleSync1.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    final Context context = preference.getContext();
                    if ((Boolean) newValue) {


                        pebbleType = PebbleUtil.getCurrentPebbleSyncType(PreferenceManager.getDefaultSharedPreferences(context).getString("broadcast_to_pebble_type", "1"));

                        // install watchface
                        installPebbleWatchface(pebbleType, preference);
                    }
                    // start/stop service
                    enablePebble(pebbleType, (Boolean) newValue, context);
                    return true;
                }
            });


            // Pebble Trend (just major change)
            pebbleSync2.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    final Context context = preference.getContext();

                    int oldPebbleType = PebbleUtil.getCurrentPebbleSyncType();
                    int pebbleType = PebbleUtil.getCurrentPebbleSyncType(newValue);

                    // install watchface
                    installPebbleWatchface(pebbleType, preference);

                    // start/stop service
                    enablePebble(pebbleType, getBooleanPreferenceViaContextWithoutException(context,"broadcast_to_pebble",false), context);

                    // configuration options
                    if (oldPebbleType != pebbleType) {

                        // REMOVE ALL
                        if (oldPebbleType == 2) {
                            watchCategory.removePreference(pebbleSpecialValue);
                            watchCategory.removePreference(pebbleSpecialText);
                        } else {
                            watchCategory.removePreference(pebbleTrend);
                            watchCategory.removePreference(pebbleFilteredLine);
                            watchCategory.removePreference(pebbleTinyDots);
                            watchCategory.removePreference(pebbleHighLine);
                            watchCategory.removePreference(pebbleLowLine);
                            watchCategory.removePreference(pebbleTrendPeriod);
                            watchCategory.removePreference(pebbleDelta);
                            watchCategory.removePreference(pebbleDeltaUnits);
                            watchCategory.removePreference(pebbleShowArrows);
                            watchCategory.removePreference(pebbleSpecialValue);
                            watchCategory.removePreference(pebbleSpecialText);
                            watchCategory.removePreference(pebbleVibrateNoSignal);
                            watchCategory.removePreference(pebbleVibrateNoBluetooth);
                        }

                        // Add New one
                        if ((pebbleType == 3) || (pebbleType == 4) || (pebbleType == 5)) {
                            PreferenceGroups.add(watchCategory, pebbleTrend);
                            PreferenceGroups.add(watchCategory, pebbleFilteredLine);
                            PreferenceGroups.add(watchCategory, pebbleTinyDots);
                            PreferenceGroups.add(watchCategory, pebbleHighLine);
                            PreferenceGroups.add(watchCategory, pebbleLowLine);
                            PreferenceGroups.add(watchCategory, pebbleTrendPeriod);
                            PreferenceGroups.add(watchCategory, pebbleDelta);
                            PreferenceGroups.add(watchCategory, pebbleDeltaUnits);
                            PreferenceGroups.add(watchCategory, pebbleShowArrows);
                            PreferenceGroups.add(watchCategory, pebbleVibrateNoSignal);
                            PreferenceGroups.add(watchCategory, pebbleVibrateNoBluetooth);
                        }

                        if (oldPebbleType != 1) {
                            PreferenceGroups.add(watchCategory, pebbleSpecialValue);
                            PreferenceGroups.add(watchCategory, pebbleSpecialText);
                        }

                    }

                    return true;
                }
            });

            // TODO reduce code duplication more
            pebbleTrend.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });

            pebbleFilteredLine.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });


            pebbleHighLine.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();;
                    return true;
                }
            });

            pebbleLowLine.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });

            pebbleTrendPeriod.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });
            pebbleDelta.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });
            pebbleDeltaUnits.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });
            pebbleShowArrows.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });

            pebbleTinyDots.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });

            pebbleVibrateNoBluetooth.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });

            // TODO this attaches to the wrong named instance of use_pebble_health - until restructured so that there is only one instance
            findPreference("use_pebble_health").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });

            findPreference("pebble_show_bwp").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    restartPebble();
                    return true;
                }
            });

            // Pebble Trend -- END

            bindWidgetUpdater();

            extraTagsForLogs.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    ExtraLogTags.readPreference((String)newValue);
                    return true;
                }
            });

            bindPreferenceSummaryToValue(transmitterId); // duplicated below but this sets initial value
            // its text field is set up by bindEditTextAttributes, each time its dialog opens
            transmitterId.setOnPreferenceChangeListener((preference, newValue) -> {

                TxIdHelper.handleTransmitterEntry((String)newValue, getActivity(), transmitterId1 -> {
                    Pref.setString(preference.getKey(), transmitterId1); // save the accepted value
                    ((EditTextPreference)preference).setText(transmitterId1); // update active value

                    new Thread(() -> { // TODO this logic is duplicated and could be centralized
                        Log.d(TAG, "Trying to restart collector due to tx id change");
                        clearDataWhenTransmitterIdEntered(transmitterId1);
                        CollectionServiceStarter.restartCollectionServiceBackground();
                    }).start();

                    sBindPreferenceSummaryToValueListener.onPreferenceChange(preference, transmitterId1);
                });

                return false; // don't allow by default - handled by callback
            });

            // when changing collection method
            collectionMethod.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {

                    DexCollectionType collectionType = DexCollectionType.getType((String) newValue);

                    if (collectionType != DexCollectionType.DexcomShare) { // NOT USING SHARE
                        collectionCategory.removePreference(shareKey);
                        collectionCategory.removePreference(scanShare);
                        otherCategory.removePreference(interpretRaw);
                        PreferenceGroups.add(otherCategory, predictiveBG);
                        PreferenceGroups.add(alertsCategory, calibrationAlertsScreen);
                    } else {
                        PreferenceGroups.add(collectionCategory, shareKey);
                        PreferenceGroups.add(collectionCategory, scanShare);
                        PreferenceGroups.add(otherCategory, interpretRaw);
                        otherCategory.removePreference(predictiveBG);
                        alertsCategory.removePreference(calibrationAlertsScreen);
                        AllPrefsFragment.this.prefs.edit().putBoolean("calibration_notifications", false).apply();
                    }

                    if (DexCollectionType.hasNfcScan(collectionType)) {
                        PreferenceGroups.add(collectionCategory, nfcSettings);
                        show_nfc_settings_for(collectionType);
                        NFCReaderX.handleHomeScreenScanPreference(xdrip.getAppContext(), prefs.getBoolean("nfc_scan_homescreen", false) && prefs.getBoolean("use_nfc_scan", false));
                        if (!engineering_mode)
                            try {
                                nfcScreen.removePreference(findPreference("nfc_test_diagnostic"));
                            } catch (NullPointerException e) {
                                //
                            }
                    } else {
                        collectionCategory.removePreference(nfcSettings);
                        NFCReaderX.handleHomeScreenScanPreference(xdrip.getAppContext(), false); // always disable
                    }


                /*    if ((collectionType != DexCollectionType.BluetoothWixel
                            && collectionType != DexCollectionType.DexcomShare
                            && collectionType != DexCollectionType.WifiWixel
                            && collectionType != DexCollectionType.DexbridgeWixel
                            && collectionType != DexCollectionType.LimiTTer
                            && collectionType != DexCollectionType.DexcomG5
                            && collectionType != DexCollectionType.WifiBlueToothWixel
                            && collectionType != DexCollectionType.WifiDexBridgeWixel
                            && collectionType != DexCollectionType.LibreAlarm
                            ) || (!Experience.gotData())) {
                        collectionCategory.removePreference(runInForeground);
                    } else {
                        collectionCategory.addPreference(runInForeground);
                    }*/

                    // jamorham always show wifi receivers option if populated as we may switch modes dynamically
                    if (!DexCollectionType.hasWifi()) {
                        String receiversIpAddresses;
                        receiversIpAddresses = AllPrefsFragment.this.prefs.getString("wifi_recievers_addresses", "");
                        if (receiversIpAddresses == null || receiversIpAddresses.trim().equals("")) {
                            collectionCategory.removePreference(wifiRecievers);
                        } else {
                            PreferenceGroups.add(collectionCategory, wifiRecievers);
                        }
                    } else {
                        PreferenceGroups.add(collectionCategory, wifiRecievers);
                    }

                    if ((collectionType != DexCollectionType.DexbridgeWixel)
                            && (collectionType != DexCollectionType.WifiDexBridgeWixel)) {
                        collectionCategory.removePreference(transmitterId);
                        //collectionCategory.removePreference(closeGatt);
                        //TODO Bridge battery display support
                    } else {
                        PreferenceGroups.add(collectionCategory, transmitterId);
                     //   collectionCategory.addPreference(closeGatt);
                    }

                    if (collectionType == DexCollectionType.DexcomG5) {
                        PreferenceGroups.add(collectionCategory, transmitterId);
                        // TODO add debug menu
                    }

                    if (collectionType == DexCollectionType.NSFollow) {
                        PreferenceGroups.add(collectionCategory, nsFollowUrl);
                        PreferenceGroups.add(collectionCategory, nsFollowDownload);
                        PreferenceGroups.add(collectionCategory, nsFollowSamplePeriod);
                        PreferenceGroups.add(collectionCategory, nsFollowLag);
                    }

                    if (collectionType == DexCollectionType.Follower) {
                        PreferenceGroups.add(collectionCategory, xSyncFollowChime);
                    }

                    if (collectionType == DexCollectionType.UiBased) {
                        PreferenceGroups.add(collectionCategory, uiBasedExcList);
                    }

                    String stringValue = newValue.toString();
                    if (preference instanceof ListPreference) {
                        ListPreference listPreference = (ListPreference) preference;
                        int index = listPreference.findIndexOfValue(stringValue);
                        preference.setSummary(
                                index >= 0
                                        ? listPreference.getEntries()[index]
                                        : null);

                    } else if (preference instanceof RingtonePickerPreference) {
                        if (TextUtils.isEmpty(stringValue)) {
                            preference.setSummary(R.string.pref_ringtone_silent);

                        } else {
                            Ringtone ringtone = RingtoneManager.getRingtone(
                                    preference.getContext(), Uri.parse(stringValue));
                            if (ringtone == null) {
                                preference.setSummary(null);
                            } else {
                                String name = ringtone.getTitle(preference.getContext());
                                preference.setSummary(name);
                            }
                        }
                    } else {
                        preference.setSummary(stringValue);
                    }

                    if (preference.getKey().equals("dex_collection_method")) {
                        //CollectionServiceStarter.restartCollectionService(preference.getContext(), (String) newValue);

                        if (newValue.equals("Follower")) {
                            // reset battery whenever changing collector type
                            AllPrefsFragment.this.prefs.edit().putInt("bridge_battery",0).apply();
                            AllPrefsFragment.this.prefs.edit().putInt("parakeet_battery",0).apply();
                            if (AllPrefsFragment.this.prefs.getBoolean("plus_follow_master",false))
                            {
                                AllPrefsFragment.this.prefs.edit().putBoolean("plus_follow_master", false).apply();
                                JoH.static_toast(preference.getContext(),"Turning off xDrip Sync Master for Followers!",Toast.LENGTH_LONG);
                            }
                            GcmActivity.requestBGsync();
                        }
                    //} else {
                    //    CollectionServiceStarter.restartCollectionService(preference.getContext());
                    }
                    CollectionServiceStarter.restartCollectionServiceBackground();

                    // This generically refreshes the fragment which may well nullify some of the ui logic above as it does a complete rebuild
                    Inevitable.task("refresh-prefs", 100, new Runnable() {
                        @Override
                        public void run() {
                            try {
                                JoH.runOnUiThread(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (parent != null) parent.refreshFragments();
                                    }
                                });
                            } catch (Exception e) {
                                Log.e(TAG, "Got exception refreshing fragments: " + e);
                            }
                        }
                    });
                    return true;
                }
            });
            removeLegacyPreferences();
            jumpToScreen(jumpTo);
        }

       private void removeLegacyPreferences() {
           //  removePreferenceFromCategory("use_ob1_g5_collector_service", "ob1_options");
           //  removePreferenceFromCategory("ob1_g5_fallback_to_xdrip", "ob1_options");
           //  removePreferenceFromCategory("always_unbond_G5", "ob1_options");
           //  removePreferenceFromCategory("always_get_new_keys", "ob1_options");
           // removePreferenceFromCategory("run_ble_scan_constantly", "ob1_options");
           // removePreferenceFromCategory("run_G5_ble_tasks_on_uithread", "ob1_options");
       }

       private void removePreferenceFromCategory(final String preference, final String category) {
           try {
               final Preference pref = findPreference(preference);
               final PreferenceGroup cat = (PreferenceGroup) findPreference(category);
               cat.removePreference(pref);
           } catch (Exception e) {
               UserError.Log.e(TAG, "Exception removing preference " + preference + " from " + category + " " + e);
           }
       }

       public static void checkReadPermission(final Activity activity) {

            // TODO call log permission - especially for Android 9+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (xdrip.getAppContext().checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {

                    ActivityCompat.requestPermissions(activity,
                            new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                            Constants.GET_PHONE_READ_PERMISSION);
                }
            }
        }

        private void showSearchFragment() {
            // lazy instantiation
            if (searchConfiguration == null) {
                try {
                    searchConfiguration = new SearchConfiguration((AppCompatActivity) getActivity());
                    searchConfiguration.setFragmentContainerViewId(android.R.id.content);
                    searchConfiguration.setBreadcrumbsEnabled(true);

                    searchConfiguration.getKeysList().addAll(getAllPreferenceKeys(this.getPreferenceScreen()));
                    searchConfiguration.index(R.xml.pref_general);
                    searchConfiguration.index(R.xml.pref_notifications);
                    searchConfiguration.index(R.xml.pref_data_source);
                    searchConfiguration.index(R.xml.pref_data_sync);
                    searchConfiguration.index(R.xml.pref_advanced_settings);
                    searchConfiguration.index(R.xml.xdrip_plus_prefs);
                } catch (NullPointerException e) {
                    Log.e(TAG, "Cannot find searchPreference item: " + e);
                }
            }
            searchConfiguration.showSearchFragment();

        }

        private void updateMiBandScreen(){
            MiBand.MiBandType type = MiBand.getMibandType();
            PreferenceScreen settings = (PreferenceScreen) findPreference(MiBandEntry.PREF_MIBAND_SETTINGS);
            PreferenceScreen prefs = (PreferenceScreen) findPreference(MiBandEntry.PREF_MIBAND_PREFERENCES);
            try {
                settings.removePreference(miband2_screen);
                settings.removePreference(miband3_4_screen);
                settings.removePreference(miband_nightmode_category);
                prefs.removePreference(miband_graph_category);
                prefs.removePreference(miband_send_readings_as_notification);
                prefs.removePreference(miband_authkey);

                if (type == MiBand.MiBandType.MI_BAND4) {
                    PreferenceGroups.add(settings, miband3_4_screen);
                    PreferenceGroups.add(settings, miband_nightmode_category);
                    PreferenceGroups.add(prefs, miband_graph_category);
                    PreferenceGroups.add(prefs, miband_send_readings_as_notification);
                    PreferenceGroups.add(prefs, miband_authkey);
                } else if (type == MiBand.MiBandType.MI_BAND2) {
                    PreferenceGroups.add(settings, miband2_screen);
                }
                else if (type == MiBand.MiBandType.MI_BAND3 || type == MiBand.MiBandType.MI_BAND3_1){
                    PreferenceGroups.add(settings, miband3_4_screen);
                    PreferenceGroups.add(settings, miband_nightmode_category);
                }
            } catch (Exception e) {
                Log.e(TAG, "Cannot find preference item: " + e);
            }
        }

        private void updateMibandPreferencesData(){
            EditTextPreference prefMac = (EditTextPreference) findPreference(MiBandEntry.PREF_MIBAND_MAC);
            if (prefMac != null ) {
                prefMac.setText(MiBand.getMac());
                sBindPreferenceTitleAppendToMacValueListener.onPreferenceChange(prefMac,
                        PreferenceManager
                                .getDefaultSharedPreferences(prefMac.getContext())
                                .getString(prefMac.getKey(), ""));
            }
            EditTextPreference prefAuthKey = (EditTextPreference) findPreference(MiBandEntry.PREF_MIBAND_AUTH_KEY);
            if (prefAuthKey != null )prefAuthKey.setText(MiBand.getAuthKey());
        }

        // all this boiler plate for a dynamic interface seems excessive and boring, I would love to know a helper library to simplify this
        private void set_nfc_expiry_change_listeners() {
            nfc_expiry_days.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    // have to pre-save it
                    preference.getSharedPreferences().edit().putString("nfc_expiry_days", (String) newValue).apply();
                    update_nfc_expiry_preferences(null);
                    return true;
                }
            });
            final Preference nfc_show_age = findPreference("nfc_show_age");
            nfc_show_age.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    update_nfc_expiry_preferences((Boolean) newValue);
                    return true;
                }
            });
        }

        /** Hides the NFC settings the collector never reads, and brings them back when the source changes again. */
        private void show_nfc_settings_for(DexCollectionType collectionType) {
            try {
                final PreferenceScreen nfcScreen = (PreferenceScreen) findPreference("xdrip_plus_nfc_settings");
                final List<String> unused = Li3Nfc.unusedNfcSettings(collectionType);
                for (final String key : Li3Nfc.unusedNfcSettings(DexCollectionType.Li3)) {
                    // the expiry days may already be off the screen, so that one comes from its field
                    final Preference preference = nfcSettingsByKey.computeIfAbsent(key,
                            k -> k.equals("nfc_expiry_days") ? nfc_expiry_days : findPreference(k));
                    if (unused.contains(key)) {
                        nfcScreen.removePreference(preference);
                    } else if (!key.equals("nfc_expiry_days")) {
                        nfcScreen.addPreference(preference);
                    }
                }
                if (unused.isEmpty()) {
                    update_nfc_expiry_preferences(null);
                }
            } catch (NullPointerException e) {
                UserError.Log.e(TAG, "Could not update the NFC settings: " + e);
            }
        }

        private void update_nfc_expiry_preferences(Boolean show_age) {
            try {
                ;
                final PreferenceScreen nfcScreen = (PreferenceScreen) findPreference("xdrip_plus_nfc_settings");
                final String nfc_expiry_days_string = AllPrefsFragment.this.prefs.getString("nfc_expiry_days", "14.5");

                final CheckBoxPreference nfc_show_age = (CheckBoxPreference) findPreference("nfc_show_age");
                nfc_show_age.setSummaryOff("Show the sensor expiry time based on " + nfc_expiry_days_string + " days");
                if (show_age == null) show_age = nfc_show_age.isChecked();
                if (show_age) {
                    nfcScreen.removePreference(nfc_expiry_days);
                } else {
                    nfc_expiry_days.setOrder(3);
                    PreferenceGroups.add(nfcScreen, nfc_expiry_days);
                }
            } catch (NullPointerException e) {
                //
            }
        }

        private void bindWidgetUpdater() {
            findPreference("widget_range_lines").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("extra_status_line").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("widget_status_line").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_calibration_long").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_calibration_short").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_avg").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_a1c_dcct").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_a1c_ifcc").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_in").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_high").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_low").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("extra_status_line").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_capture_percentage").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("status_line_realtime_capture_percentage").setOnPreferenceChangeListener(new WidgetListener());
            findPreference("extra_status_stats_24h").setOnPreferenceChangeListener(new WidgetListener());

        }

        private void update_force_english_title(String param) {
            try {
                String word;
                if (param.length() == 0) {
                    word = locale_choice.getEntry().toString();
                } else {
                    try {
                        word = (locale_choice.getEntries()[locale_choice.findIndexOfValue(param)]).toString();
                    } catch (Exception e) {
                        word = "Unknown";
                    }
                }
                force_english.setTitle("Force " + word + " Text");
            } catch (NullPointerException e) {
                Log.e(TAG, "Nullpointer in update_force_english_title: " + e);
            }
        }

        private void updateMiBandBG(Context context) {
            AlertDialog.Builder builder = new AlertDialog.Builder(context);
            builder.setTitle(xdrip.getAppContext().getResources().getString(R.string.miband_bg_dialog_title));
            builder.setPositiveButton(xdrip.getAppContext().getResources().getString(R.string.yes), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    dialog.dismiss();
                    MiBandEntry.forceShowLatestBG();
                }
            });

            builder.setNegativeButton(xdrip.getAppContext().getResources().getString(R.string.no), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    dialog.dismiss();
                }
            });

            AlertDialog alert = builder.create();
            alert.show();
        }

        private void installPebbleWatchface(final int pebbleType, Preference preference) {

            final Context context = preference.getContext();

            if (pebbleType == 1)
                return;

            AlertDialog.Builder builder = new AlertDialog.Builder(context);

            builder.setTitle("Pebble Install");

            switch (pebbleType)
                {
                    case 2:
                        builder.setMessage("Install Standard Pebble Watchface?");
                        break;
                    case 3:
                        builder.setMessage("Install Pebble Trend Watchface?");
                        break;
                    case 4:
                        builder.setMessage("Install Pebble Classic Trend Watchface?");
                        break;
                    case 5:
                        builder.setMessage("Install Pebble Clay Trend Watchface?");
                        break;
                }


            builder.setPositiveButton(gs(R.string.yes), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dialog, int which) {
                    dialog.dismiss();

                    switch (pebbleType) {
                        case 2:
                            context.startActivity(new Intent(context, InstallPebbleWatchFace.class));
                            break;
                        case 3:
                            context.startActivity(new Intent(context, InstallPebbleTrendWatchFace.class));
                            break;
                        case 4:
                            context.startActivity(new Intent(context, InstallPebbleClassicTrendWatchface.class));
                            break;
                        case 5:
                            context.startActivity(new Intent(context, InstallPebbleTrendClayWatchFace.class));
                            break;
                    }

                    JoH.runOnUiThreadDelayed(new Runnable() {
                        @Override
                        public void run() {
                            AlertDialog.Builder builder = new AlertDialog.Builder(context);
                            builder.setTitle("Snooze Control Install");
                            builder.setMessage("Install Pebble Snooze Button App?");
                            // inner
                            builder.setPositiveButton(gs(R.string.yes), new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface dialog, int which) {
                                    dialog.dismiss();
                                    context.startActivity(new Intent(context, InstallPebbleSnoozeControlApp.class));
                                }
                            });
                            builder.setNegativeButton(gs(R.string.no), new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    dialog.dismiss();
                                }
                            });
                            AlertDialog alert = builder.create();
                            alert.show();
                        }},3000);
                // outer
                }});

            builder.setNegativeButton(gs(R.string.no), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    dialog.dismiss();
                }
            });

            AlertDialog alert = builder.create();
            alert.show();
        }

        private static int pebbleType = 1;
        private void enablePebble(int newValueInt, boolean enabled, Context context) {
            Log.d(TAG,"enablePebble called with: "+newValueInt+" "+enabled);
            if (pebbleType == 1) {
                if (enabled && (newValueInt != 1)) {
                    context.stopService(new Intent(context, PebbleWatchSync.class));
                    context.startService(new Intent(context, PebbleWatchSync.class));
                    Log.d(TAG,"Starting pebble service type: "+newValueInt);
                }
            } else {
                if (!enabled || (newValueInt == 1)) {
                    context.stopService(new Intent(context, PebbleWatchSync.class));
                    Log.d(TAG, "Stopping pebble service type: " + newValueInt);
                }


            }

            pebbleType = enabled ? newValueInt : 1;
            PebbleWatchSync.setPebbleType(pebbleType);

        }


        private void setupBarcodeConfigScanner() {
            findPreference("auto_configure").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    new AndroidBarcode(getActivity()).scan();
                    return true;
                }
            });
        }


        private void setupBarcodeShareScanner() {
            findPreference("scan_share2_barcode").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) {
                    new AndroidBarcode(getActivity()).scan();
                    return true;
                }
            });
        }

        private void setupQrFromFile() {
            findPreference("qr_code_from_file").setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(Preference preference) { // Listener for scanning QR code from file
                    new QrCodeFromFile(getActivity()).scanFile();
                    return true;
                }
            });
        }

        public void jumpToScreen(final String screenKey) {
            if (screenKey == null) return;
            UserError.Log.d(TAG, "jump to screen: " + screenKey);
            final PreferenceScreen subPreferenceScreen = findPreference(screenKey);
            JoH.runOnUiThread(() -> showScreen(subPreferenceScreen));
        }

        private void showScreen(final PreferenceScreen screen) {
            if (screen == null) return;
            if (getPreferenceScreen() != screen) {
                if (getListView() == null) {
                    android.util.Log.e(TAG, "No list yet to show " + screen.getKey());
                    return;
                }
                navigator.show(screen);
            } else {
                android.util.Log.d(TAG, "Already on that screen");
            }
        }

        /**
         * Goes back to the root, then opens each sub-screen on the way to {@code preference}, so that it is shown.
         */
        void showScreensLeadingTo(final Preference preference) {
            final List<PreferenceScreen> path = new ArrayList<>();
            for (PreferenceGroup group = preference.getParent(); group != null && group != getPreferenceScreen();
                 group = group.getParent()) {
                if (group instanceof PreferenceScreen) {
                    path.add(0, (PreferenceScreen) group);
                }
            }
            while (navigator.back()) {
                // back to the root
            }
            for (final PreferenceScreen screen : path) {
                navigator.show(screen);
            }
        }

        /** A nested screen opens in this page's list instead of replacing the tree. */
        @Override
        public void onNavigateToScreen(final PreferenceScreen preferenceScreen) {
            navigator.show(preferenceScreen);
        }

        /** Gives the text fields their XML attributes, and the transmitter id field its own set-up. */
        private void bindEditTextAttributes() {
            final Map<String, EditTextPreference.OnBindEditTextListener> extra = new HashMap<>();
            extra.put("dex_txid", editText -> {
                editText.setFilters(new InputFilter[]{new InputFilter.AllCaps()});
                editText.post(() -> {
                    try {
                        // position to end of input text
                        editText.setSelection(editText.getText().length());
                    } catch (Exception e) {
                        UserError.Log.d(TAG, "Could not set selection for transmitter id: " + e);
                    }
                });
                TxIdHelper.attachValidator(editText);
                // the dialog sets the stored id before this runs; set it again so it passes the filter and validator
                editText.setText(editText.getText());
            });
            EditTextAttributes.bindAll(getPreferenceScreen(), EditTextAttributes.parse(getActivity(),
                    R.xml.pref_license, R.xml.pref_general, R.xml.pref_notifications, R.xml.pref_data_source,
                    R.xml.pref_data_sync, R.xml.pref_advanced_settings, R.xml.xdrip_plus_prefs), extra);
        }

        @Override
        public void onViewCreated(@NonNull final View view, final Bundle savedInstanceState) {
            super.onViewCreated(view, savedInstanceState);
            final int pad = (int) (16 * getResources().getDisplayMetrics().density);
            getListView().setPadding(pad, 0, pad, 0);
            getListView().setScrollBarStyle(View.SCROLLBARS_OUTSIDE_OVERLAY);
            setDivider(getResources().getDrawable(R.drawable.settings_divider));
        }

        /** The time and colour settings have their own dialogs, which androidx does not know. */
        @Override
        public void onDisplayPreferenceDialog(final Preference preference) {
            final DialogFragment dialog;
            if (preference instanceof TimePreference) {
                dialog = TimePreferenceDialogFragment.newInstance(preference.getKey());
            } else if (preference instanceof ColorPicker) {
                dialog = ColorPickerDialogFragment.newInstance(preference.getKey());
            } else {
                super.onDisplayPreferenceDialog(preference);
                return;
            }
            if (requireFragmentManager().findFragmentByTag(DIALOG_TAG) != null) {
                return;
            }
            dialog.setTargetFragment(this, 0);
            dialog.show(requireFragmentManager(), DIALOG_TAG);
        }

        /** A sound setting opens the system sound picker. */
        @Override
        public boolean onPreferenceTreeClick(final Preference preference) {
            if (preference instanceof RingtonePickerPreference) {
                ringtoneKey = preference.getKey();
                startActivityForResult(((RingtonePickerPreference) preference).buildPickerIntent(), RC_RINGTONE);
                return true;
            }
            return super.onPreferenceTreeClick(preference);
        }

        @Override
        public void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
            if (requestCode == RC_RINGTONE) {
                final RingtonePickerPreference sound = ringtoneKey == null ? null : findPreference(ringtoneKey);
                if (sound != null) {
                    sound.onPickerResult(data);
                }
                return;
            }
            super.onActivityResult(requestCode, resultCode, data);
        }

        private void bindTTSListener() {
            findPreference("bg_to_speech").setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
                @Override
                public boolean onPreferenceChange(Preference preference, Object newValue) {
                    if ((Boolean) newValue) {
                        prefs.edit().putBoolean("bg_to_speech", true).commit(); // early write before we exit method
                        final AlertDialog.Builder alertDialog = new AlertDialog.Builder(getActivity());
                        alertDialog.setTitle(R.string.install_text_to_speech_data_question);
                        alertDialog.setMessage(getString(R.string.install_text_to_speech_data_question) + "\n" + getString(R.string.after_installation_of_languages_you_might_have_to));
                        alertDialog.setCancelable(true);
                        alertDialog.setPositiveButton(R.string.ok, (dialog, which) -> SpeechUtil.installTTSData(getActivity()));
                        alertDialog.setNegativeButton(R.string.no, null);
                        final AlertDialog alert = alertDialog.create();
                        alert.show();
                        try {
                            BgToSpeech.testSpeech();
                        } catch (Exception e) {
                            Log.e(TAG, "Got exception with TTS: " + e);
                        }
                    } else {
                        BgToSpeech.tearDownTTS();
                    }
                    return true;
                }
            });

            findPreference("speech_speed").setOnPreferenceChangeListener((preference, newValue) ->
                    {
                        prefs.edit().putInt("speech_speed", (Integer) newValue).commit();
                        try {
                            BgToSpeech.testSpeech();
                        } catch (Exception e) {
                            Log.e(TAG, "Got exception with TTS: " + e);
                        }
                        return true;
                    }
            );
            findPreference("speech_pitch").setOnPreferenceChangeListener((preference, newValue) ->
                    {
                        prefs.edit().putInt("speech_pitch", (Integer) newValue).commit();
                        try {
                            BgToSpeech.testSpeech();
                        } catch (Exception e) {
                            Log.e(TAG, "Got exception with TTS: " + e);
                        }
                        return true;
                    }
            );
        }


        // Will update the widget if any setting relevant to the widget gets changed.
        private static class WidgetListener implements Preference.OnPreferenceChangeListener {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                Context context = preference.getContext();
                if (AppWidgetManager.getInstance(context).getAppWidgetIds(new ComponentName(context, xDripWidget.class)).length > 0) {
                    context.startService(new Intent(context, WidgetUpdateService.class));
                }
                return true;
            }
        }
    }

    public static void handleUnitsChange(Preference preference, Object newValue, AllPrefsFragment allPrefsFragment) {
        try {
            SharedPreferences preferences;
            if (preference!= null) {
                preferences = preference.getSharedPreferences();
            } else {
                preferences = PreferenceManager.getDefaultSharedPreferences(xdrip.getAppContext());
            }

            final Double highVal = Double.parseDouble(preferences.getString("highValue", "0"));
            final Double lowVal = Double.parseDouble(preferences.getString("lowValue", "0"));
            final Double default_insulin_sensitivity = Double.parseDouble(preferences.getString("profile_insulin_sensitivity_default", "54"));
            final Double default_target_glucose = Double.parseDouble(preferences.getString("plus_target_range", "100"));
            final Double persistent_high_Val = Double.parseDouble(preferences.getString("persistent_high_threshold", "0"));
            final Double forecast_low_Val = Double.parseDouble(preferences.getString("forecast_low_threshold", "0"));


            static_units = newValue.toString();
            if (newValue.toString().equals("mgdl")) {
                if (highVal < 36) {
                    ProfileEditor.convertData(Constants.MMOLL_TO_MGDL);
                    preferences.edit().putString("highValue", Long.toString(Math.round(highVal * Constants.MMOLL_TO_MGDL))).apply();
                    preferences.edit().putString("profile_insulin_sensitivity_default", Long.toString(Math.round(default_insulin_sensitivity * Constants.MMOLL_TO_MGDL))).apply();
                    preferences.edit().putString("plus_target_range", Long.toString(Math.round(default_target_glucose * Constants.MMOLL_TO_MGDL))).apply();
                    Profile.invalidateProfile();
                }
                if (persistent_high_Val < 36) {
                    ProfileEditor.convertData(Constants.MMOLL_TO_MGDL);
                    preferences.edit().putString("persistent_high_threshold", Long.toString(Math.round(persistent_high_Val * Constants.MMOLL_TO_MGDL))).apply();
                    Profile.invalidateProfile();
                }
                if (forecast_low_Val < 36) {
                    ProfileEditor.convertData(Constants.MMOLL_TO_MGDL);
                    preferences.edit().putString("forecast_low_threshold", Long.toString(Math.round(forecast_low_Val * Constants.MMOLL_TO_MGDL))).apply();
                    Profile.invalidateProfile();
                }
                if (lowVal < 36) {
                    ProfileEditor.convertData(Constants.MMOLL_TO_MGDL);
                    preferences.edit().putString("lowValue", Long.toString(Math.round(lowVal * Constants.MMOLL_TO_MGDL))).apply();
                    preferences.edit().putString("profile_insulin_sensitivity_default", Long.toString(Math.round(default_insulin_sensitivity * Constants.MMOLL_TO_MGDL))).apply();
                    preferences.edit().putString("plus_target_range", Long.toString(Math.round(default_target_glucose * Constants.MMOLL_TO_MGDL))).apply();
                    Profile.invalidateProfile();
                }

            } else {
                if (highVal > 35) {
                    ProfileEditor.convertData(Constants.MGDL_TO_MMOLL);
                    preferences.edit().putString("highValue", JoH.qs(highVal * Constants.MGDL_TO_MMOLL, 1)).apply();
                    preferences.edit().putString("profile_insulin_sensitivity_default", JoH.qs(default_insulin_sensitivity * Constants.MGDL_TO_MMOLL, 2)).apply();
                    preferences.edit().putString("plus_target_range", JoH.qs(default_target_glucose * Constants.MGDL_TO_MMOLL,1)).apply();
                    Profile.invalidateProfile();
                }
                if (persistent_high_Val > 35) {
                    ProfileEditor.convertData(Constants.MGDL_TO_MMOLL);
                    preferences.edit().putString("persistent_high_threshold", JoH.qs(persistent_high_Val * Constants.MGDL_TO_MMOLL, 1)).apply();
                    Profile.invalidateProfile();
                }
                if (forecast_low_Val > 35) {
                    ProfileEditor.convertData(Constants.MGDL_TO_MMOLL);
                    preferences.edit().putString("forecast_low_threshold", JoH.qs(forecast_low_Val * Constants.MGDL_TO_MMOLL, 1)).apply();
                    Profile.invalidateProfile();
                }
                if (lowVal > 35) {
                    ProfileEditor.convertData(Constants.MGDL_TO_MMOLL);
                    preferences.edit().putString("lowValue", JoH.qs(lowVal * Constants.MGDL_TO_MMOLL, 1)).apply();
                    preferences.edit().putString("profile_insulin_sensitivity_default", JoH.qs(default_insulin_sensitivity * Constants.MGDL_TO_MMOLL, 2)).apply();
                    preferences.edit().putString("plus_target_range", JoH.qs(default_target_glucose * Constants.MGDL_TO_MMOLL,1)).apply();
                    Profile.invalidateProfile();
                }
            }
            if (preference != null) preference.setSummary(newValue.toString());
            if (allPrefsFragment != null) {
                allPrefsFragment.setSummary("highValue");
                allPrefsFragment.setSummary("lowValue");
                allPrefsFragment.setSummary("persistent_high_threshold");
                allPrefsFragment.setSummary("forecast_low_threshold");
            }
            if (profile_insulin_sensitivity_default != null) {
                Log.d(TAG, "refreshing profile insulin sensitivity default display");
                profile_insulin_sensitivity_default.setTitle(format_insulin_sensitivity(profile_insulin_sensitivity_default.getTitle().toString(), ProfileEditor.minMaxSens(ProfileEditor.loadData(false))));

//                            do_format_insulin_sensitivity(profile_insulin_sensitivity_default, AllPrefsFragment.this.prefs, false, null);
            }
            Profile.reloadPreferences(preferences);

        } catch (Exception e) {
            Log.e(TAG, "Got excepting processing high/low value preferences: " + e.toString());
        }
    }

    public static boolean isNumeric(String str) {
        try {
            Double.parseDouble(str);
        } catch (NumberFormatException nfe) {
            return false;
        }
        return true;
    }
}

