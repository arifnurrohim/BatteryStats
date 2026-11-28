package app.arifnurrohim.battery;

final class BatteryData {

    static final int SOURCE_SYSTEM = 0;
    static final int SOURCE_SYSFS = 1;
    static final int SOURCE_ROOT = 2;
    static final int SOURCE_SHIZUKU = 3;

    int capacity = -1;
    int cycleCount = -1;
    String status = "";
    String health = "";
    String technology = "";
    String model = "";

    double tempC = Double.NaN;
    double voltageV = Double.NaN;
    double currentA = Double.NaN;
    double powerW = Double.NaN;

    long chargeFullUAh = -1;
    long chargeFullDesignUAh = -1;
    long chargeCounterUAh = -1;
    long maxVoltageUv = -1;

    long timeToEmptySec = -1;
    long timeToFullSec = -1;

    int source = SOURCE_SYSTEM;

    double retention() {
        if (chargeFullUAh <= 0 || chargeFullDesignUAh <= 0) {
            return Double.NaN;
        }
        return Math.min(100.0, chargeFullUAh * 100.0 / chargeFullDesignUAh);
    }

    boolean charging() {
        return "Charging".equalsIgnoreCase(status);
    }

    boolean full() {
        return "Full".equalsIgnoreCase(status);
    }

    double remainingHours() {
        if (charging() && timeToFullSec > 0) {
            return timeToFullSec / 3600.0;
        }
        if (!charging() && !full() && timeToEmptySec > 0) {
            return timeToEmptySec / 3600.0;
        }
        if (Double.isNaN(currentA) || currentA <= 0.001) {
            return Double.NaN;
        }
        double microAmps = currentA * 1_000_000.0;
        if (charging()) {
            if (chargeFullUAh > 0 && chargeCounterUAh > 0 && chargeFullUAh > chargeCounterUAh) {
                return (chargeFullUAh - chargeCounterUAh) / microAmps;
            }
        } else if (!full() && chargeCounterUAh > 0) {
            return chargeCounterUAh / microAmps;
        }
        return Double.NaN;
    }
}
