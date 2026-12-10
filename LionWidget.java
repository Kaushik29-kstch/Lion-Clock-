package com.lion.clock;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

public class LionWidget extends AppWidgetProvider {

    private static final String[] BN_MONTHS = {"\u09ac\u09c8\u09b6\u09be\u0996", "\u099c\u09cd\u09af\u09c8\u09b7\u09cd\u09a0", "\u0986\u09b7\u09be\u09a2\u09bc", "\u09b6\u09cd\u09b0\u09be\u09ac\u09a3", "\u09ad\u09be\u09a6\u09cd\u09b0", "\u0986\u09b6\u09cd\u09ac\u09bf\u09a8", "\u0995\u09be\u09b0\u09cd\u09a4\u09bf\u0995", "\u0985\u0997\u09cd\u09b0\u09b9\u09be\u09af\u09bc\u09a3", "\u09aa\u09cc\u09b7", "\u09ae\u09be\u0998", "\u09ab\u09be\u09b2\u09cd\u0997\u09c1\u09a8", "\u099a\u09c8\u09a4\u09cd\u09b0"};
    private static final int[][] BN_STARTS = {{3, 14}, {4, 15}, {5, 15}, {6, 16}, {7, 16}, {8, 16}, {9, 16}, {10, 15}, {11, 15}, {0, 14}, {1, 13}, {2, 15}};
    private static final String[][] HOLIDAYS = {
        {"2026-12-16", "Victory Day"}, {"2026-12-25", "Christmas Day"},
        {"2027-02-21", "Shaheed Day"}, {"2027-03-10", "Eid-ul-Fitr (approx.)"},
        {"2027-03-26", "Independence Day"}, {"2027-04-14", "Pohela Boishakh"},
        {"2027-05-01", "May Day"}, {"2027-05-17", "Eid-ul-Adha (approx.)"},
        {"2027-05-20", "Buddha Purnima (approx.)"}, {"2027-12-16", "Victory Day"}
    };

    @Override
    public void onUpdate(final Context ctx, final AppWidgetManager mgr, final int[] ids) {
        final PendingResult pr = goAsync();
        new Thread(new Runnable() {
            public void run() {
                try { render(ctx, mgr, ids); } catch (Throwable t) { /* ignore */ } finally { pr.finish(); }
            }
        }).start();
    }

    private void render(Context ctx, AppWidgetManager mgr, int[] ids) {
        SharedPreferences sp = ctx.getSharedPreferences("CapacitorStorage", Context.MODE_PRIVATE);
        SharedPreferences cache = ctx.getSharedPreferences("lion_widget", Context.MODE_PRIVATE);

        double lat = 23.8103, lon = 90.4125;
        String city = "Dhaka";
        String c = sp.getString("lc_coords", null);
        if (c != null) {
            try {
                JSONObject o = new JSONObject(c);
                lat = o.getDouble("lat");
                lon = o.getDouble("lon");
                String n = o.optString("name", "");
                if (n.length() > 0) city = n;
            } catch (Exception e) { /* keep defaults */ }
        }

        String wx = fetchWeather(lat, lon);
        if (wx != null) cache.edit().putString("wx", wx).apply();
        else wx = cache.getString("wx", "Weather unavailable");

        Calendar now = Calendar.getInstance();
        String bn = banglaDate(now);
        String alarm = nextAlarm(sp.getString("lc_alarm_times", ""), now);
        String holiday = nextHoliday(now);

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_lion);
        rv.setTextViewText(R.id.w_bn, bn);
        rv.setTextViewText(R.id.w_weather, city + "  " + wx);
        rv.setTextViewText(R.id.w_alarm, alarm);
        rv.setTextViewText(R.id.w_holiday, holiday);

        Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
        if (launch != null) {
            PendingIntent pi = PendingIntent.getActivity(ctx, 0, launch, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            rv.setOnClickPendingIntent(R.id.w_root, pi);
        }
        for (int id : ids) mgr.updateAppWidget(id, rv);
    }

