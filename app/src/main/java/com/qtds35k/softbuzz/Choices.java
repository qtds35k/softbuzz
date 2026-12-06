package com.qtds35k.softbuzz;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The style picked for each app, one setting for ring and vibrate mode alike, and
 * which apps have posted alerting notifications.
 */
final class Choices {
    private Choices() {}

    private static final String PREFS = "softbuzz";
    /**
     * Version 2.1 had a style per mode ("app_" for vibrate mode, "ring_" for ring
     * mode, and "level" from version 1). Since 2.2 the ring-mode one is the setting
     * for both; the other keys are left in the file, unused.
     */
    private static final String STYLE = "ring_";
    /** Package name to when it last posted an alerting notification. Names only. */
    private static final String SEEN = "seen";

    /** Last write per package, so a chatty app does not write on every post. */
    private static final Map<String, Long> noted = new HashMap<>();

    static int style(Context c, String pkg) {
        int style = prefs(c).getInt(STYLE + pkg, Ticker.KEEP);
        return style >= 0 && style < Ticker.STYLE_NAMES.length ? style : Ticker.KEEP;
    }

    static void setStyle(Context c, String pkg, int style) {
        prefs(c).edit().putInt(STYLE + pkg, style).apply();
    }

    static void noteSeen(Context c, String pkg) {
        long now = System.currentTimeMillis();
        Long last = noted.get(pkg);
        if (last != null && now - last < 60_000) return;
        noted.put(pkg, now);
        c.getSharedPreferences(SEEN, Context.MODE_PRIVATE).edit().putLong(pkg, now).apply();
    }

    /** LINE first, then apps given a style, then the rest by when they last notified. */
    static List<String> listed(Context c) {
        Map<String, ?> seen = c.getSharedPreferences(SEEN, Context.MODE_PRIVATE).getAll();
        Set<String> pkgs = new HashSet<>(seen.keySet());
        for (String key : prefs(c).getAll().keySet()) {
            if (key.startsWith(STYLE)) pkgs.add(key.substring(STYLE.length()));
        }
        pkgs.add(TickService.LINE);
        List<String> list = new ArrayList<>(pkgs);
        list.sort(Comparator.comparing((String p) -> !TickService.LINE.equals(p))
                .thenComparing(p -> style(c, p) == Ticker.KEEP)
                .thenComparing(p -> seen.get(p) instanceof Long ? -(Long) seen.get(p) : 0L));
        return list;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
