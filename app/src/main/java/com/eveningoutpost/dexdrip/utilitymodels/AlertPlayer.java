package com.eveningoutpost.dexdrip.utilitymodels;

import static com.eveningoutpost.dexdrip.Home.startWatchUpdaterService;
import static com.eveningoutpost.dexdrip.models.JoH.delayedMediaPlayerRelease;
import static com.eveningoutpost.dexdrip.models.JoH.pratelimit;
import static com.eveningoutpost.dexdrip.models.JoH.setMediaDataSource;
import static com.eveningoutpost.dexdrip.models.JoH.stopAndReleasePlayer;
import static com.eveningoutpost.dexdrip.receiver.InfoContentProvider.ping;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import androidx.preference.PreferenceManager;
import androidx.core.app.NotificationCompat;

import com.eveningoutpost.dexdrip.GcmActivity;
import com.eveningoutpost.dexdrip.Home;
import com.eveningoutpost.dexdrip.models.ActiveBgAlert;
import com.eveningoutpost.dexdrip.models.AlertType;
import com.eveningoutpost.dexdrip.models.JoH;
import com.eveningoutpost.dexdrip.models.UserError;
import com.eveningoutpost.dexdrip.models.UserError.Log;
import com.eveningoutpost.dexdrip.R;
import com.eveningoutpost.dexdrip.services.SnoozeOnNotificationDismissService;
import com.eveningoutpost.dexdrip.SnoozeActivity;
import com.eveningoutpost.dexdrip.SnoozeLockScreenActivity;
import com.eveningoutpost.dexdrip.SnoozeOverlayActivity;
import com.eveningoutpost.dexdrip.utilitymodels.pebble.PebbleWatchSync;
import com.eveningoutpost.dexdrip.eassist.AlertTracker;
import com.eveningoutpost.dexdrip.ui.FlashLight;
import com.eveningoutpost.dexdrip.ui.helpers.AudioFocusType;
import com.eveningoutpost.dexdrip.utils.PowerStateReceiver;
import com.eveningoutpost.dexdrip.watch.lefun.LeFun;
import com.eveningoutpost.dexdrip.watch.lefun.LeFunEntry;
import com.eveningoutpost.dexdrip.watch.miband.MiBand;
import com.eveningoutpost.dexdrip.watch.miband.MiBandEntry;
import com.eveningoutpost.dexdrip.watch.thinjam.BlueJayEntry;
import com.eveningoutpost.dexdrip.wearintegration.Amazfitservice;
import com.eveningoutpost.dexdrip.services.broadcastservice.BroadcastEntry;
import com.eveningoutpost.dexdrip.wearintegration.WatchUpdaterService;
import com.eveningoutpost.dexdrip.services.broadcastservice.Const;
import com.eveningoutpost.dexdrip.xdrip;

import java.util.Date;
import java.util.concurrent.atomic.AtomicReferenceFieldUpdater;

import lombok.Getter;


// A helper class to create the mediaplayer on the UI thread.
// This is needed in order for the callbackst to work.
class MediaPlayerCreaterHelper {

    private final static String TAG = MediaPlayerCreaterHelper.class.getSimpleName();
    private final Object creationThreadLock = new Object();
    private volatile boolean mplayerCreated_ = false;
    private volatile MediaPlayer mediaPlayer_ = null;

    synchronized MediaPlayer createMediaPlayer(Context ctx) {
        if (isUiThread()) {
            return new MediaPlayer();
        }

        mplayerCreated_ = false;
        mediaPlayer_ = null;
        Handler mainHandler = new Handler(ctx.getMainLooper());

        // TODO use JoH run on ui thread
        Runnable myRunnable = new Runnable() {
            @Override
            public void run() {
                synchronized(creationThreadLock) {
                    try {
                        mediaPlayer_ = new MediaPlayer();
                        Log.i(TAG, "media player created");
                    } finally {
                        mplayerCreated_ = true;
                        creationThreadLock.notifyAll();
                    }

                }
            }
        };
        mainHandler.post(myRunnable);


        try {
            synchronized(creationThreadLock) {
                // TODO thread deadlock possible here?
                while(mplayerCreated_ == false) {
                    creationThreadLock.wait(30 * Constants.SECOND_IN_MS);
                }
            }
        } catch (InterruptedException e) {
            Log.e(TAG, "Caught exception", e);
        }
        return mediaPlayer_;
    }

    boolean isUiThread() {
        return Looper.myLooper() == Looper.getMainLooper();
    }
}

public class AlertPlayer {

    private volatile static AlertPlayer alertPlayerInstance;
    private final static String TAG = AlertPlayer.class.getSimpleName();
    private volatile MediaPlayer mediaPlayer = null;
    private final AudioManager manager = (AudioManager)xdrip.getAppContext().getSystemService(Context.AUDIO_SERVICE);
    public static volatile String activeTag = ""; // Tag for the currently active sound or vibration event
    volatile int volumeBeforeAlert = -1;
    volatile int volumeForThisAlert = -1;

