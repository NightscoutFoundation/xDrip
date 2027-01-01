package com.eveningoutpost.dexdrip.services;

import static com.eveningoutpost.dexdrip.cgm.dex.ClassifierAction.lastReadingTimestamp;
import static com.eveningoutpost.dexdrip.models.JoH.msSince;
import static com.eveningoutpost.dexdrip.utilitymodels.Constants.UNIT_DEDUCTION_THRESHOLD;
import static com.eveningoutpost.dexdrip.utils.DexCollectionType.UiBased;
import static com.eveningoutpost.dexdrip.utils.DexCollectionType.getDexCollectionType;
import static com.eveningoutpost.dexdrip.xdrip.gs;

import android.app.Activity;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;

import com.eveningoutpost.dexdrip.BestGlucose;
import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.cgm.dex.BlueTails;
import com.eveningoutpost.dexdrip.models.BgReading;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.Sensor;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.utilitymodels.Constants;
import com.eveningoutpost.dexdrip.utilitymodels.PersistentStore;
import com.eveningoutpost.dexdrip.utilitymodels.Pref;
import com.eveningoutpost.dexdrip.utilitymodels.PumpStatus;
import com.eveningoutpost.dexdrip.utilitymodels.Unitized;
import com.eveningoutpost.dexdrip.utils.DexCollectionType;
import com.eveningoutpost.dexdrip.xdrip;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import lombok.val;

/**
 * JamOrHam
 * UI Based Collector
 */

public class UiBasedCollector extends NotificationListenerService {

    private static final String TAG = UiBasedCollector.class.getSimpleName();
    private static final String UI_BASED_STORE_LAST_VALUE = "UI_BASED_STORE_LAST_VALUE";
    private static final String UI_BASED_STORE_LAST_REPEAT = "UI_BASED_STORE_LAST_REPEAT";
    private static final String COMPANION_APP_IOB_ENABLED_PREFERENCE_KEY = "fetch_iob_from_companion_app";
    private static final String ENABLED_NOTIFICATION_LISTENERS = "enabled_notification_listeners";
    private static final String ACTION_NOTIFICATION_LISTENER_SETTINGS = "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS";

    private static final String UI_BASED_CHOSEN_BG_PACKAGE = "UI_BASED_CHOSEN_BG_PACKAGE";
    private static final String UI_BASED_CHOSEN_IOB_PACKAGE = "UI_BASED_CHOSEN_IOB_PACKAGE";
    private static final String UI_BASED_PENDING_BG_PACKAGES = "UI_BASED_PENDING_BG_PACKAGES";
    private static final String UI_BASED_PENDING_IOB_PACKAGES = "UI_BASED_PENDING_IOB_PACKAGES";
    private static final int COLLISION_NOTIFICATION_ID = 487901;

    private static final HashSet<String> coOptedPackages = new HashSet<>();
    private static final HashSet<String> coOptedPackagesAll = new HashSet<>();
    private static final HashSet<String> companionAppIoBPackages = new HashSet<>();
    private static final HashSet<Pattern> companionAppIoBRegexes = new HashSet<>();
    private static boolean debug = false;

    @VisibleForTesting
    String lastPackage;

