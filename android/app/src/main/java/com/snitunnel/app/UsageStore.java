package com.snitunnel.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Daily upload/download totals kept locally; no network, no identifiers uploaded. */
final class UsageStore {
    private static final String PREFIX = "day_";
    private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyyMMdd", Locale.US);
    private static final SimpleDateFormat LABEL = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final SharedPreferences prefs;

    UsageStore(Context context) {
        prefs = context.getSharedPreferences("usage", 0);
    }

    synchronized void add(long up, long down) {
        if (up <= 0 && down <= 0) return;
        String key = PREFIX + DAY.format(new Date());
        SharedPreferences.Editor editor = prefs.edit();
        editor.putLong(key + "_u", prefs.getLong(key + "_u", 0) + Math.max(0, up));
        editor.putLong(key + "_d", prefs.getLong(key + "_d", 0) + Math.max(0, down));
        editor.apply();
        prune(editor);
    }

    synchronized long[] last30Days() {
        long up = 0, down = 0;
        String first = dayOffset(-29);
        String last = dayOffset(0);
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(PREFIX) || !key.endsWith("_u")) continue;
            String day = key.substring(PREFIX.length(), key.length() - 2);
            if (day.compareTo(first) < 0 || day.compareTo(last) > 0) continue;
            up += prefs.getLong(key, 0);
            down += prefs.getLong(key.replace("_u", "_d"), 0);
        }
        return new long[]{up, down};
    }

    synchronized Map<String, long[]> daily(int days) {
        Map<String, long[]> result = new LinkedHashMap<>();
        for (int n = days - 1; n >= 0; n--) {
            String key = PREFIX + dayOffset(-n);
            result.put(LABEL.format(dateOffset(-n)), new long[]{
                    prefs.getLong(key + "_d", 0), prefs.getLong(key + "_u", 0)});
        }
        return result;
    }

    private void prune(SharedPreferences.Editor editor) {
        String cutoff = dayOffset(-60);
        for (String key : new java.util.ArrayList<>(prefs.getAll().keySet())) {
            if (!key.startsWith(PREFIX)) continue;
            try {
                if (key.substring(PREFIX.length(), key.length() - 2).compareTo(cutoff) < 0) editor.remove(key);
            } catch (Exception ignored) { }
        }
        editor.apply();
    }

    private static String dayOffset(int days) {
        return DAY.format(dateOffset(days));
    }
    private static Date dateOffset(int days) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.DAY_OF_YEAR, days);
        return calendar.getTime();
    }
}