    final static int ALERT_PROFILE_HIGH = 1;
    final static int ALERT_PROFILE_ASCENDING = 2;
    final static int ALERT_PROFILE_MEDIUM = 3;
    final static int ALERT_PROFILE_VIBRATE_ONLY = 4;
    final static int ALERT_PROFILE_SILENT = 5;

    // when ascending how many minutes since alert started do we wait before escalating
    final static int MAX_VIBRATING_MINUTES = 2;
    final static int MAX_ASCENDING_MINUTES = 5;

    // Ascending without delay profile
    final static float NODELAY_ASCENDING_INTERCEPT = 0.3333f; // Lower volumes are silent on some phones.
    final static float NODELAY_ASCENDING_SLOPE = 0.166675f; // So that the volume reaches 1 (max) in 4 steps (1-2-3-4-5) since in most cases, we have a new reading once every 5 minutes.

    public int streamType = AudioManager.STREAM_MUSIC;

    private final AudioManager.OnAudioFocusChangeListener focusChangeListener =
            focusChange -> Log.d(TAG, "Audio focus changes to: " + focusChange);

    public static synchronized AlertPlayer getPlayer() {
        if(alertPlayerInstance == null) {
            Log.i(TAG,"getPlayer: Creating a new AlertPlayer");
            alertPlayerInstance = new AlertPlayer();
        } else {
            Log.i(TAG,"getPlayer: Using existing AlertPlayer");
        }
        return alertPlayerInstance;
    }

    public static void defaultSnooze() {
        AlertPlayer.getPlayer().Snooze(xdrip.getAppContext(), -1);
    }

    private void requestAudioFocus() {
        try {
            final int focus = AudioFocusType.getAlarmAudioFocusType();
            if (focus != 0) {
                UserError.Log.d(TAG, "Calling request audio focus");
                manager.requestAudioFocus(focusChangeListener, streamType, focus);
            }
        } catch (Exception e) {
            UserError.Log.wtf(TAG, "Failed to get audio focus: " + e);
        }
    }

    private void releaseAudioFocus() {
        UserError.Log.d(TAG, "Calling release audio focus");
        try {
            manager.abandonAudioFocus(focusChangeListener);
        } catch (Exception e) {
            UserError.Log.wtf(TAG, "Failed to release audio focus: " + e);
        }
    }

    public synchronized void startAlert(Context ctx, boolean trendingToAlertEnd, AlertType newAlert, String bgValue) {
        startAlert(ctx, trendingToAlertEnd, newAlert, bgValue, Pref.getBooleanDefaultFalse("start_snoozed")); // for start snoozed by default!
    }

    public synchronized  void startAlert(Context ctx, boolean trendingToAlertEnd, AlertType newAlert, String bgValue , boolean start_snoozed)  {
        Log.d(TAG, "startAlert called, Threadid " + Thread.currentThread().getId());
        if (trendingToAlertEnd) {
            Log.d(TAG, "startAlert: This alert is trending to it's end will not do anything");
            return;
        }

        stopAlert(ctx, true, false);

        long nextAlertTime = newAlert.getNextAlertTime(ctx);

        ActiveBgAlert.Create(newAlert.uuid, start_snoozed, nextAlertTime);
        if (!start_snoozed) VibrateNotifyMakeNoise(ctx, newAlert, bgValue, 0);
        ping("alarm");
        AlertTracker.evaluate();
    }

    public synchronized void stopAlert(Context ctx, boolean ClearData, boolean clearIfSnoozeFinished) {
        stopAlert(ctx, ClearData, clearIfSnoozeFinished, true);
    }

    public synchronized void stopAlert(Context ctx, boolean ClearData, boolean clearIfSnoozeFinished, boolean cancelNotification) {
        activeTag = "";

        Log.d(TAG, "stopAlert: stop called ClearData " + ClearData + "  ThreadID " + Thread.currentThread().getId());
        if (ClearData) {
            ActiveBgAlert.ClearData();
        }
        if (clearIfSnoozeFinished) {
            ActiveBgAlert.ClearIfSnoozeFinished();
        }
        if (cancelNotification) {
            notificationDismiss(ctx);
        }
        if (mediaPlayer != null) {
            stopAndReleasePlayer(mediaPlayer);
            mediaPlayer = null;
        }
        revertCurrentVolume(streamType); // Make sure activeTag is set to empty before this line.
        releaseAudioFocus();
        ping("alarm");
    }

    // only do something if an alert is active - only call from interactive
    public synchronized boolean OpportunisticSnooze() {
        return OpportunisticSnooze(false);
    }

    // noToast: the caller gives its own feedback, or deliberately none
    public synchronized boolean OpportunisticSnooze(final boolean noToast) {
        if (JoH.ratelimit("opp-snooze-check", 3)) {
            if (ActiveBgAlert.getOnly() != null) {
                // there is an alert so do something
                UserError.Log.ueh(TAG, "Opportunistic snooze attempted to snooze alert");
                Snooze(xdrip.getAppContext(), -1);
                if (!noToast && JoH.ratelimit("opportunistic-snooze-toast", 300)) {
                    JoH.static_toast_long("Opportunistic Snooze");
                }
                return true;
            }
        }
        return false;
    }