    static {
        coOptedPackages.add("com.dexcom.g6");
        coOptedPackages.add("com.dexcom.g6.region1.mmol");
        coOptedPackages.add("com.dexcom.g6.region2.mgdl");
        coOptedPackages.add("com.dexcom.g6.region3.mgdl");
        coOptedPackages.add("com.dexcom.g6.region4.mmol");
        coOptedPackages.add("com.dexcom.g6.region5.mmol");
        coOptedPackages.add("com.dexcom.g6.region6.mgdl");
        coOptedPackages.add("com.dexcom.g6.region7.mmol");
        coOptedPackages.add("com.dexcom.g6.region8.mmol");
        coOptedPackages.add("com.dexcom.g6.region9.mgdl");
        coOptedPackages.add("com.dexcom.g6.region10.mgdl");
        coOptedPackages.add("com.dexcom.g6.region11.mmol");
        coOptedPackages.add("com.dexcom.dexcomone");
        coOptedPackages.add("com.dexcom.stelo");
        coOptedPackages.add("com.dexcom.g7");
        coOptedPackages.add("com.dexcom.d1plus");
        coOptedPackages.add("com.camdiab.fx_alert.mmoll");
        coOptedPackages.add("com.camdiab.fx_alert.mgdl");
        coOptedPackages.add("com.camdiab.fx_alert.hx.mmoll");
        coOptedPackages.add("com.camdiab.fx_alert.hx.mgdl");
        coOptedPackages.add("com.camdiab.fx_alert.mmoll.ca");
        coOptedPackages.add("com.medtronic.diabetes.guardian");
        coOptedPackages.add("com.medtronic.diabetes.guardianconnect");
        coOptedPackages.add("com.medtronic.diabetes.guardianconnect.us");
        coOptedPackages.add("com.medtronic.diabetes.minimedmobile.eu");
        coOptedPackages.add("com.medtronic.diabetes.minimedmobile.us");
        coOptedPackages.add("com.medtronic.diabetes.simplera.eu");
        coOptedPackages.add("com.senseonics.gen12androidapp");
        coOptedPackages.add("com.senseonics.androidapp");
        coOptedPackages.add("com.microtech.aidexx.mgdl");
        coOptedPackages.add("com.microtech.aidexx.linxneo.mmoll");
        coOptedPackages.add("com.microtech.aidexx.equil.mmoll");
        coOptedPackages.add("com.microtech.aidexx.diaexport.mmoll"); //for microtech germany version, typo is intentional!
        coOptedPackages.add("com.microtech.aidexx.smart.mmoll"); //for microtech Brazil version
        coOptedPackages.add("com.microtech.aidexx.grx1.mmoll");
        coOptedPackages.add("com.ottai.seas");
        coOptedPackages.add("com.microtech.aidexx"); //for microtech china version
        coOptedPackages.add("com.sisensing.eco"); //for SiSensing Eco China version
        coOptedPackages.add("com.sisensing.companion.seas");
        coOptedPackages.add("com.ottai.tag"); // //for ottai china version
        coOptedPackages.add("com.senseonics.eversense365.us");
        coOptedPackages.add("com.kakaohealthcare.pasta"); // A Health app for sensors that we already collect from
        coOptedPackages.add("com.sinocare.cgm.ce");
        coOptedPackages.add("com.sinocare.ican.health.ce");
        coOptedPackages.add("com.sinocare.ican.health.ru");
        coOptedPackages.add("com.sino.care");
        coOptedPackages.add("com.suswel.ai");
        coOptedPackages.add("com.glucotech.app.android");
        coOptedPackages.add("com.diabeloop.dblg2");

        coOptedPackagesAll.add("com.dexcom.dexcomone");
        coOptedPackagesAll.add("com.dexcom.d1plus");
        coOptedPackagesAll.add("com.dexcom.stelo");
        coOptedPackagesAll.add("com.medtronic.diabetes.guardian");
        coOptedPackagesAll.add("com.medtronic.diabetes.simplera.eu");
        coOptedPackagesAll.add("com.senseonics.gen12androidapp");
        coOptedPackagesAll.add("com.senseonics.androidapp");
        coOptedPackagesAll.add("com.microtech.aidexx.mgdl");
        coOptedPackagesAll.add("com.microtech.aidexx.linxneo.mmoll");
        coOptedPackagesAll.add("com.microtech.aidexx.equil.mmoll");
        coOptedPackagesAll.add("com.microtech.aidexx.diaexport.mmoll");
        coOptedPackagesAll.add("com.microtech.aidexx.smart.mmoll"); //for microtech Brazil version
        coOptedPackagesAll.add("com.microtech.aidexx.grx1.mmoll");
        coOptedPackagesAll.add("com.ottai.seas");
        coOptedPackagesAll.add("com.microtech.aidexx"); //for microtech china version
        coOptedPackagesAll.add("com.sisensing.eco"); //for SiSensing Eco China version
        coOptedPackagesAll.add("com.sisensing.companion.seas");
        coOptedPackagesAll.add("com.ottai.tag"); // //for ottai china version
        coOptedPackagesAll.add("com.senseonics.eversense365.us");
        coOptedPackagesAll.add("com.kakaohealthcare.pasta"); // Experiment
        coOptedPackagesAll.add("com.sinocare.cgm.ce");
        coOptedPackagesAll.add("com.sinocare.ican.health.ce");
        coOptedPackagesAll.add("com.sinocare.ican.health.ru");
        coOptedPackagesAll.add("com.sino.care");
        coOptedPackagesAll.add("com.suswel.ai");
        coOptedPackagesAll.add("com.glucotech.app.android");
        coOptedPackagesAll.add("com.diabeloop.dblg2");

        companionAppIoBPackages.add("com.insulet.myblue.pdm");
        companionAppIoBPackages.add("com.medtronic.diabetes.minimedmobile.eu");

        // The IoB value should be captured into the first match group.
        // English localization of the Omnipod 5 App
        companionAppIoBRegexes.add(Pattern.compile("IOB: ([\\d\\.,]+) U"));

        // MiniMed Mobile (EU): All locales handled
        // ("Active Insulin" label and "1.234 U" are separate TextViews)
        val numberPattern = "\\p{Nd}+[.,\u066B]\\p{Nd}+";  // Any unicode digits separated by dot, comma, or Arabic "٫"
        val suffixPattern = String.join("|",
            " U", " IE", " J", " E", " e", " j", " Ü", " единици",  // Space before unit (most locales)
            "U",                                                    // No space before unit (ko, zh)
            " j\\.", " Ед\\.", " Од\\.",                            // Dot after unit (sk, ru, uk)
            " \u05D9\u05D7'",                                       // Hebrew: יח'
            " \u0648");                                             // Arabic: و
        companionAppIoBRegexes.add(Pattern.compile("^(" + numberPattern + ")(" + suffixPattern + ")$"));
    }