    /* ---------- weather ---------- */
    private static String fetchWeather(double lat, double lon) {
        HttpURLConnection con = null;
        try {
            String u = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto",
                lat, lon);
            con = (HttpURLConnection) new URL(u).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            BufferedReader br = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();
            JSONObject j = new JSONObject(sb.toString());
            JSONObject cur = j.getJSONObject("current");
            int code = cur.getInt("weather_code");
            long t = Math.round(cur.getDouble("temperature_2m"));
            JSONObject d = j.getJSONObject("daily");
            JSONArray mx = d.getJSONArray("temperature_2m_max");
            JSONArray mn = d.getJSONArray("temperature_2m_min");
            return icon(code) + " " + t + "\u00b0 " + desc(code)
                + "  H" + Math.round(mx.getDouble(0)) + "\u00b0 L" + Math.round(mn.getDouble(0)) + "\u00b0";
        } catch (Throwable e) {
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String icon(int c) {
        if (c == 0) return "\u2600\ufe0f";
        if (c == 1) return "\ud83c\udf24\ufe0f";
        if (c == 2) return "\u26c5";
        if (c == 3) return "\u2601\ufe0f";
        if (c == 45 || c == 48) return "\ud83c\udf2b\ufe0f";
        if (c >= 51 && c <= 57) return "\ud83c\udf26\ufe0f";
        if (c >= 61 && c <= 67) return "\ud83c\udf27\ufe0f";
        if (c >= 71 && c <= 77) return "\ud83c\udf28\ufe0f";
        if (c >= 80 && c <= 82) return "\ud83c\udf26\ufe0f";
        if (c >= 85 && c <= 86) return "\u2744\ufe0f";
        if (c >= 95) return "\u26c8\ufe0f";
        return "\ud83c\udf21\ufe0f";
    }

    private static String desc(int c) {
        if (c == 0) return "Clear";
        if (c == 1) return "Mainly Clear";
        if (c == 2) return "Partly Cloudy";
        if (c == 3) return "Overcast";
        if (c == 45 || c == 48) return "Fog";
        if (c >= 51 && c <= 57) return "Drizzle";
        if (c >= 61 && c <= 67) return "Rain";
        if (c >= 71 && c <= 77) return "Snow";
        if (c >= 80 && c <= 82) return "Showers";
        if (c >= 85 && c <= 86) return "Snow Showers";
        if (c >= 95) return "Thunderstorm";
        return "Weather";
    }

    /* ---------- Bangla date (same rules as the app) ---------- */
    private static long utc(int y, int m, int d) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(y, m, d);
        return c.getTimeInMillis();
    }

    private static String bnNum(long n) {
        String s = String.valueOf(n);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) b.append((char) ('\u09e6' + (s.charAt(i) - '0')));
        return b.toString();
    }

    private static String banglaDate(Calendar now) {
        int y = now.get(Calendar.YEAR);
        long today = utc(y, now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
        long bestStart = Long.MIN_VALUE;
        int bestI = 0;
        for (int yr = y - 1; yr <= y; yr++) {
            for (int i = 0; i < 12; i++) {
                int m = BN_STARTS[i][0], dd = BN_STARTS[i][1];
                int sy = m >= 3 ? yr : yr + 1;
                long s = utc(sy, m, dd);
                if (s <= today && s > bestStart) { bestStart = s; bestI = i; }
            }
        }
        long day = (today - bestStart) / 86400000L + 1;
        int by = today >= utc(y, 3, 14) ? y - 593 : y - 594;
        return bnNum(day) + " " + BN_MONTHS[bestI] + ", " + bnNum(by) + " \u09ac\u0999\u09cd\u0997\u09be\u09ac\u09cd\u09a6";
    }

    /* ---------- next alarm (times come from the app) ---------- */
    private static String nextAlarm(String csv, Calendar now) {
        if (csv == null || csv.trim().length() == 0) return "\u23f0 No alarm set";
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int best = -1, bestDelta = 100000;
        String[] parts = csv.split(",");
        for (int i = 0; i < parts.length; i++) {
            try {
                String[] hm = parts[i].trim().split(":");
                int mins = Integer.parseInt(hm[0]) * 60 + Integer.parseInt(hm[1]);
                int delta = ((mins - nowMin) % 1440 + 1440) % 1440;
                if (delta == 0) delta = 1440;
                if (delta < bestDelta) { bestDelta = delta; best = mins; }
            } catch (Exception e) { /* skip */ }
        }
        if (best < 0) return "\u23f0 No alarm set";
        int h = best / 60, m = best % 60;
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return String.format(Locale.US, "\u23f0 %d:%02d %s", h12, m, h >= 12 ? "PM" : "AM");
    }

    /* ---------- next holiday ---------- */
    private static String nextHoliday(Calendar now) {
        int y = now.get(Calendar.YEAR), mo = now.get(Calendar.MONTH), d = now.get(Calendar.DAY_OF_MONTH);
        long today = utc(y, mo, d);
        for (int i = 0; i < HOLIDAYS.length; i++) {
            try {
                String[] p = HOLIDAYS[i][0].split("-");
                long hd = utc(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
                if (hd >= today) {
                    long diff = (hd - today) / 86400000L;
                    String when = diff == 0 ? "Today" : diff == 1 ? "Tomorrow" : "In " + diff + " days";
                    return "\ud83c\udf89 " + HOLIDAYS[i][1] + " \u00b7 " + when;
                }
            } catch (Exception e) { /* skip */ }
        }
        return "";
    }
}