    //  default signature for user initiated interactive snoozes only
    public synchronized void Snooze(Context ctx, int repeatTime) {
        Snooze(ctx, repeatTime, true);

        BlueJayEntry.cancelNotifyIfEnabled();

        if (Pref.getBooleanDefaultFalse("bg_notifications_watch") ) {
            startWatchUpdaterService(ctx, WatchUpdaterService.ACTION_SNOOZE_ALERT, TAG, "repeatTime", "" + repeatTime);
        }
        if (Pref.getBooleanDefaultFalse("pref_amazfit_enable_key")
                && Pref.getBooleanDefaultFalse("pref_amazfit_BG_alert_enable_key")) {
            Amazfitservice.start("xDrip_AlarmCancel");
        }

        BroadcastEntry.cancelAlert();
        ping("alarm");
    }

    public synchronized void Snooze(Context ctx, int repeatTime, boolean from_interactive) {
        Log.i(TAG, "Snooze called repeatTime = " + repeatTime);
        stopAlert(ctx, false, false);
        ActiveBgAlert activeBgAlert = ActiveBgAlert.getOnly();
        if (activeBgAlert == null) {
            Log.e(TAG, "Error, snooze was called but no alert is active.");
            if (from_interactive) GcmActivity.sendSnoozeToRemote();
            return;
        }
        if (repeatTime == -1) {
            repeatTime = GuessDefaultSnoozeTime();
        }
        activeBgAlert.snooze(repeatTime);
        if (from_interactive) GcmActivity.sendSnoozeToRemote();
    }

    public synchronized int GuessDefaultSnoozeTime() {
        int repeatTime;
        // try to work out default
        AlertType alert = ActiveBgAlert.alertTypegetOnly();
        if (alert != null) {
            repeatTime = alert.default_snooze;
            Log.d(TAG, "Selecting default snooze time: " + repeatTime);
        } else {
            repeatTime = 30; // pick a number if we cannot even find the default
            Log.e(TAG, "Cannot even find default snooze time so going with: " + repeatTime);
        }

        return repeatTime;
    }

    public synchronized void PreSnooze(Context ctx, String uuid, int repeatTime) {
        Log.i(TAG, "PreSnooze called repeatTime = "+ repeatTime);
        stopAlert(ctx, true, false);
        ActiveBgAlert.Create(uuid, true, new Date().getTime() + repeatTime * 60000);
        ActiveBgAlert activeBgAlert = ActiveBgAlert.getOnly();
        if (activeBgAlert  == null) {
            Log.wtf(TAG, "Just created the alert, where did it go...");
            return;
        }
        activeBgAlert.snooze(repeatTime);
    }

    // Check the state and alarm if needed
    public void ClockTick(Context ctx, boolean trendingToAlertEnd, String bgValue)
    {
        if (trendingToAlertEnd) {
            Log.d(TAG,"ClockTick: This alert is trending to it's end will not do anything");
            return;
        }
        ActiveBgAlert activeBgAlert = ActiveBgAlert.getOnly();
        if (activeBgAlert  == null) {
            // Nothing to do ...
            return;
        }
        if(activeBgAlert.ready_to_alarm()) {
            stopAlert(ctx, false, false, false); // also don't cancel notification

            final int minutesFromStartPlaying = activeBgAlert.getAndUpdateAlertingMinutes();
            final AlertType alert = AlertType.get_alert(activeBgAlert.alert_uuid);
            if (alert == null) {
                Log.d(TAG, "ClockTick: The alert was already deleted... will not play");
                ActiveBgAlert.ClearData();
                return;
            }
            Log.d(TAG,"ClockTick: Playing the alert again");
            long nextAlertTime = alert.getNextAlertTime(ctx);
            activeBgAlert.updateNextAlertAt(nextAlertTime);

            VibrateNotifyMakeNoise(ctx, alert, bgValue, minutesFromStartPlaying);
            AlertTracker.evaluate();
        }

    }