    @Override
    public void onNotificationPosted(final StatusBarNotification sbn) {
        val fromPackage = sbn.getPackageName();
        if (coOptedPackages.contains(fromPackage)) {
            if (getDexCollectionType() == UiBased) {
                if (!isPackageAllowed(fromPackage, false)) {
                    return;
                }
                UserError.Log.d(TAG, "Notification from: " + fromPackage);
                if (sbn.isOngoing() || coOptedPackagesAll.contains(fromPackage)) {
                    lastPackage = fromPackage;
                    processNotification(sbn.getNotification());
                    BlueTails.immortality();
                }
            } else {
                if (JoH.pratelimit("warn-notification-access", 7200)) {
                    UserError.Log.wtf(TAG, "Receiving notifications that we are not enabled to process: " + fromPackage);
                }
            }
        }

        if (companionAppIoBPackages.contains(fromPackage)) {
            if (!isPackageAllowed(fromPackage, true)) {
                return;
            }
            processCompanionAppIoBNotification(sbn.getNotification());
        }
    }

    private void processCompanionAppIoBNotification(final Notification notification) {
        if (notification == null) {
            UserError.Log.e(TAG, "Null notification");
            return;
        }
        if (notification.contentView != null) {
            processCompanionAppIoBNotificationCV(notification.contentView);
        } else {
            processCompanionAppIoBNotificationTitle(notification);
        }
    }

