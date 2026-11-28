package app.arifnurrohim.battery;

import android.content.Context;
import android.content.SharedPreferences;

final class Settings {

    static final int MODE_AUTO = 0;
    static final int MODE_NON_ROOT = 1;
    static final int MODE_SHIZUKU = 2;
    static final int MODE_ROOT = 3;

    static final int MODE_COUNT = 4;

    private static final String PREFS = "battery_stats";
    private static final String KEY_MODE = "source_mode";
    private static final int DEFAULT_MODE = MODE_AUTO;

    private Settings() {
    }

    static int mode(Context context) {
        int mode = prefs(context).getInt(KEY_MODE, DEFAULT_MODE);
        if (mode < MODE_AUTO || mode >= MODE_COUNT) {
            mode = DEFAULT_MODE;
        }
        return mode;
    }

    static void setMode(Context context, int mode) {
        if (mode < MODE_AUTO || mode >= MODE_COUNT) {
            mode = DEFAULT_MODE;
        }
        prefs(context).edit().putInt(KEY_MODE, mode).apply();
    }

    static String label(int mode) {
        switch (mode) {
            case MODE_NON_ROOT:
                return "Non-root";
            case MODE_SHIZUKU:
                return "Shizuku";
            case MODE_ROOT:
                return "Root";
            default:
                return "Auto";
        }
    }

    static String description(int mode) {
        switch (mode) {
            case MODE_NON_ROOT:
                return "Public Android battery APIs and sysfs only.";
            case MODE_SHIZUKU:
                return "Read hidden fields through Shizuku, no root.";
            case MODE_ROOT:
                return "Read hidden fields with a root shell (su).";
            default:
                return "Try sysfs, then root, then Shizuku automatically.";
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
