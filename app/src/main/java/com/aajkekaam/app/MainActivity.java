package com.aajkekaam.app;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.Manifest;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

public class MainActivity extends Activity {

    WebView webView;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 50);
        }

        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception e) {
                    // some devices/ROMs may not support this intent, ignore
                }
            }
        }

        webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.addJavascriptInterface(new AndroidBridge(this), "AndroidBridge");
        webView.loadUrl("file:///android_asset/index.html");
        setContentView(webView);
    }

    public static class AndroidBridge {
        Activity activity;

        AndroidBridge(Activity activity) {
            this.activity = activity;
        }

        @JavascriptInterface
        public void scheduleReminder(String id, String title, String dateIso, String time) {
            try {
                // dateIso format: yyyy-MM-dd , time format: HH:mm
                String[] dateParts = dateIso.split("-");
                String[] timeParts = time.split(":");

                Calendar cal = Calendar.getInstance();
                cal.set(Calendar.YEAR, Integer.parseInt(dateParts[0]));
                cal.set(Calendar.MONTH, Integer.parseInt(dateParts[1]) - 1);
                cal.set(Calendar.DAY_OF_MONTH, Integer.parseInt(dateParts[2]));
                cal.set(Calendar.HOUR_OF_DAY, Integer.parseInt(timeParts[0]));
                cal.set(Calendar.MINUTE, Integer.parseInt(timeParts[1]));
                cal.set(Calendar.SECOND, 0);
                cal.set(Calendar.MILLISECOND, 0);

                long triggerAt = cal.getTimeInMillis();
                if (triggerAt <= System.currentTimeMillis()) return; // past time, skip

                Intent alarmIntent = new Intent(activity, AlarmReceiver.class);
                alarmIntent.putExtra("id", id);
                alarmIntent.putExtra("title", title);
                PendingIntent pi = PendingIntent.getBroadcast(activity, id.hashCode(), alarmIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

                AlarmManager am = (AlarmManager) activity.getSystemService(ALARM_SERVICE);
                if (Build.VERSION.SDK_INT >= 23) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }

                saveReminder(id, title, triggerAt);
            } catch (Exception e) {
                // bad input from JS, ignore silently
            }
        }

        @JavascriptInterface
        public void cancelReminder(String id) {
            try {
                Intent alarmIntent = new Intent(activity, AlarmReceiver.class);
                PendingIntent pi = PendingIntent.getBroadcast(activity, id.hashCode(), alarmIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                AlarmManager am = (AlarmManager) activity.getSystemService(ALARM_SERVICE);
                am.cancel(pi);
                removeReminder(id);
            } catch (Exception e) {
                // ignore
            }
        }

        private void saveReminder(String id, String title, long triggerAt) {
            try {
                SharedPreferences prefs = activity.getSharedPreferences("aajkekaam_prefs", MODE_PRIVATE);
                String json = prefs.getString("reminders", "[]");
                JSONArray arr = new JSONArray(json);
                JSONArray newArr = new JSONArray();

                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    if (!obj.getString("id").equals(id)) {
                        newArr.put(obj);
                    }
                }

                JSONObject entry = new JSONObject();
                entry.put("id", id);
                entry.put("title", title);
                entry.put("triggerAt", triggerAt);
                newArr.put(entry);

                prefs.edit().putString("reminders", newArr.toString()).apply();
            } catch (Exception e) {
                // ignore
            }
        }

        private void removeReminder(String id) {
            try {
                SharedPreferences prefs = activity.getSharedPreferences("aajkekaam_prefs", MODE_PRIVATE);
                String json = prefs.getString("reminders", "[]");
                JSONArray arr = new JSONArray(json);
                JSONArray newArr = new JSONArray();

                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    if (!obj.getString("id").equals(id)) {
                        newArr.put(obj);
                    }
                }

                prefs.edit().putString("reminders", newArr.toString()).apply();
            } catch (Exception e) {
                // ignore
            }
        }
    }
}
