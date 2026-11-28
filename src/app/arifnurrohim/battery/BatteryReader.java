package app.arifnurrohim.battery;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class BatteryReader {

    private static final String BASE = "/sys/class/power_supply/battery/";

    private static final String[] SYSFS_FIELDS = {
            "capacity",
            "status",
            "cycle_count",
            "health",
            "charge_full",
            "charge_full_design",
            "charge_counter",
            "temp",
            "voltage_now",
            "voltage_max",
            "current_now",
            "power_now",
            "technology",
            "model_name",
            "time_to_empty_avg",
            "time_to_full_now",
            "time_to_full_avg"
    };

    private static final String[] ROOT_FIELDS = {
            "charge_full",
            "charge_full_design",
            "model_name",
            "voltage_max",
            "cycle_count",
            "charge_counter",
            "current_now"
    };

    private static final long ROOT_TTL_MS = 30 * 60 * 1000L;
    private static final long ROOT_RETRY_MS = 5 * 60 * 1000L;

    private static final int SYSFS_UNKNOWN = 0;
    private static final int SYSFS_OK = 1;
    private static final int SYSFS_BLOCKED = 2;

    private static int sSysfsState = SYSFS_UNKNOWN;
    private static volatile boolean sRootFailed = false;
    private static volatile long sNextRootAttempt = 0L;
    private static volatile BatteryData sRootCache;
    private static volatile long sRootStamp = 0L;

    private BatteryReader() {
    }

    static BatteryData read(Context context, int mode, boolean deep) {
        BatteryData d = new BatteryData();
        fillFromBatteryManager(context, d);

        Map<String, String> sysfs = readSysfs();
        if (sysfs != null) {
            applySysfs(d, sysfs);
            d.source = BatteryData.SOURCE_SYSFS;
        }

        if (deep && mode != Settings.MODE_NON_ROOT) {
            boolean tryRoot = mode == Settings.MODE_ROOT
                    || (mode == Settings.MODE_AUTO && sysfs == null);
            boolean tryShizuku = mode == Settings.MODE_SHIZUKU
                    || (mode == Settings.MODE_AUTO && sysfs == null);

            if (tryRoot) {
                BatteryData root = rootCached();
                if (root != null) {
                    mergeRoot(d, root);
                    d.source = BatteryData.SOURCE_ROOT;
                }
            }
            if (tryShizuku && d.source != BatteryData.SOURCE_ROOT) {
                BatteryData shizuku = ShizukuSupport.readCached();
                if (shizuku != null) {
                    mergeRoot(d, shizuku);
                    d.source = BatteryData.SOURCE_SHIZUKU;
                }
            }
        }

        if (d.capacity < 0) {
            d.capacity = 0;
        }
        return d;
    }

    private static void applySysfs(BatteryData d, Map<String, String> m) {
        Long cap = num(m.get("capacity"));
        if (cap != null) {
            d.capacity = cap.intValue();
        }

        Long cycles = num(m.get("cycle_count"));
        if (cycles != null) {
            d.cycleCount = cycles.intValue();
        }

        String status = value(m.get("status"));
        if (!status.isEmpty()) {
            d.status = status;
        }
        String health = value(m.get("health"));
        if (!health.isEmpty()) {
            d.health = health;
        }
        String tech = value(m.get("technology"));
        if (!tech.isEmpty()) {
            d.technology = tech;
        }
        String model = value(m.get("model_name"));
        if (!model.isEmpty()) {
            d.model = model;
        }

        Long temp = num(m.get("temp"));
        if (temp != null) {
            d.tempC = temp / 10.0;
        }

        Long voltage = num(m.get("voltage_now"));
        if (voltage != null) {
            d.voltageV = voltage / 1_000_000.0;
        }

        Long current = num(m.get("current_now"));
        if (current != null) {
            d.currentA = Math.abs(current) / 1_000_000.0;
        }

        Long power = num(m.get("power_now"));
        if (power != null) {
            d.powerW = Math.abs(power) / 1_000_000.0;
        }

        Long full = num(m.get("charge_full"));
        if (full != null) {
            d.chargeFullUAh = full;
        }

        Long design = num(m.get("charge_full_design"));
        if (design != null) {
            d.chargeFullDesignUAh = design;
        }

        Long counter = num(m.get("charge_counter"));
        if (counter != null) {
            d.chargeCounterUAh = counter;
        }

        Long maxV = num(m.get("voltage_max"));
        if (maxV != null) {
            d.maxVoltageUv = maxV;
        }

        Long empty = num(m.get("time_to_empty_avg"));
        if (empty != null) {
            d.timeToEmptySec = empty;
        }

        Long fullNow = num(m.get("time_to_full_now"));
        Long fullAvg = num(m.get("time_to_full_avg"));
        if (fullNow != null && fullNow > 0) {
            d.timeToFullSec = fullNow;
        } else if (fullAvg != null) {
            d.timeToFullSec = fullAvg;
        }

        if (!Double.isNaN(d.voltageV) && !Double.isNaN(d.currentA) && d.currentA > 0) {
            d.powerW = d.voltageV * d.currentA;
        }
    }

    private static void mergeRoot(BatteryData d, BatteryData r) {
        if (d.chargeFullUAh <= 0) {
            d.chargeFullUAh = r.chargeFullUAh;
        }
        if (d.chargeFullDesignUAh <= 0) {
            d.chargeFullDesignUAh = r.chargeFullDesignUAh;
        }
        if (isBlank(d.model)) {
            d.model = r.model;
        }
        if (d.maxVoltageUv <= 0) {
            d.maxVoltageUv = r.maxVoltageUv;
        }
        if (d.cycleCount <= 0) {
            d.cycleCount = r.cycleCount;
        }
        if (d.chargeCounterUAh <= 0) {
            d.chargeCounterUAh = r.chargeCounterUAh;
        }
        if (Double.isNaN(d.currentA) && !Double.isNaN(r.currentA)) {
            d.currentA = r.currentA;
        }
        if (Double.isNaN(d.powerW) && !Double.isNaN(d.voltageV) && !Double.isNaN(d.currentA)) {
            d.powerW = d.voltageV * d.currentA;
        }
    }

    private static Map<String, String> readSysfs() {
        if (sSysfsState == SYSFS_BLOCKED) {
            return null;
        }

        if (sSysfsState == SYSFS_UNKNOWN) {
            String probe = direct(BASE + "capacity");
            if (probe == null) {
                sSysfsState = SYSFS_BLOCKED;
                return null;
            }
            sSysfsState = SYSFS_OK;
        }

        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        for (String field : SYSFS_FIELDS) {
            String v = direct(BASE + field);
            if (v != null) {
                out.put(field, v);
            }
        }
        return out.isEmpty() ? null : out;
    }

    private static String direct(String path) {
        try {
            File f = new File(path);
            if (!f.exists()) {
                return null;
            }
            try (BufferedReader r = new BufferedReader(new FileReader(f))) {
                String line = r.readLine();
                return line == null ? null : line.trim();
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static BatteryData rootCached() {
        long now = System.currentTimeMillis();
        BatteryData cached = sRootCache;
        if (cached != null && now - sRootStamp < ROOT_TTL_MS) {
            return cached;
        }
        if (sRootFailed || now < sNextRootAttempt) {
            return cached;
        }

        Map<String, String> values = rootRead();
        if (values == null) {
            return cached;
        }

        BatteryData r = new BatteryData();
        applyRoot(r, values);
        sRootCache = r;
        sRootStamp = now;
        return r;
    }

    private static void applyRoot(BatteryData d, Map<String, String> m) {
        Long full = num(m.get("charge_full"));
        if (full != null) {
            d.chargeFullUAh = full;
        }
        Long design = num(m.get("charge_full_design"));
        if (design != null) {
            d.chargeFullDesignUAh = design;
        }
        Long maxV = num(m.get("voltage_max"));
        if (maxV != null) {
            d.maxVoltageUv = maxV;
        }
        Long cycles = num(m.get("cycle_count"));
        if (cycles != null) {
            d.cycleCount = cycles.intValue();
        }
        Long counter = num(m.get("charge_counter"));
        if (counter != null) {
            d.chargeCounterUAh = counter;
        }
        Long current = num(m.get("current_now"));
        if (current != null) {
            d.currentA = Math.abs(current) / 1_000_000.0;
        }
        String model = value(m.get("model_name"));
        if (!model.isEmpty()) {
            d.model = model;
        }
    }

    private static Map<String, String> rootRead() {
        StringBuilder cmd = new StringBuilder();
        for (String field : ROOT_FIELDS) {
            cmd.append("printf '\\n@@")
                    .append(field)
                    .append("\\n'; cat '")
                    .append(BASE)
                    .append(field)
                    .append("' 2>/dev/null;");
        }

        Process process = null;
        try {
            process = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd.toString()});
            if (!process.waitFor(12, TimeUnit.SECONDS)) {
                process.destroy();
                sNextRootAttempt = System.currentTimeMillis() + ROOT_RETRY_MS;
                return null;
            }

            LinkedHashMap<String, String> out = new LinkedHashMap<>();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                String line;
                String key = null;
                while ((line = r.readLine()) != null) {
                    if (line.startsWith("@@")) {
                        key = line.substring(2).trim();
                    } else if (key != null) {
                        out.put(key, line.trim());
                        key = null;
                    }
                }
            }

            if (out.isEmpty()) {
                sRootFailed = true;
                return null;
            }
            return out;
        } catch (Exception e) {
            sRootFailed = true;
            if (process != null) {
                process.destroy();
            }
            return null;
        }
    }

    private static void fillFromBatteryManager(Context context, BatteryData d) {
        try {
            BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                int cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                if (cap >= 0) {
                    d.capacity = cap;
                }

                int counter = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                if (counter > 0) {
                    d.chargeCounterUAh = counter;
                }

                int current = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                if (current == Integer.MIN_VALUE) {
                    current = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE);
                }
                if (current != Integer.MIN_VALUE) {
                    double amps = Math.abs(current) / 1_000_000.0;
                    if (amps > 0 && amps < 100) {
                        d.currentA = amps;
                    }
                }
            }

            Intent intent = context.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (intent == null) {
                return;
            }

            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                d.capacity = Math.round(level * 100f / scale);
            }

            String status = statusText(intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1));
            if (!isBlank(status)) {
                d.status = status;
            }

            String health = healthText(intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1));
            if (!isBlank(health)) {
                d.health = health;
            }

            String tech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
            if (!isBlank(tech)) {
                d.technology = tech;
            }

            int temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
            if (temp != Integer.MIN_VALUE) {
                d.tempC = temp / 10.0;
            }

            int voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, Integer.MIN_VALUE);
            if (voltage != Integer.MIN_VALUE) {
                d.voltageV = voltage / 1000.0;
            }

            int cycle = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1);
            if (cycle >= 0) {
                d.cycleCount = cycle;
            }

            if (!Double.isNaN(d.voltageV) && !Double.isNaN(d.currentA) && d.currentA > 0) {
                d.powerW = d.voltageV * d.currentA;
            }

        } catch (Exception ignored) {
        }
    }

    private static String statusText(int status) {
        switch (status) {
            case BatteryManager.BATTERY_STATUS_CHARGING:
                return "Charging";
            case BatteryManager.BATTERY_STATUS_DISCHARGING:
                return "Discharging";
            case BatteryManager.BATTERY_STATUS_FULL:
                return "Full";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING:
                return "Not charging";
            default:
                return "Unknown";
        }
    }

    private static String healthText(int health) {
        switch (health) {
            case BatteryManager.BATTERY_HEALTH_GOOD:
                return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                return "Overheat";
            case BatteryManager.BATTERY_HEALTH_DEAD:
                return "Dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                return "Over voltage";
            case BatteryManager.BATTERY_HEALTH_COLD:
                return "Cold";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE:
                return "Failure";
            default:
                return "Unknown";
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

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