    protected synchronized void playFile(final Context ctx, final String fileName, final float volumeFrac, final boolean forceSpeaker, final boolean overrideSilentMode, final int priority, final String tag) {
        int currentPriority = getPriority(activeTag);

        // Case 1: BLOCKING (New sound is lower priority than the one currently making noise)
        if (playerIsPlaying() && currentPriority > priority) {
            UserError.Log.e(TAG, tag + " ignored. " + activeTag + " (P" + currentPriority + ") is playing.");
            return;
        }

        // Case 2: PREEMPTING (New sound is higher/equal priority and something is already active)
        if (!activeTag.isEmpty()) {
            UserError.Log.e(TAG, tag + " stopping audio/vibe for " + activeTag);
            if (mediaPlayer != null) {
                stopAndReleasePlayer(mediaPlayer);
            }
            JoH.cancelVibrate();
        }

        Log.i(TAG, "playFile: called fileName = " + fileName);
        if (volumeFrac <= 0) {
            UserError.Log.e(TAG, "Not playing file " + fileName + " as requested volume is " + volumeFrac);
            return;
        }

        activeTag = tag; // Set tag here so volume management knows an alert is active

        mediaPlayer = new MediaPlayerCreaterHelper().createMediaPlayer(ctx);
        if (mediaPlayer == null) {
            Log.wtf(TAG, "MediaPlayerCreaterHelper().createMediaPlayer failed !!");
            activeTag = ""; // Clear the lock
            return;
        }

        if (Pref.getBooleanDefaultFalse("wake_phone_during_alerts")) {
            mediaPlayer.setWakeMode(ctx, PowerManager.FULL_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP);
        }

        mediaPlayer.setOnCompletionListener(mp -> {
            Log.i(TAG, "playFile: onCompletion called (finished playing) ");
            activeTag = "";
            discardPlayerIfSame(mp); // mp is released below so the field must not keep pointing at it
            delayedMediaPlayerRelease(mp);
            JoH.threadSleep(300);
            revertCurrentVolume(streamType); // Make sure activeTag is set to empty before this line.
            releaseAudioFocus();
        });

        mediaPlayer.setOnErrorListener((mp, what, extra) -> {
            Log.e(TAG, "playFile: onError called (what: " + what + ", extra: " + extra);
            activeTag = "";
            discardPlayerIfSame(mp); // a player in the error state must not stay referenced
            // possibly media player error; release is handled in onCompletionListener
            return false;
        });

        boolean setDataSourceSucceeded = false;
        boolean hasCustomFile = (fileName != null && fileName.length() > 0
                && !fileName.equals("default")
                && !fileName.equals("default_notification")
                && !fileName.startsWith("content://settings/system/"));

        if (hasCustomFile) { // We have a path to the sound file.
            setDataSourceSucceeded = setMediaDataSource(ctx, mediaPlayer, Uri.parse(fileName));
            if (!setDataSourceSucceeded) {
                UserError.Log.uel(TAG, "Sound URI failed. Path: " + fileName);
            }
        }

        if (!setDataSourceSucceeded) { // The user may have chosen an item-specific default sound.
            // If the item has a dedicated default sound file, it will be identified here.
            // For now, the only item that may qualify is the reminder.  But, we may have more items here in the future for example sensor expiry.
            if ("reminder".equals(tag)) {
                setDataSourceSucceeded = setMediaDataSource(ctx, mediaPlayer, R.raw.reminder_default_notification);
                if (!setDataSourceSucceeded) {
                    UserError.Log.ueh(TAG, "Reminder default notification failed to load!");
                }
            }
        }

        if (!setDataSourceSucceeded) { // We still need to play the default sound.
            // The user may have chosen a general default sound file.
            if ("default_notification".equals(fileName)) {
                setDataSourceSucceeded = setMediaDataSource(ctx, mediaPlayer, R.raw.default_notification);
            }
            else if ("default".equals(fileName) || (fileName != null && fileName.startsWith("content://settings/system/")) || "".equals(fileName) || fileName == null) {
                setDataSourceSucceeded = setMediaDataSource(ctx, mediaPlayer, priority < 80 ? R.raw.default_notification : R.raw.default_alert);
            }
        }

        if (!setDataSourceSucceeded) { // We still need to play the default sound.
            // We will now play the default sound solely based on priority.
            UserError.Log.uel(TAG, "Attempting sound fallback.");
            setDataSourceSucceeded = setMediaDataSource(ctx, mediaPlayer, priority < 80 ? R.raw.default_notification : R.raw.default_alert);
        }

        if (!setDataSourceSucceeded) { // We have failed to play a sound based on priority.  This should not happen.
            UserError.Log.ueh(TAG, "Attempting default_alert safety net.");
            setDataSourceSucceeded = setMediaDataSource(ctx, mediaPlayer, R.raw.default_alert);
        }

        if (!setDataSourceSucceeded) { // This is a disaster!  We have failed to make a sound.
            Log.wtf(TAG, "FATAL: Default_alert sound failed to load!");
            activeTag = ""; // Clear the lock
            if (mediaPlayer != null) {
                stopAndReleasePlayer(mediaPlayer);
                mediaPlayer = null;
            }
            return;
        }

        streamType = forceSpeaker ? AudioManager.STREAM_ALARM : AudioManager.STREAM_MUSIC;

        try {
            requestAudioFocus();
            mediaPlayer.setAudioStreamType(streamType);
            mediaPlayer.setLooping(false);
            mediaPlayer.setOnPreparedListener(mp -> {
                adjustCurrentVolumeForAlert(streamType, volumeFrac, overrideSilentMode);
                mp.start(); // the player that got ready, even if the field has moved on
            });

            mediaPlayer.prepareAsync();
        } catch (NullPointerException e) {
            Log.wtf(TAG, "Playfile: Concurrency related null pointer exception: " + e.toString());
            handlePlaybackFailure();
        } catch (IllegalStateException e) {
            Log.wtf(TAG, "Playfile: Concurrency related illegal state exception: " + e.toString());
            handlePlaybackFailure();
        }
    }

