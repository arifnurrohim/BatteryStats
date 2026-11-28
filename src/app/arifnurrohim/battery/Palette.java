package app.arifnurrohim.battery;

import android.graphics.Color;

final class Palette {

    final boolean dark;

    final int base;
    final int mantle;
    final int crust;
    final int text;
    final int subtext1;
    final int subtext0;
    final int overlay2;
    final int overlay1;
    final int overlay0;
    final int surface2;
    final int surface1;
    final int surface0;
    final int blue;
    final int lavender;
    final int sapphire;
    final int sky;
    final int teal;
    final int green;
    final int yellow;
    final int peach;
    final int maroon;
    final int red;
    final int mauve;
    final int pink;
    final int flamingo;
    final int rosewater;

    private Palette(boolean dark) {
        this.dark = dark;
        if (dark) {
            base = Color.parseColor("#1E1E2E");
            mantle = Color.parseColor("#181825");
            crust = Color.parseColor("#11111B");
            text = Color.parseColor("#CDD6F4");
            subtext1 = Color.parseColor("#BAC2DE");
            subtext0 = Color.parseColor("#A6ADC8");
            overlay2 = Color.parseColor("#9399B2");
            overlay1 = Color.parseColor("#7F849C");
            overlay0 = Color.parseColor("#6C7086");
            surface2 = Color.parseColor("#585B70");
            surface1 = Color.parseColor("#45475A");
            surface0 = Color.parseColor("#313244");
            blue = Color.parseColor("#89B4FA");
            lavender = Color.parseColor("#B4BEFE");
            sapphire = Color.parseColor("#74C7EC");
            sky = Color.parseColor("#89DCEB");
            teal = Color.parseColor("#94E2D5");
            green = Color.parseColor("#A6E3A1");
            yellow = Color.parseColor("#F9E2AF");
            peach = Color.parseColor("#FAB387");
            maroon = Color.parseColor("#EBA0AC");
            red = Color.parseColor("#F38BA8");
            mauve = Color.parseColor("#CBA6F7");
            pink = Color.parseColor("#F5C2E7");
            flamingo = Color.parseColor("#F2CDCD");
            rosewater = Color.parseColor("#F5E0DC");
        } else {
            base = Color.parseColor("#EFF1F5");
            mantle = Color.parseColor("#E6E9EF");
            crust = Color.parseColor("#DCE0E8");
            text = Color.parseColor("#4C4F69");
            subtext1 = Color.parseColor("#5C5F77");
            subtext0 = Color.parseColor("#6C6F85");
            overlay2 = Color.parseColor("#7C7F93");
            overlay1 = Color.parseColor("#8C8FA1");
            overlay0 = Color.parseColor("#9CA0B0");
            surface2 = Color.parseColor("#ACB0BE");
            surface1 = Color.parseColor("#BCC0CC");
            surface0 = Color.parseColor("#CCD0DA");
            blue = Color.parseColor("#1E66F5");
            lavender = Color.parseColor("#7287FD");
            sapphire = Color.parseColor("#209FB5");
            sky = Color.parseColor("#04A5E5");
            teal = Color.parseColor("#179299");
            green = Color.parseColor("#40A02B");
            yellow = Color.parseColor("#DF8E1D");
            peach = Color.parseColor("#FE640B");
            maroon = Color.parseColor("#E64553");
            red = Color.parseColor("#D20F39");
            mauve = Color.parseColor("#8839EF");
            pink = Color.parseColor("#EA76CB");
            flamingo = Color.parseColor("#DD7878");
            rosewater = Color.parseColor("#DC8A78");
        }
    }

    static Palette of(boolean dark) {
        return new Palette(dark);
    }

    int levelColor(int level) {
        if (level <= 10) {
            return red;
        }
        if (level <= 20) {
            return peach;
        }
        if (level <= 50) {
            return yellow;
        }
        return green;
    }

    int healthColor(double retention) {
        if (Double.isNaN(retention)) {
            return overlay1;
        }
        if (retention >= 80) {
            return green;
        }
        if (retention >= 60) {
            return yellow;
        }
        if (retention >= 40) {
            return peach;
        }
        return red;
    }

    int tempColor(double celsius) {
        if (Double.isNaN(celsius)) {
            return overlay1;
        }
        if (celsius >= 45) {
            return red;
        }
        if (celsius >= 40) {
            return peach;
        }
        if (celsius >= 35) {
            return yellow;
        }
        return green;
    }

    int healthStatusColor(String health) {
        if (health == null) {
            return overlay1;
        }
        if (health.equalsIgnoreCase("Good")) {
            return green;
        }
        if (health.equalsIgnoreCase("Cold")) {
            return sky;
        }
        if (health.equalsIgnoreCase("Unknown")) {
            return overlay1;
        }
        return red;
    }

    int statusColor(String status) {
        if (status == null) {
            return overlay1;
        }
        if (status.equalsIgnoreCase("Charging")) {
            return teal;
        }
        if (status.equalsIgnoreCase("Full")) {
            return green;
        }
        if (status.equalsIgnoreCase("Discharging")) {
            return yellow;
        }
        if (status.equalsIgnoreCase("Not charging")) {
            return peach;
        }
        return overlay1;
    }
}