    private void processCompanionAppIoBNotificationTitle(final Notification notification) {
        Double iob = null;
        try {
            String notificationTitle = notification.extras.getString("android.title");
            iob = parseIoB(notificationTitle);

            if (iob != null) {
                if (debug) UserError.Log.d(TAG, "Inserting new IoB value extracted from title: " + iob);
                PumpStatus.setBolusIoB(iob);
            }
        } catch (Exception e) {
            UserError.Log.e(TAG, "exception in processCompanionAppIoBNotificationTitle: " + e);
        }
    }
    private void processCompanionAppIoBNotificationCV(final RemoteViews cview) {
        if (cview == null) return;
        val applied = cview.apply(this, null);
        val root = (ViewGroup) applied.getRootView();
        val texts = new ArrayList<TextView>();
        getTextViews(texts, root);
        if (debug) UserError.Log.d(TAG, "Text views: " + texts.size());
        Double iob = null;
        try {
            for (val view : texts) {
                val tv = (TextView) view;
                String text = tv.getText() != null ? tv.getText().toString() : "";
                val desc = tv.getContentDescription() != null ? tv.getContentDescription().toString() : "";
                if (debug) UserError.Log.d(TAG, "Examining: >" + text + "< : >" + desc + "<");
                iob = parseIoB(text);
                if (iob != null) {
                    break;
                }
            }

            if (iob != null) {
                if (debug) UserError.Log.d(TAG, "Inserting new IoB value extracted from CV: " + iob);
                PumpStatus.setBolusIoB(iob);
            }
        } catch (Exception e) {
            UserError.Log.e(TAG, "exception in processCompanionAppIoBNotificationCV: " + e);
        }

        texts.clear();
    }

    Double parseIoB(final String value) {
        for (Pattern pattern : companionAppIoBRegexes) {
            Matcher matcher = pattern.matcher(value);

            if (matcher.find()) {
                return JoH.tolerantParseDouble(matcher.group(1));
            }
        }

        return null;
    }

    @Override
    public void onNotificationRemoved(final StatusBarNotification sbn) {
        //
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return super.onBind(intent);
    }

    private void processNotification(final Notification notification) {
        if (notification == null) {
            UserError.Log.e(TAG, "Null notification");
            return;
        }
        JoH.dumpBundle(notification.extras, TAG);
        if (notification.contentView != null) {
            val cid = notification.getChannelId();
            UserError.Log.d(TAG, "Channel ID: " + cid);
            processRemote(notification.contentView);
        } else {
            int mgdl;
            String t;
            if (notification.extras != null
                    && (isValidString(t = notification.extras.getString(Notification.EXTRA_TITLE)))
                    && (mgdl = tryExtractString(t)) > 0) {
                handleNewValue(mgdl);
            } else {
                UserError.Log.e(TAG, "Content is empty");
            }
        }
    }

    private boolean isValidString(String str) {
        return str != null && !str.trim().isEmpty();
    }

    String filterString(final String value) {
        if (lastPackage == null) return value;
        switch (lastPackage) {
            default:
                return (basicFilterString(arrowFilterString(value)))
                        .trim();
        }
    }

    String basicFilterString(final String value) {
        return value
                .replace("\u00a0", " ")
                .replace("\u2060", "")
                .replace("\\", "/")
                .replace("当前血糖:", "")
                .replace("mmol/L", "")
                .replace("mmol/l", "")
                .replace("mg/dL", "")
                .replace("mg/dl", "")
                .replace("≤", "")
                .replace("≥", "");
    }

    String arrowFilterString(final String value) {
        return filterUnicodeRange(filterUnicodeRange(filterUnicodeRange(filterUnicodeRange(value,
                '\u2190', '\u21FF'),
                '\u2700', '\u27BF'),
                '\u2900', '\u297F'),
                '\u2B00', '\u2BFF');
    }

    public String filterUnicodeRange(final String input, final char bottom, final char top) {
        if (bottom > top) {
            throw new RuntimeException("bottom and top of character range invalid");
        }
        val filtered = new StringBuilder(input.length());
        for (final char c : input.toCharArray()) {
            if (c < bottom || c > top) {
                filtered.append(c);
            }
        }
        return filtered.toString();
    }