    /**
     * Safe wrapper around MediaPlayer.isPlaying() as the native method throws
     * IllegalStateException when the player engine has been released or has
     * errored. A player in that state is by definition not making any noise so
     * we report false and drop the stale reference.
     */
    private boolean playerIsPlaying() {
        final MediaPlayer mp = mediaPlayer;
        if (mp == null) return false;
        try {
            return mp.isPlaying();
        } catch (IllegalStateException | IllegalArgumentException e) {
            Log.d(TAG, "playerIsPlaying: discarding unusable media player: " + e);
            discardPlayerIfSame(mp);
            return false;
        }
    }

    // Only null the field if it still points at the player we are done with - a
    // newer player may already have replaced it when a higher priority sound preempted us.
    private static final AtomicReferenceFieldUpdater<AlertPlayer, MediaPlayer> PLAYER =
            AtomicReferenceFieldUpdater.newUpdater(AlertPlayer.class, MediaPlayer.class, "mediaPlayer");

    private void discardPlayerIfSame(final MediaPlayer mp) {
        PLAYER.compareAndSet(this, mp, null);
    }

    // Handle fatal synchronization failure exits
    private void handlePlaybackFailure() {
        activeTag = "";
        releaseAudioFocus();
        if (mediaPlayer != null) {
            stopAndReleasePlayer(mediaPlayer);
            mediaPlayer = null;
        }
    }

    private synchronized void adjustCurrentVolumeForAlert(final int streamType, final float volumeFrac, final boolean overrideSilentMode) {
        final int maxVolume = getMaxVolume(streamType);
        if (maxVolume < 0) {
            UserError.Log.wtf(TAG, "Cannot get max volume to adjust current volume!");
            return;
        }
        if (volumeBeforeAlert == -1) {
            // Only record the volume before alert if an alert in progress hasn't done it already.
            volumeBeforeAlert = getVolume(streamType);
        }
        volumeForThisAlert = (int) (maxVolume * volumeFrac);
        Log.d(TAG, "before playing volumeBeforeAlert " + volumeBeforeAlert + " volumeForThisAlert " + volumeForThisAlert);
        // adjust volume if we are allowed and it needs adjusting
        if (volumeForThisAlert != 0
                && (volumeBeforeAlert <= 0 && overrideSilentMode)
                || (volumeBeforeAlert > 0 && volumeBeforeAlert != volumeForThisAlert)) {

            setVolume(streamType, volumeForThisAlert);
        }
    }

    private synchronized void revertCurrentVolume(final int streamType) {
        if (!activeTag.isEmpty()) {
            // Only revert the volume if we are the last alert.
            return;
        }
        final int currentVolume = getVolume(streamType);
        Log.d(TAG, "revertCurrentVolume volumeBeforeAlert " + volumeBeforeAlert + " volumeForThisAlert " + volumeForThisAlert
                + " currentVolume " + currentVolume);
        if (volumeForThisAlert == currentVolume && volumeBeforeAlert != -1 && volumeForThisAlert != -1) {
            // If the user has changed the volume, don't change it again.
            setVolume(streamType, volumeBeforeAlert);
        }
        volumeBeforeAlert = -1;
        volumeForThisAlert = -1;
    }

    private int getVolume(final int streamType) {
        try {
            return manager.getStreamVolume(streamType);
        } catch (Exception e) {
            UserError.Log.wtf(TAG, "Exception getting volume: " + e);
            return -1;
        }
    }

    private int getMaxVolume(final int streamType) {
        try {
            return manager.getStreamMaxVolume(streamType);
        } catch (Exception e) {
            UserError.Log.wtf(TAG, "Exception getting max volume: " + e);
            return -1;
        }
    }

    private void setVolume(final int streamType, final int volume) {
        if (manager == null) {
            UserError.Log.e(TAG, "AudioManager was null when doing setVolume!");
            return;
        }
        try {
            manager.setStreamVolume(streamType, volume, 0);
            Log.d(TAG, "Adjusted volume to: " + volume);
        } catch (SecurityException e) {
            if (JoH.ratelimit("sound volume error", 12000)) {
                UserError.Log.wtf(TAG, "This device does not allow us to modify the sound volume");
            }
        }
    }

