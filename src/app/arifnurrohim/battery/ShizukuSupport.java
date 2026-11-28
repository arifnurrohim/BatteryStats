package app.arifnurrohim.battery;

import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuRemoteProcess;

final class ShizukuSupport {

    static final int PERMISSION_REQUEST_CODE = 0x5348;

    private static final String BASE = "/sys/class/power_supply/battery/";
    private static final long CACHE_TTL_MS = 30 * 60 * 1000L;
    private static final long RETRY_MS = 60 * 1000L;

    private static volatile BatteryData sCache;
    private static volatile long sStamp = 0L;
    private static volatile long sNextAttempt = 0L;

    private ShizukuSupport() {
    }

    static boolean hasPermission() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    static void requestPermission() {
        try {
            if (Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE);
            }
        } catch (Throwable ignored) {
        }
    }

    static BatteryData readCached() {
        long now = System.currentTimeMillis();
        BatteryData cached = sCache;
        if (cached != null && now - sStamp < CACHE_TTL_MS) {
            return cached;
        }
        if (now < sNextAttempt || !hasPermission()) {
            return cached;
        }

        BatteryData data = readNow();
        if (data == null) {
            sNextAttempt = now + RETRY_MS;
            return cached;
        }
        sCache = data;
        sStamp = now;
        return data;
    }

    private static BatteryData readNow() {
        Process process = null;
        try {
            String cmd = "dumpsys battery 2>/dev/null; "
                    + "printf '@@charge_full\\n'; cat " + BASE + "charge_full 2>/dev/null; "
                    + "printf '@@charge_full_design\\n'; cat " + BASE + "charge_full_design 2>/dev/null; "
                    + "printf '@@cycle_count\\n'; cat " + BASE + "cycle_count 2>/dev/null; "
                    + "printf '@@model_name\\n'; cat " + BASE + "model_name 2>/dev/null; "
                    + "printf '@@voltage_max\\n'; cat " + BASE + "voltage_max 2>/dev/null;";

            Method method = Shizuku.class.getDeclaredMethod(
                    "newProcess", String[].class, String[].class, String.class);
            method.setAccessible(true);
            process = (Process) method.invoke(null,
                    new String[]{"sh", "-c", cmd}, null, null);

            boolean finished;
            if (process instanceof ShizukuRemoteProcess) {
                finished = ((ShizukuRemoteProcess) process)
                        .waitForTimeout(8, TimeUnit.SECONDS);
            } else {
                finished = process.waitFor(8, TimeUnit.SECONDS);
            }
            if (!finished) {
                process.destroy();
                return null;
            }

            StringBuilder dump = new StringBuilder();
            LinkedHashMap<String, String> values = new LinkedHashMap<>();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String line;
                String key = null;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("@@")) {
                        key = line.substring(2).trim();
                        values.put(key, "");
                    } else if (key != null) {
                        values.put(key, line.trim());
                        key = null;
                    } else {
                        dump.append(line).append('\n');
                    }
                }
            }

            BatteryData d = new BatteryData();
            parseDumpsys(d, dump.toString());
            applyValues(d, values);
            return d;
        } catch (Throwable t) {
            return null;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void parseDumpsys(BatteryData d, String text) {
        for (String line : text.split("\n")) {
            String t = line.trim();
            if (t.startsWith("Maximum capacity:")) {
                long value = firstNumber(t);
                if (value > 0) {
                    d.chargeFullUAh = value;
                }
            } else if (t.startsWith("Design capacity:")) {
                long value = firstNumber(t);
                if (value > 0) {
                    d.chargeFullDesignUAh = value;
                }
            } else if (t.startsWith("Charge counter:")) {
                long value = firstNumber(t);
                if (value > 0) {
                    d.chargeCounterUAh = value;
                }
            } else if (t.toLowerCase().startsWith("cycle count:")) {
                long value = firstNumber(t);
                if (value > 0) {
                    d.cycleCount = (int) value;
                }
            }
        }
    }

    private static void applyValues(BatteryData d, Map<String, String> m) {
        Long full = num(m.get("charge_full"));
        if (full != null && full > 0) {
            d.chargeFullUAh = full;
        }
        Long design = num(m.get("charge_full_design"));
        if (design != null && design > 0) {
            d.chargeFullDesignUAh = design;
        }
        Long cycles = num(m.get("cycle_count"));
        if (cycles != null && cycles > 0) {
            d.cycleCount = cycles.intValue();
        }
        String model = value(m.get("model_name"));
        if (!model.isEmpty()) {
            d.model = model;
        }
        Long maxVoltage = num(m.get("voltage_max"));
        if (maxVoltage != null && maxVoltage > 0) {
            d.maxVoltageUv = maxVoltage;
        }
    }

    private static long firstNumber(String s) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isDigit(c)) {
                digits.append(c);
            } else if (digits.length() > 0) {
                break;
            }
        }
        if (digits.length() == 0) {
            return -1;
        }
        try {
            return Long.parseLong(digits.toString());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static Long num(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        if (t.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String value(String s) {
        return s == null ? "" : s.trim();
    }
}