    @SuppressWarnings("UnnecessaryLocalVariable")
    private boolean processRemote(final RemoteViews cview) {
        if (cview == null) return false;
        val applied = cview.apply(this, null);
        val root = (ViewGroup) applied.getRootView();
        val texts = new ArrayList<TextView>();
        getTextViews(texts, root);
        UserError.Log.d(TAG, "Text views: " + texts.size());
        int matches = 0;
        int mgdl = 0;
        for (val view : texts) {
            try {
                val tv = (TextView) view;
                val text = tv.getText() != null ? tv.getText().toString() : "";
                val desc = tv.getContentDescription() != null ? tv.getContentDescription().toString() : "";
                UserError.Log.d(TAG, "Examining: >" + text + "< : >" + desc + "<");
                val lmgdl = tryExtractString(text);
                if (lmgdl > 0) {
                    mgdl = lmgdl;
                    matches++;
                }
            } catch (Exception e) {
                //
            }
        }
        texts.clear();
        if (matches == 0) {
            UserError.Log.d(TAG, "Did not find any matches");
        } else if (matches > 1) {
            UserError.Log.e(TAG, "Found too many matches: " + matches);
        } else {
            handleNewValue(mgdl);
            return true;
        }
        return false;
    }

    int tryExtractString(final String text) {
        int mgdl = -1;
        try {
            val lower = text != null ? text.toLowerCase() : "";
            val textMmol = lower.contains("mmol");
            val textMgdl = lower.contains("mg/d");

            val explicitMmol = textMmol || (!textMgdl && packageNameContainsMmol(lastPackage));

            val ftext = filterString(text);

            if (!textMgdl && isValidMmol(ftext)) {
                // The notification does not contain mg/dL and there is a decimal point
                val result = JoH.tolerantParseDouble(ftext, -1);
                if (result != -1 && (explicitMmol || result < UNIT_DEDUCTION_THRESHOLD)) {
                    // Either the package name or the notification indicates mmol or the value is less than the deduction threshold
                    mgdl = (int) Math.round(Unitized.mgdlConvert(result));
                }
            } else {
                // Either the notification contains mg/dL or there is no decimal point
                val parsed = JoH.tolerantParseInt(ftext, -1);
                if (parsed != -1) {
                    if (explicitMmol && parsed < UNIT_DEDUCTION_THRESHOLD) {
                        // Either the package name or the notification indicates mmol and the value is less than the deduction threshold
                        mgdl = (int) Math.round(Unitized.mgdlConvert(parsed));
                    } else if (!explicitMmol && parsed > UNIT_DEDUCTION_THRESHOLD) {
                        // Neither the package name nor the notification indicates mmol and the value is greater than the deduction threshold
                        mgdl = parsed;
                    }
                }
            }
        } catch (Exception e) {
            UserError.Log.d(TAG, "Got exception in tryExtractString: " + e);
        }
        return mgdl;
    }

    private static boolean packageNameContainsMmol(final String pkg) {
        if (pkg == null) return false;
        return pkg.toLowerCase().contains("mmol");
    }

    boolean handleNewValue(final int mgdl) {
        val timestamp = JoH.tsl();
        return handleNewValue(timestamp, mgdl);
    }