    public PendingIntent notificationIntent(Context ctx, Intent intent){
        return PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

    }
    private PendingIntent snoozeIntent(Context ctx, int minsSinceStartPlaying){
        final Intent intent = new Intent(ctx, SnoozeOnNotificationDismissService.class);
        intent.putExtra("alertType", "bg_alerts");
        intent.putExtra("raisedTimeStamp", JoH.tsl());
        intent.putExtra("minsSinceStartPlaying", minsSinceStartPlaying);
        return PendingIntent.getService(ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static private int getAlertProfile(Context ctx){
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(ctx);
        String profile = prefs.getString("bg_alert_profile", "ascending");
        if(profile.equals("High")) {
            Log.i(TAG, "getAlertProfile returning ALERT_PROFILE_HIGH");
            return ALERT_PROFILE_HIGH;
        }
        if(profile.equals("ascending")) {
            Log.i(TAG, "getAlertProfile returning ALERT_PROFILE_ASCENDING");
            return ALERT_PROFILE_ASCENDING;
        }
        if(profile.equals("medium")) {
            Log.i(TAG, "getAlertProfile returning ALERT_PROFILE_MEDIUM");
            return ALERT_PROFILE_MEDIUM;
        }
        if(profile.equals("vibrate only")) {
            Log.i(TAG, "getAlertProfile returning ALERT_PROFILE_VIBRATE_ONLY");
            return ALERT_PROFILE_VIBRATE_ONLY;
        }
        if(profile.equals("Silent")) {
            Log.i(TAG, "getAlertProfile returning ALERT_PROFILE_SILENT");
            return ALERT_PROFILE_SILENT;
        }
        Log.wtf(TAG, "getAlertProfile unknown value " + profile + " ALERT_PROFILE_ASCENDING");
        return ALERT_PROFILE_ASCENDING;

    }

    public static boolean isAscendingMode(Context ctx){
        Log.d(TAG, "(getAlertProfile(ctx) == ALERT_PROFILE_ASCENDING): " + (getAlertProfile(ctx) == ALERT_PROFILE_ASCENDING));
        return getAlertProfile(ctx) == ALERT_PROFILE_ASCENDING;
    }

    static boolean notSilencedDueToCall() {
        return !(Pref.getBooleanDefaultFalse("no_alarms_during_calls") && (JoH.isOngoingCall()));
    }

    protected void VibrateNotifyMakeNoise(Context context, AlertType alert, String bgValue, int minsFromStartPlaying) {
        String tag = "high_glucose_level";
        if (!alert.above) {
            tag = "low_glucose_level";
        }
        int priority = getPriority(tag);

        Log.d(TAG, "VibrateNotifyMakeNoise called minsFromStartedPlaying = " + minsFromStartPlaying);
        Log.d(TAG, "setting vibrate alarm");
        int profile = getAlertProfile(context);
        if (alert.uuid.equals(AlertType.LOW_ALERT_55)) {
            // boost alerts...
            if (profile == ALERT_PROFILE_VIBRATE_ONLY) {
                profile = ALERT_PROFILE_ASCENDING;
            }
        }

        // We use timeFromStartPlaying as a way to force vibrating/ non vibrating...
        if (profile != ALERT_PROFILE_ASCENDING) {
            // We start from the non ascending part...
            minsFromStartPlaying = MAX_ASCENDING_MINUTES;
        }
        final String highlow = (alert.above ? context.getString(R.string.high) : context.getString(R.string.low)).toUpperCase();
        final String highlowLog = (alert.above ? "HIGH" : "LOW");
        String title = bgValue + " " + alert.name;
        String content = context.getString(R.string.bg_alert, highlow, bgValue, JoH.hourMinuteString());
        String contentLog = "BG " + highlowLog + " ALERT: " + bgValue + "  (@" + JoH.hourMinuteString() + ")";
        final Intent intent = new Intent(context, SnoozeActivity.class);

        boolean localOnly = (Home.get_forced_wear() && PersistentStore.getBoolean("bg_notifications_watch"));
        Log.d(TAG, "NotificationCompat.Builder localOnly=" + localOnly);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, NotificationChannels.BG_ALERT_CHANNEL)//KS Notification
                .setSmallIcon(R.drawable.ic_action_communication_invert_colors_on)
                .setContentTitle(title)
                .setContentText(content)
                //.addAction(R.drawable.ic_action_communication_invert_colors_on, "SNOOZE", notificationIntent(context, intent))
                .setContentIntent(notificationIntent(context, intent))
                .setLocalOnly(localOnly)

                .setPriority(Pref.getBooleanDefaultFalse("high_priority_notifications") ? Notification.PRIORITY_MAX : Notification.PRIORITY_HIGH)
                .setDeleteIntent(snoozeIntent(context, minsFromStartPlaying));
        if (Pref.getBoolean("show_buttons_in_alerts", true)) {
            builder.addAction(
                    R.drawable.alert_icon,
                    context.getString(R.string.snooze_alert),
                    snoozeIntent(context, minsFromStartPlaying)
            );
        }
        boolean overrideSilent = alert.override_silent_mode;
        // We are going to create a log now corresponding to a notification that will be created.  It may be silent due to the volume profile or DND.
        // Regardless, the log needs to be created.
        Log.ueh(TAG, contentLog); // Glucose level alert log

        // When a full-screen presentation is wanted (override silent mode or Wake Screen),
        // target the full-screen intent at the lock-screen alert screen. It previously
        // targeted Home, only for override-silent alerts with an audible profile, and stayed
        // behind the keyguard. The system only fires a full-screen intent while the screen
        // is off or the keyguard is showing.
        if (SnoozeLockScreenActivity.fullScreenWanted(overrideSilent)) {
            UserError.Log.d(TAG, "Setting full screen intent");
            builder.setCategory(NotificationCompat.CATEGORY_ALARM);
            builder.setFullScreenIntent(notificationIntent(context, new Intent(context, SnoozeLockScreenActivity.class)), true);
        }

        if (profile != ALERT_PROFILE_VIBRATE_ONLY && profile != ALERT_PROFILE_SILENT) {
            float volumeFrac = (float) (minsFromStartPlaying - MAX_VIBRATING_MINUTES) / (MAX_ASCENDING_MINUTES - MAX_VIBRATING_MINUTES);
            // While minsFromStartPlaying <= MAX_VIBRATING_MINUTES, we only vibrate ...
            if (!Pref.getBoolean("delay_ascending_3min", true)) { // If delay_ascending_3min is disabled, linearly increase volume from start.
                volumeFrac = (minsFromStartPlaying * NODELAY_ASCENDING_SLOPE + NODELAY_ASCENDING_INTERCEPT);
            }
            volumeFrac = Math.max(volumeFrac, 0); // Limit volumeFrac to values greater than and equal to 0
            volumeFrac = Math.min(volumeFrac, 1); // Limit volumeFrac to values less than and equal to 1
            if (Pref.getBooleanDefaultFalse("ascending_volume_to_medium") && profile == ALERT_PROFILE_ASCENDING) { // If ascending volume profile is chosen and ascending_volume_to_medium is enabled
                volumeFrac = Math.min(volumeFrac, (float) 0.7); // Clamp the ascending volume at the medium level.
            }
            if (profile == ALERT_PROFILE_MEDIUM) {
                volumeFrac = (float) 0.7;
            }
            Log.d(TAG, "VibrateNotifyMakeNoise volumeFrac = " + volumeFrac);

            boolean forceSpeaker = alert.force_speaker;

            if (notSilencedDueToCall()) {
                if (overrideSilent || isLoudPhone(context)) {
                    playFile(context, alert.mp3_file, volumeFrac, forceSpeaker, overrideSilent, priority, tag);
                } else if (pratelimit("silent-alert-log", 1200)) {
                    // Log why the notification is silent
                    UserError.Log.uel(TAG, "No " + tag + " in silent mode");
                }
            } else {
                Log.i(TAG, "No sound due to ongoing call");
            }
        }
        if (profile != ALERT_PROFILE_SILENT && alert.vibrate) {
            if (notSilencedDueToCall()) {
                if (alert.override_silent_mode || (manager != null && manager.getRingerMode() != AudioManager.RINGER_MODE_SILENT)) {
                    JoH.vibrateInternal(Notifications.vibratePattern, priority, tag);
                }
            } else {
                Log.i(TAG, "No vibration due to ongoing call");
            }
        }
        if (profile == ALERT_PROFILE_SILENT && pratelimit("silent-alert-log", 1200)) {
            // Log why the notification is silent
            UserError.Log.uel(TAG, "No " + tag + " with silent volume profile");
        }
        // Let's keep this dummy pattern so the notification still mirrors to watches
        builder.setVibrate(new long[]{1, 0});
        final NotificationManager mNotifyMgr = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        //mNotifyMgr.cancel(Notifications.exportAlertNotificationId); // this appears to confuse android wear version 2.0.0.141773014.gms even though it shouldn't - can we survive without this?
        mNotifyMgr.notify(Notifications.exportAlertNotificationId, XdripNotificationCompat.build(builder));

        if (SnoozeLockScreenActivity.screenOffOrLocked(context)) {
            // screen off or device locked - show the alert screen above the lock screen
            // directly when possible (the full-screen intent above is the fallback)
            SnoozeLockScreenActivity.launchIfWanted(context, overrideSilent);
        } else {
            // optionally show the snooze screen on top of the app currently in use
            SnoozeOverlayActivity.launchIfEnabled(context);
        }

        // send to bluejay
        BlueJayEntry.sendAlertIfEnabled((alert.above ? "High" : "Low") + " Alert " + bgValue + " " + alert.name); // string text is used to determine alert type

        // send alert to pebble
        if (Pref.getBooleanDefaultFalse("broadcast_to_pebble") && (Pref.getBooleanDefaultFalse("pebble_vibe_alerts"))) {
            if (JoH.ratelimit("pebble_vibe_start", 59)) {
                JoH.startService(PebbleWatchSync.class);
            }
        }

        //send alert to amazfit
        if (Pref.getBooleanDefaultFalse("pref_amazfit_enable_key")
                && Pref.getBooleanDefaultFalse("pref_amazfit_BG_alert_enable_key")) {
            Amazfitservice.start("xDrip_Alarm", alert.name, alert.default_snooze);
        }

        if (LeFunEntry.areAlertsEnabled() && ActiveBgAlert.currentlyAlerting()) {
            LeFun.sendAlert(highlow, bgValue);
        }

        if (MiBandEntry.areAlertsEnabled() && ActiveBgAlert.currentlyAlerting()) {
            MiBand.sendAlert(alert.name, highlow + " " + bgValue, alert.default_snooze);
        }

        if (ActiveBgAlert.currentlyAlerting()) {
            BroadcastEntry.sendAlert(Const.BG_ALERT_TYPE, highlow + " " + bgValue);
        }

        // speak alert
        if (Pref.getBooleanDefaultFalse("speak_alerts")) {
            SpeechUtil.say(highlow + ", " + bgValue, 3000);
        }

        if (Pref.getBooleanDefaultFalse("flash_torch_alerts_charging")) {
            if (PowerStateReceiver.is_power_connected()) {
                FlashLight.torchPulse();
            }
        }
    }

    private void notificationDismiss(Context ctx) {
        final NotificationManager mNotifyMgr = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        try {
            mNotifyMgr.cancel(Notifications.exportAlertNotificationId);
        } catch (NullPointerException e) {
            UserError.Log.e(TAG,"Got null pointer in notificationDismiss !!");
        }
    }

    // True means play the file false means only vibrate.
    private boolean isLoudPhone(Context ctx) {
        final AudioManager am = (AudioManager)ctx.getSystemService(Context.AUDIO_SERVICE);
        try {
            switch (am.getRingerMode()) {
                case AudioManager.RINGER_MODE_SILENT:
                    return false;
                case AudioManager.RINGER_MODE_VIBRATE:
                    return false;
                case AudioManager.RINGER_MODE_NORMAL:
                    return true;
            }
        } catch (NullPointerException e) {
            UserError.Log.e(TAG,"Got null pointer exception from isLoudPhone");
        }
        // unknown mode, not sure let's play just in any case.
        return true;
    }

    public synchronized void triggerSoundAndVibration(Context context, boolean sound, String soundUri, boolean overrideSilent, float minVolume, String type, boolean vibrate, long[] vibratePattern) {
        // This is where we create sound and vibration for Other alerts as well as for some other notification.

        int priority = getPriority(type);

        if (!notSilencedDueToCall()) {
            activeTag = "";
            return;
        }

        int profile = getAlertProfile(context);
        if (profile == ALERT_PROFILE_SILENT) {
            activeTag = "";
            if (priority > 70) {
                UserError.Log.uel(TAG, "No " + type + " with silent volume profile");
            }
            return;
        }

        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        boolean isSilentMode = am != null && am.getRingerMode() == AudioManager.RINGER_MODE_SILENT;
        boolean isVibrateMode = am != null && am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE;

        if (vibrate && (overrideSilent || !isSilentMode)) {
            JoH.vibrateInternal(vibratePattern, priority, type);
        }

        if (sound && profile != ALERT_PROFILE_VIBRATE_ONLY && (overrideSilent || (!isSilentMode && !isVibrateMode))) {
            int stream = overrideSilent ? AudioManager.STREAM_ALARM : AudioManager.STREAM_MUSIC;
            int maxVol = getMaxVolume(stream);
            float volumeFrac = maxVol > 0 ? (float) getVolume(stream) / maxVol : minVolume;

            if (volumeFrac < minVolume && (overrideSilent || volumeFrac > 0)) {
                volumeFrac = minVolume;
            }

            if (volumeFrac > 0) {
                playFile(context, soundUri, volumeFrac, overrideSilent, overrideSilent, priority, type);
                ping("alarm");
            } else {
                activeTag = "";
            }
        } else {
            // No sound will play, so reset priority now so the gate doesn't stay locked.
            activeTag = "";
            if (priority > 70) {
                UserError.Log.uel(TAG, "No " + type + " in silent mode");
            }
        }
    }

    /**
     * Determines priority for audio and vibration preemption.
     * Higher values prevent lower-priority sounds and haptics from
     * interrupting, but this does not affect snoozing or dismissing.
     * @param tag The identifier for the alert type.
     * @return Priority value; higher takes precedence.
     */
    public static int getPriority(String tag) {
        if (tag == null || tag.isEmpty()) return 0;
        String t = tag.toLowerCase();
        if (t.contains("bg_missed_alerts")) return 95;
        if (t.contains("low_glucose_level")) return 90;
        if (t.contains("persistent_high_alert")) return 87;
        if (t.contains("high_glucose_level")) return 85;
        if (t.contains("bg_predict_alert")) return 80;
        // The default sound for the items above this line is our default alarm sound.
        // The default sound for the items below this line is our default notification sound.
        if (t.contains("bg_fall_alert") || t.contains("bg_rise_alert")) return 75;
        // If the phone is in DND and override silent mode is not enabled for an item above this line, we create a trigger log.
        if (t.contains("sensor_expiry")) return 60;
        if (t.contains("bluereader alarm")) return 50;
        if (t.contains("bg_unclear_readings_alert")) return 40;
        if (t.contains("reminder")) return 30;
        if (t.contains("ob1_session_restart")) return 20;
        if (t.contains("general_notification")) return 10;
        return 5;
    }
}
