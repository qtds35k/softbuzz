package com.qtds35k.softbuzz;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.util.HashSet;
import java.util.Set;

/**
 * Gives each app's notifications the vibration picked for it, the same in vibrate
 * and ring mode (LINE's "long, short, short" can become one light tick).
 *
 * Why apps buzz the way they do: in vibrate mode Android turns a notification's
 * sound into a vibration using the channel's own pattern; in ring mode a channel
 * with vibration on plays its pattern next to the sound. Either way, when the
 * channel has a sound the buzz starts about half a second after the post
 * ("Delayed" in dumpsys vibrator_manager).
 *
 * The trick: when an app with a style posts and the phone is about to buzz, play
 * the style's tick followed by silence, as one repeating vibration. The vibrator
 * service keeps an ongoing repeating vibration over a new one-shot of the same
 * importance (both USAGE_NOTIFICATION), so the app's delayed buzz is dropped. The
 * hold is released 1.5 s later. Ringtones and alarms rank higher and still win.
 * When the app would not have buzzed (ring mode, vibration off), the tick plays
 * on its own.
 *
 * Apps left as they are ("原樣") are not touched. If this service is not running,
 * every app buzzes the old way. Notifications themselves are never changed.
 *
 * Reads only the package name, channel and alert flags of a notification, never
 * its text.
 */
public class TickService extends NotificationListenerService {
    static final String TAG = "SoftBuzz";
    static final String LINE = "jp.naver.line.android";

    /**
     * How long the silent hold lasts. The delayed buzz starts about 500 ms after the
     * post, so this covers it with room to spare. Kept short because the hold also
     * mutes keyboard haptics while it lasts. Also the window in which one app's
     * notifications count as one burst and get one tick.
     */
    static final long HOLD_MS = 1500;

    /** What Android does for a notification, as far as vibration goes. */
    private static final int NO_ALERT = 0, NO_BUZZ = 1, BUZZ = 2;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Ranking ranking = new Ranking();
    /** Keys of notifications already showing, to tell new posts from updates. */
    private final Set<String> showing = new HashSet<>();
    private long holdUntil;
    private String lastPkg;
    private long lastAt;
    private String skipped;

    private final Runnable release = () -> {
        Ticker.release(this);
        Log.d(TAG, "hold released");
    };