    boolean handleNewValue(final long timestamp, final int mgdl) {
        Sensor.createDefaultIfMissing();

        UserError.Log.d(TAG, "Found specific value: " + mgdl);

        if ((mgdl >= 40 && mgdl <= 405)) {
            val grace = DexCollectionType.getCurrentSamplePeriod() * 4;
            val recentbt = msSince(lastReadingTimestamp) < grace;
            val dedupe = (!recentbt && isDifferentToLast(mgdl)) ? Constants.SECOND_IN_MS * 10
                    : DexCollectionType.getCurrentDeduplicationPeriod();
            val period = recentbt ? grace : dedupe;
            val existing = BgReading.getForPreciseTimestamp(timestamp, period, false);
            if (existing == null) {
                if (isJammed(mgdl)) {
                    UserError.Log.wtf(TAG, "Apparently value is jammed at: " + mgdl);
                } else {
                    UserError.Log.d(TAG, "Inserting new value");
                    PersistentStore.setLong(UI_BASED_STORE_LAST_VALUE, mgdl);
                    val bgr = BgReading.bgReadingInsertFromG5(mgdl, timestamp);
                    if (bgr != null) {
                        bgr.find_slope();
                        bgr.noRawWillBeAvailable();
                        bgr.injectDisplayGlucose(BestGlucose.getDisplayGlucose());
                        return true;
                    }
                }
            } else {
                UserError.Log.d(TAG, "Duplicate value: " + existing.timeStamp());
            }
        } else {
            UserError.Log.wtf(TAG, "Glucose value outside acceptable range: " + mgdl);
        }
        return false;
    }

    static boolean isValidMmol(final String text) {
        return text.matches("[0-9]+[.,][0-9]+");
    }

    private boolean shouldAllowTimeOffsetChange(final int mgdl) {
        return isDifferentToLast(mgdl); // TODO do we need to rate limit this or not?
    }

    // note this method only checks existing stored data
    private boolean isDifferentToLast(final int mgdl) {
        val previousValue = PersistentStore.getLong(UI_BASED_STORE_LAST_VALUE);
        return previousValue != mgdl;
    }

    // note this method actually updates the stored value
    private boolean isJammed(final int mgdl) {
        val previousValue = PersistentStore.getLong(UI_BASED_STORE_LAST_VALUE);
        if (previousValue == mgdl) {
            PersistentStore.incrementLong(UI_BASED_STORE_LAST_REPEAT);
        } else {
            PersistentStore.setLong(UI_BASED_STORE_LAST_REPEAT, 0);
        }
        val lastRepeat = PersistentStore.getLong(UI_BASED_STORE_LAST_REPEAT);
        UserError.Log.d(TAG, "Last repeat: " + lastRepeat);
        return lastRepeat > jamThreshold();
    }

    private int jamThreshold() {
        if (lastPackage != null) {
            if (lastPackage.startsWith("com.medtronic")) return 9;
        }
        return 6;
    }

    private void getTextViews(final List<TextView> output, final ViewGroup parent) {
        val children = parent.getChildCount();
        for (int i = 0; i < children; i++) {
            val view = parent.getChildAt(i);
            if (view.getVisibility() == View.VISIBLE) {
                if (view instanceof TextView) {
                    output.add((TextView) view);
                } else if (view instanceof ViewGroup) {
                    getTextViews(output, (ViewGroup) view);
                }
            }
        }
    }

    public static void onEnableCheckPermission(final Activity activity) {
        if (DexCollectionType.getDexCollectionType() == UiBased) {
            UserError.Log.d(TAG, "Detected that we are enabled");
            switchToAndEnable(activity);
        }
    }

    public static SharedPreferences.OnSharedPreferenceChangeListener getListener(final Activity activity) {
        return (prefs, key) -> {
            if (key.equals(DexCollectionType.DEX_COLLECTION_METHOD)) {
                try {
                    onEnableCheckPermission(activity);
                } catch (Exception e) {
                    //
                }
            }
            if (key.equals(COMPANION_APP_IOB_ENABLED_PREFERENCE_KEY)) {
                try {
                    enableNotificationService(activity);
                } catch (Exception e) {
                    UserError.Log.e(TAG, "Exception when enabling NotificationService: " + e);
                }
            }
        };
    }

    public static void switchToAndEnable(final Activity activity) {
        DexCollectionType.setDexCollectionType(UiBased);
        Sensor.createDefaultIfMissing();
        enableNotificationService(activity);
    }

    private static void enableNotificationService(final Activity activity) {
        if (!isNotificationServiceEnabled()) {
            JoH.show_ok_dialog(activity, gs(R.string.please_allow_permission),
                    gs(R.string.notification_listener_permission_explanation),
                    () -> activity.startActivity(new Intent(ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        }
    }

    private static boolean isNotificationServiceEnabled() {
        val pkgName = xdrip.getAppContext().getPackageName();
        val flat = Settings.Secure.getString(xdrip.getAppContext().getContentResolver(),
                ENABLED_NOTIFICATION_LISTENERS);
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":");
            for (val name : names) {
                final ComponentName cn = ComponentName.unflattenFromString(name);
                if (cn != null) {
                    if (TextUtils.equals(pkgName, cn.getPackageName())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static java.lang.ref.WeakReference<Activity> foregroundActivityRef = new java.lang.ref.WeakReference<>(null);

    public static void setForegroundActivity(@Nullable final Activity activity) {
        foregroundActivityRef = new java.lang.ref.WeakReference<>(activity);
    }

    static boolean isPackageAllowed(final String fromPackage, final boolean forIoB) {
        val chosenKey = forIoB ? UI_BASED_CHOSEN_IOB_PACKAGE : UI_BASED_CHOSEN_BG_PACKAGE;
        val chosen = PersistentStore.getString(chosenKey);
        if (!chosen.isEmpty()) {
            return fromPackage.equals(chosen);
        }

        val candidates = getCandidatePackages(forIoB, fromPackage);
        val pendingKey = forIoB ? UI_BASED_PENDING_IOB_PACKAGES : UI_BASED_PENDING_BG_PACKAGES;
        if (candidates.size() <= 1) {
            PersistentStore.setString(pendingKey, "");
            return true;
        }

        PersistentStore.setString(pendingKey, TextUtils.join(",", candidates));

        val fgActivity = foregroundActivityRef.get();
        if (fgActivity != null && !fgActivity.isFinishing()) {
            JoH.runOnUiThread(() -> showCollisionDialogIfNeeded(fgActivity, null));
        }

        if (JoH.pratelimit("uibased-collision-notify-" + forIoB, 300)) {
            val intent = new Intent(xdrip.getAppContext(), Home.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            JoH.showNotification(
                    gs(R.string.companion_app_collision_title),
                    gs(R.string.companion_app_collision_message),
                    PendingIntent.getActivity(xdrip.getAppContext(), COLLISION_NOTIFICATION_ID, intent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE),
                    COLLISION_NOTIFICATION_ID,
                    true, true, false);
        }
        return false;
    }

    public static List<String> getCandidatePackages(final boolean forIoB, @Nullable final String extraPackage) {
        val sourceSet = forIoB ? companionAppIoBPackages : coOptedPackages;
        val pm = xdrip.getAppContext().getPackageManager();
        val found = new LinkedHashSet<String>();
        if (extraPackage != null && sourceSet.contains(extraPackage)) {
            found.add(extraPackage);
        }
        for (val pkg : sourceSet) {
            try {
                pm.getApplicationInfo(pkg, 0);
                found.add(pkg);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return new ArrayList<>(found);
    }

    public static boolean isCompanionIoBEnabled() {
        return Pref.getBooleanDefaultFalse(COMPANION_APP_IOB_ENABLED_PREFERENCE_KEY);
    }

    public static boolean shouldShowBgResetButton() {
        return !PersistentStore.getString(UI_BASED_CHOSEN_BG_PACKAGE).isEmpty()
                || (getDexCollectionType() == UiBased && getCandidatePackages(false, null).size() > 1);
    }

    public static boolean shouldShowIoBResetButton() {
        return !PersistentStore.getString(UI_BASED_CHOSEN_IOB_PACKAGE).isEmpty()
                || (isCompanionIoBEnabled() && getCandidatePackages(true, null).size() > 1);
    }

    public static String getActiveOrChosenBgPackage() {
        return getActiveOrChosenPackage(false);
    }

    public static String getActiveOrChosenIoBPackage() {
        return getActiveOrChosenPackage(true);
    }

    private static String getActiveOrChosenPackage(final boolean forIoB) {
        val chosen = PersistentStore.getString(forIoB ? UI_BASED_CHOSEN_IOB_PACKAGE : UI_BASED_CHOSEN_BG_PACKAGE);
        if (!chosen.isEmpty()) {
            return chosen;
        }
        val candidates = getCandidatePackages(forIoB, null);
        return candidates.size() == 1 ? candidates.get(0) : "";
    }

    public static void clearChosenPackage(final boolean forIoB) {
        val chosenKey = forIoB ? UI_BASED_CHOSEN_IOB_PACKAGE : UI_BASED_CHOSEN_BG_PACKAGE;
        val pendingKey = forIoB ? UI_BASED_PENDING_IOB_PACKAGES : UI_BASED_PENDING_BG_PACKAGES;
        PersistentStore.setString(chosenKey, "");
        PersistentStore.setString(pendingKey, "");

        val enabled = forIoB ? isCompanionIoBEnabled() : (getDexCollectionType() == UiBased);
        if (enabled) {
            val candidates = getCandidatePackages(forIoB, null);
            if (candidates.size() > 1) {
                PersistentStore.setString(pendingKey, TextUtils.join(",", candidates));
            }
        }
        if (PersistentStore.getString(UI_BASED_PENDING_BG_PACKAGES).isEmpty()
                && PersistentStore.getString(UI_BASED_PENDING_IOB_PACKAGES).isEmpty()) {
            JoH.cancelNotification(COLLISION_NOTIFICATION_ID);
        }
    }

    private static AlertDialog activeCollisionDialog = null;

    public static void showCollisionDialogIfNeeded(final Activity activity, @Nullable final Runnable onChosenCallback) {
        if (activity == null || activity.isFinishing()) return;
        if (activeCollisionDialog != null && activeCollisionDialog.isShowing()) return;

        final boolean forIoB;
        if (!PersistentStore.getString(UI_BASED_PENDING_BG_PACKAGES).isEmpty()
                && PersistentStore.getString(UI_BASED_CHOSEN_BG_PACKAGE).isEmpty()) {
            forIoB = false;
        } else if (!PersistentStore.getString(UI_BASED_PENDING_IOB_PACKAGES).isEmpty()
                && PersistentStore.getString(UI_BASED_CHOSEN_IOB_PACKAGE).isEmpty()) {
            forIoB = true;
        } else {
            return;
        }

        // Re-check live installed packages in case one was uninstalled before opening the dialog
        val liveCandidates = getCandidatePackages(forIoB, null);
        val pendingKey = forIoB ? UI_BASED_PENDING_IOB_PACKAGES : UI_BASED_PENDING_BG_PACKAGES;
        if (liveCandidates.size() <= 1) {
            PersistentStore.setString(pendingKey, "");
            JoH.cancelNotification(COLLISION_NOTIFICATION_ID);
            if (onChosenCallback != null) {
                onChosenCallback.run();
            }
            return;
        }

        val packages = liveCandidates.toArray(new String[0]);
        final int[] selectedIndex = {0};
        activeCollisionDialog = new AlertDialog.Builder(activity)
                .setTitle(forIoB ? R.string.companion_app_choose_iob_title : R.string.companion_app_choose_bg_title)
                .setSingleChoiceItems(packages, 0, (dialog, which) -> selectedIndex[0] = which)
                .setCancelable(true)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.ok, (dialog, which) -> {
                    val chosen = packages[selectedIndex[0]];
                    PersistentStore.setString(forIoB ? UI_BASED_CHOSEN_IOB_PACKAGE : UI_BASED_CHOSEN_BG_PACKAGE, chosen);
                    PersistentStore.setString(pendingKey, "");
                    JoH.cancelNotification(COLLISION_NOTIFICATION_ID);
                    if (onChosenCallback != null) {
                        onChosenCallback.run();
                    }
                })
                .setOnDismissListener(dialog -> activeCollisionDialog = null)
                .show();
    }

}