    @Override
    public void onListenerConnected() {
        showing.clear();
        StatusBarNotification[] active = getActiveNotifications();
        RankingMap rankings = getCurrentRanking();
        if (active != null) {
            for (StatusBarNotification sbn : active) {
                showing.add(sbn.getKey());
                if (rankings != null) noteIfAlerting(sbn, rankings);
            }
        }
        Log.d(TAG, "connected, " + showing.size() + " notifications showing");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankingMap) {
        boolean update = !showing.add(sbn.getKey());
        String pkg = sbn.getPackageName();
        if (pkg.equals(getPackageName())) {
            // Only the "simulate a LINE message" test, standing in for LINE.
            if (!MainActivity.isTest(sbn.getNotification().getChannelId())) return;
            pkg = LINE;
        } else {
            noteIfAlerting(sbn, rankingMap);
        }

        int ringer = ringerMode(this);
        if (ringer == AudioManager.RINGER_MODE_SILENT) return;
        boolean ring = ringer == AudioManager.RINGER_MODE_NORMAL;
        int style = Choices.style(this, pkg);
        long now = SystemClock.uptimeMillis();
        boolean holding = now < holdUntil;
        // An app left as it is stays untouched, unless our hold would swallow its buzz.
        if (style == Ticker.KEEP && !holding) return;

        int alert = alert(sbn, rankingMap, update, ring);
        if (alert == NO_ALERT) {
            Log.d(TAG, "no tick (" + skipped + ") " + sbn.getKey());
            return;
        }
        boolean buzz = alert == BUZZ;
        if (style == Ticker.KEEP) {
            if (!buzz) return;
            style = Ticker.CLEAR; // stands in for the buzz our hold swallows
        }
        if (style == Ticker.MUTE && !buzz) return; // nothing to mute

        // A group summary and its message arrive together: one tick for the burst.
        boolean sameBurst = pkg.equals(lastPkg) && now - lastAt < HOLD_MS;
        lastPkg = pkg;
        lastAt = now;
        String mode = ring ? "ring" : "vibrate";

        if (buzz || holding) {
            // Our own hold would also swallow a plain tick, so ride on the hold.
            holdUntil = now + HOLD_MS;
            handler.removeCallbacks(release);
            handler.postAtTime(release, holdUntil);
            if (sameBurst && holding) {
                Log.d(TAG, "same burst, hold extended " + sbn.getKey());
                return;
            }
            Ticker.tickThenHold(this, sameBurst ? Ticker.MUTE : style);
            Log.d(TAG, mode + ": " + Ticker.STYLE_NAMES[style] + " + hold " + sbn.getKey());
        } else if (!sameBurst) {
            Ticker.tick(this, style);
            Log.d(TAG, mode + ": " + Ticker.STYLE_NAMES[style] + " (app does not buzz) " + sbn.getKey());
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        showing.remove(sbn.getKey());
    }

    /** Remembers the app for the list in MainActivity, if its notifications can alert. */
    private void noteIfAlerting(StatusBarNotification sbn, RankingMap rankingMap) {
        if (sbn.getPackageName().equals(getPackageName())) return;
        if (rankingMap.getRanking(sbn.getKey(), ranking)
                && ranking.getImportance() >= NotificationManager.IMPORTANCE_DEFAULT) {
            Choices.noteSeen(this, sbn.getPackageName());
        }
    }

    /**
     * The ringer mode the system's notification buzz goes by. With Do Not Disturb
     * on, AudioManager reports "silent" to apps, yet notifications allowed through
     * (starred contacts, priority conversations) still alert by the internal mode,
     * which the system keeps in this setting.
     */
    static int ringerMode(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.MODE_RINGER,
                c.getSystemService(AudioManager.class).getRingerMode());
    }

    /**
     * Mirrors the system's own checks: NO_ALERT when the notification makes no sound
     * and no buzz (Do Not Disturb, a call going on, muted channels, quiet updates;
     * the reason goes to {@link #skipped}), BUZZ when the phone is about to vibrate,
     * NO_BUZZ when it only plays a sound. Calls and alarms are always left alone.
     */
    private int alert(StatusBarNotification sbn, RankingMap rankingMap, boolean update, boolean ring) {
        int mode = getSystemService(AudioManager.class).getMode();
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
            return skip("in a call");
        }
        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_INSISTENT) != 0 || n.fullScreenIntent != null
                || Notification.CATEGORY_CALL.equals(n.category)
                || Notification.CATEGORY_ALARM.equals(n.category)) {
            return skip("call or alarm");
        }
        if (!rankingMap.getRanking(sbn.getKey(), ranking)) return skip("no ranking");
        if (!ranking.matchesInterruptionFilter()) return skip("Do Not Disturb");
        if (ranking.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) return skip("quiet channel");
        NotificationChannel channel = ranking.getChannel();
        if (channel == null || (channel.getSound() == null && !channel.shouldVibrate())) {
            return skip("channel has neither sound nor vibration");
        }
        if (update && (n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0) return skip("quiet update");
        if (n.getGroup() != null) {
            boolean summary = (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
            int alerts = n.getGroupAlertBehavior();
            if (summary && alerts == Notification.GROUP_ALERT_CHILDREN) return skip("summary, children alert");
            if (!summary && alerts == Notification.GROUP_ALERT_SUMMARY) return skip("child, summary alerts");
        }
        // Vibrate mode buzzes for sound too; ring mode only when the channel vibrates.
        return !ring || channel.shouldVibrate() ? BUZZ : NO_BUZZ;
    }

    private int skip(String why) {
        skipped = why;
        return NO_ALERT;
    }
}
