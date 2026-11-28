package app.arifnurrohim.battery;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    private static final String CREDIT = "created by https://arifnurrohim.my.id/";
    private static final String CREDIT_LINK = "https://arifnurrohim.my.id/";

    private Palette p;

    private int mode = Settings.MODE_AUTO;

    private View statsView;
    private View settingsView;
    private Tab tabStats;
    private Tab tabSettings;
    private int activeTab = 0;
    private final View[] modeRadio = new View[Settings.MODE_COUNT];

    private GaugeView gauge;
    private TextView percentView;
    private TextView statusView;
    private TextView etaView;
    private TextView sourceBadge;
    private TextView sourceView;

    private Stat healthStat;
    private Stat cycleStat;
    private Stat tempStat;
    private Stat voltageStat;
    private Stat currentStat;
    private Stat powerStat;
    private Stat fullStat;
    private Stat designStat;

    private TextView modelValue;
    private TextView techValue;
    private TextView healthDetailValue;
    private TextView maxVoltageValue;
    private TextView counterValue;

    private BarView retentionBar;
    private TextView retentionValue;
    private TextView retentionSub;

    private Handler ui;
    private ExecutorService io;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private volatile boolean running = false;

    private static final int SHIZUKU_REQUEST = ShizukuSupport.PERMISSION_REQUEST_CODE;

    private boolean shizukuPermissionAsked = false;

    private final Shizuku.OnBinderReceivedListener shizukuBinderListener = () -> {
        if (!ShizukuSupport.hasPermission() && !shizukuPermissionAsked) {
            shizukuPermissionAsked = true;
            ShizukuSupport.requestPermission();
        }
    };

    private final Shizuku.OnRequestPermissionResultListener shizukuPermissionListener =
            (requestCode, grantResult) -> {
                if (requestCode == SHIZUKU_REQUEST
                        && grantResult == PackageManager.PERMISSION_GRANTED) {
                    refreshNow();
                }
            };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            ui.postDelayed(this, 2000);
            if (!busy.compareAndSet(false, true)) {
                return;
            }
            io.execute(() -> {
                try {
                    final int currentMode = mode;
                    BatteryData quick = null;
                    try {
                        quick = BatteryReader.read(MainActivity.this, currentMode, false);
                    } catch (Throwable ignored) {
                    }
                    if (quick != null) {
                        final BatteryData fast = quick;
                        ui.post(() -> {
                            if (running) {
                                apply(fast);
                            }
                        });
                    }

                    BatteryData full = null;
                    try {
                        full = BatteryReader.read(MainActivity.this, currentMode, true);
                    } catch (Throwable ignored) {
                    }
                    if (full != null) {
                        final BatteryData result = full;
                        ui.post(() -> {
                            if (running) {
                                apply(result);
                            }
                        });
                    }
                } finally {
                    busy.set(false);
                }
            });
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        boolean dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        p = Palette.of(dark);
        mode = Settings.mode(this);

        configureWindow(dark);

        ui = new Handler(Looper.getMainLooper());
        io = Executors.newSingleThreadExecutor();

        setContentView(buildShell());
        updateModeRadios();

        try {
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderListener);
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener);
        } catch (Throwable ignored) {
        }
    }

    private void configureWindow(boolean dark) {
        Window window = getWindow();
        window.setStatusBarColor(p.base);
        window.setNavigationBarColor(p.base);

        int flags = window.getDecorView().getSystemUiVisibility();
        if (!dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    protected void onResume() {
        super.onResume();
        running = true;
        if (mode == Settings.MODE_AUTO || mode == Settings.MODE_SHIZUKU) {
            ShizukuSupport.requestPermission();
        }
        ui.removeCallbacks(tick);
        tick.run();
    }

    @Override
    protected void onPause() {
        running = false;
        ui.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        running = false;
        ui.removeCallbacks(tick);
        try {
            Shizuku.removeBinderReceivedListener(shizukuBinderListener);
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener);
        } catch (Throwable ignored) {
        }
        io.shutdownNow();
        super.onDestroy();
    }

    private void refreshNow() {
        if (!running) {
            return;
        }
        ui.removeCallbacks(tick);
        tick.run();
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(p.base);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int side = dp(20);
        root.setPadding(side, dp(18), side, dp(30));

        root.addView(header(), matchWrap());

        root.addView(gaugeCard(), topMargin(matchWrap(), 18));

        root.addView(section("Overview", p.blue), matchWrap());
        healthStat = stat("Health", "—", "retention", p.blue);
        cycleStat = stat("Cycles", "—", "charge cycles", p.mauve);
        root.addView(statRow(healthStat, cycleStat), matchWrap());

        tempStat = stat("Temperature", "—", "battery", p.peach);
        voltageStat = stat("Voltage", "—", "right now", p.sky);
        root.addView(statRow(tempStat, voltageStat), topMargin(matchWrap(), 12));

        root.addView(section("Capacity", p.green), matchWrap());
        root.addView(retentionCard(), matchWrap());

        root.addView(section("Power", p.peach), matchWrap());
        currentStat = stat("Current", "—", "draw", p.teal);
        powerStat = stat("Power", "—", "instant", p.yellow);
        root.addView(statRow(currentStat, powerStat), matchWrap());

        fullStat = stat("Full charge", "—", "at 100%", p.green);
        designStat = stat("Design capacity", "—", "rated", p.lavender);
        root.addView(statRow(fullStat, designStat), topMargin(matchWrap(), 12));

        root.addView(section("Device", p.sky), matchWrap());
        root.addView(deviceCard(), matchWrap());

        root.addView(footer(), topMargin(matchWrap(), 26));

        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private View buildShell() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(p.base);

        FrameLayout host = new FrameLayout(this);
        statsView = buildUi();
        settingsView = buildSettingsView();
        host.addView(statsView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        host.addView(settingsView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        settingsView.setVisibility(View.GONE);

        shell.addView(host, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        shell.addView(bottomBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        showTab(0);
        return shell;
    }

    private View bottomBar() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(p.mantle);

        View line = new View(this);
        line.setBackgroundColor(withAlpha(p.surface1, 160));
        outer.addView(line, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(12), dp(4), dp(12), dp(8));

        tabStats = tab("Stats", 0);
        tabSettings = tab("Settings", 1);
        bar.addView(tabStats.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(tabSettings.view, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        outer.addView(bar, matchWrap());
        return outer;
    }

    private Tab tab(String name, final int index) {
        Tab tab = new Tab();

        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER_HORIZONTAL);
        view.setPadding(0, dp(6), 0, 0);
        view.setClickable(true);
        view.setFocusable(true);

        View indicator = new View(this);
        LinearLayout.LayoutParams indicatorParams = new LinearLayout.LayoutParams(dp(22), dp(3));
        indicatorParams.bottomMargin = dp(6);
        view.addView(indicator, indicatorParams);

        TextView label = text(name, 12f, p.overlay1, true);
        view.addView(label);

        view.setOnClickListener(v -> showTab(index));

        tab.view = view;
        tab.label = label;
        tab.indicator = indicator;
        return tab;
    }

    private void showTab(int index) {
        activeTab = index;
        if (statsView != null) {
            statsView.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        }
        if (settingsView != null) {
            settingsView.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        }
        if (tabStats != null) {
            styleTab(tabStats, index == 0);
        }
        if (tabSettings != null) {
            styleTab(tabSettings, index == 1);
        }
        if (index == 1) {
            updateModeRadios();
        }
    }

    private void styleTab(Tab tab, boolean active) {
        tab.label.setTextColor(active ? p.mauve : p.overlay1);
        GradientDrawable indicator = new GradientDrawable();
        indicator.setColor(active ? p.mauve : 0x00000000);
        indicator.setCornerRadius(dp(2));
        tab.indicator.setBackground(indicator);
    }

    private View buildSettingsView() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(p.base);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(30));

        root.addView(settingsHero(), matchWrap());

        settingsSection(root, "Data source");
        LinearLayout modeCard = settingsCard();
        for (int i = 0; i < Settings.MODE_COUNT; i++) {
            if (i > 0) {
                settingsDivider(modeCard);
            }
            modeCard.addView(modeRow(i));
        }
        root.addView(modeCard, matchWrap());

        settingsSection(root, "About");
        LinearLayout about = settingsCard();
        about.addView(infoRow("Developer", "Arif Nur Rohim"));
        settingsDivider(about);
        about.addView(infoRow("Version", "1.1"));
        settingsDivider(about);
        about.addView(linkRow("Website", "arifnurrohim.my.id", CREDIT_LINK));
        root.addView(about, matchWrap());

        root.addView(settingsCredit(), topMargin(matchWrap(), 18));

        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private View settingsHero() {
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(18), dp(20), dp(18), dp(20));

        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{blend(p.surface0, p.mantle, 0.25f), p.mantle});
        background.setCornerRadius(dp(24));
        background.setStroke(dp(1), p.surface1);
        hero.setBackground(background);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setPadding(dp(6), dp(6), dp(6), dp(6));
        icon.setClipToOutline(true);
        icon.setImageResource(R.mipmap.ic_launcher);
        GradientDrawable iconBackground = new GradientDrawable();
        iconBackground.setColor(p.mantle);
        iconBackground.setCornerRadius(dp(18));
        iconBackground.setStroke(dp(1), withAlpha(p.mauve, 110));
        icon.setBackground(iconBackground);
        hero.addView(icon, new LinearLayout.LayoutParams(dp(62), dp(62)));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams columnParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        columnParams.leftMargin = dp(16);
        hero.addView(column, columnParams);

        column.addView(text("Settings", 24f, p.text, true));
        column.addView(text("BatteryStats preferences", 12f, p.subtext0, false),
                topMargin(matchWrap(), 3));

        TextView chip = text("v1.1", 10f, p.mauve, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(9), dp(4), dp(9), dp(4));
        GradientDrawable chipBackground = new GradientDrawable();
        chipBackground.setColor(withAlpha(p.mauve, 34));
        chipBackground.setCornerRadius(dp(9));
        chip.setBackground(chipBackground);
        column.addView(chip, topMargin(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT), 8));

        return hero;
    }

    private void settingsSection(LinearLayout parent, String label) {
        TextView view = text(label.toUpperCase(Locale.US), 10f, p.overlay1, true);
        view.setLetterSpacing(0.14f);
        view.setPadding(dp(6), 0, 0, 0);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(24);
        params.bottomMargin = dp(8);
        parent.addView(view, params);
    }

    private LinearLayout settingsCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(16));
        GradientDrawable background = new GradientDrawable();
        background.setColor(p.mantle);
        background.setCornerRadius(dp(20));
        background.setStroke(dp(1), p.surface0);
        card.setBackground(background);
        return card;
    }

    private void settingsDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(p.surface0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        params.topMargin = dp(8);
        params.bottomMargin = dp(8);
        parent.addView(divider, params);
    }

    private View modeRow(final int value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(10), dp(6), dp(10));
        row.setClickable(true);
        row.setFocusable(true);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        row.addView(column, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        column.addView(text(Settings.label(value), 15f, p.text, true));
        TextView subtitle = text(Settings.description(value), 12f, p.subtext0, false);
        subtitle.setLineSpacing(dp(1), 1f);
        column.addView(subtitle, topMargin(matchWrap(), 3));

        View radio = new View(this);
        LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(dp(20), dp(20));
        radioParams.leftMargin = dp(12);
        row.addView(radio, radioParams);
        modeRadio[value] = radio;

        row.setOnClickListener(v -> selectMode(value));
        return row;
    }

    private void updateModeRadios() {
        for (int i = 0; i < modeRadio.length; i++) {
            View radio = modeRadio[i];
            if (radio == null) {
                continue;
            }
            GradientDrawable background = new GradientDrawable();
            background.setShape(GradientDrawable.OVAL);
            if (i == mode) {
                background.setColor(p.mauve);
            } else {
                background.setColor(0x00000000);
                background.setStroke(dp(1), p.surface2);
            }
            radio.setBackground(background);
        }
    }

    private void selectMode(int value) {
        if (mode == value) {
            return;
        }
        mode = value;
        Settings.setMode(this, value);
        updateModeRadios();
        if (value == Settings.MODE_AUTO || value == Settings.MODE_SHIZUKU) {
            ShizukuSupport.requestPermission();
        }
        refreshNow();
    }

    private View infoRow(String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(12), dp(6), dp(12));

        TextView name = text(label, 13f, p.overlay1, false);
        row.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView content = text(value, 13f, p.text, false);
        content.setGravity(Gravity.END);
        row.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private View linkRow(String label, String value, final String url) {
        View row = infoRow(label, value);
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception ignored) {
            }
        });
        return row;
    }

    private View settingsCredit() {
        SpannableString credit = new SpannableString(CREDIT);
        credit.setSpan(new ForegroundColorSpan(p.lavender), 11, credit.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView view = text(credit, 12f, p.overlay1, false);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(12), dp(8), dp(12), dp(8));
        view.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(CREDIT_LINK)));
            } catch (Exception ignored) {
            }
        });
        return view;
    }

    private View header() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);

        SpannableString brand = new SpannableString("BatteryStats");
        brand.setSpan(new ForegroundColorSpan(p.lavender), 0, 7,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        brand.setSpan(new ForegroundColorSpan(p.text), 7, brand.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView title = text(brand, 28f, p.text, true);
        title.setIncludeFontPadding(false);
        titles.addView(title);

        String device = capitalize(Build.MANUFACTURER) + " " + Build.MODEL
                + "  ·  Android " + Build.VERSION.RELEASE;
        TextView subtitle = text(device, 12f, p.overlay1, false);
        subtitle.setPadding(0, dp(5), 0, 0);
        titles.addView(subtitle);

        header.addView(titles, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        sourceBadge = text("ROOT", 9f, p.mauve, true);
        sourceBadge.setLetterSpacing(0.14f);
        sourceBadge.setPadding(dp(9), dp(5), dp(9), dp(5));
        sourceBadge.setBackground(pill(p.mauve));
        sourceBadge.setVisibility(View.GONE);
        header.addView(sourceBadge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return header;
    }

    private View gaugeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(16));
        card.setBackground(cardBackground());

        FrameLayout box = new FrameLayout(this);
        card.addView(box, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(238)));

        gauge = new GaugeView(this);
        box.addView(gauge, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        box.addView(center, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        percentView = text("—", 58f, p.text, true);
        percentView.setGravity(Gravity.CENTER);
        percentView.setIncludeFontPadding(false);
        center.addView(percentView);

        statusView = text("—", 11f, p.overlay1, true);
        statusView.setLetterSpacing(0.12f);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(dp(12), dp(5), dp(12), dp(5));
        statusView.setBackground(pill(p.overlay1));
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = dp(8);
        statusParams.gravity = Gravity.CENTER_HORIZONTAL;
        center.addView(statusView, statusParams);

        etaView = text("", 12f, p.overlay1, false);
        etaView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams etaParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etaParams.topMargin = dp(7);
        etaParams.gravity = Gravity.CENTER_HORIZONTAL;
        center.addView(etaView, etaParams);

        return card;
    }

    private View retentionCard() {
        LinearLayout card = card(16);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = text("Capacity retention", 12f, p.overlay1, false);
        top.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        retentionValue = text("—", 18f, p.text, true);
        top.addView(retentionValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(top);

        retentionBar = new BarView(this);
        retentionBar.setColors(p.green, p.surface2);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        barParams.topMargin = dp(12);
        card.addView(retentionBar, barParams);

        retentionSub = text("—", 11f, p.overlay0, false);
        retentionSub.setPadding(0, dp(10), 0, 0);
        card.addView(retentionSub);

        return card;
    }

    private View deviceCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(6), dp(16), dp(6));
        card.setBackground(cardBackground());

        modelValue = detailRow(card, "Battery model", 0);
        techValue = detailRow(card, "Technology", 1);
        healthDetailValue = detailRow(card, "Kernel health", 2);
        maxVoltageValue = detailRow(card, "Max voltage", 3);
        counterValue = detailRow(card, "Charge counter", 4);

        return card;
    }

    private TextView detailRow(LinearLayout card, String label, int index) {
        if (index > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(withAlpha(p.surface1, 210));
            card.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        }

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        TextView name = text(label, 12f, p.overlay1, false);
        row.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = text("—", 13f, p.text, false);
        value.setGravity(Gravity.END);
        value.setSingleLine(true);
        value.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(value, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(row);
        return value;
    }

    private View footer() {
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);

        View line = new View(this);
        line.setBackgroundColor(p.surface1);
        footer.addView(line, new LinearLayout.LayoutParams(dp(44), dp(1)));

        sourceView = text("Live battery telemetry", 10f, p.overlay0, false);
        sourceView.setGravity(Gravity.CENTER);
        sourceView.setPadding(0, dp(12), 0, dp(2));
        footer.addView(sourceView);

        SpannableString credit = new SpannableString(CREDIT);
        credit.setSpan(new ForegroundColorSpan(p.lavender), 11, credit.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView creditView = text(credit, 12f, p.overlay1, false);
        creditView.setGravity(Gravity.CENTER);
        creditView.setPadding(dp(12), dp(8), dp(12), dp(8));
        creditView.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(CREDIT_LINK)));
            } catch (Exception ignored) {
            }
        });
        footer.addView(creditView);

        return footer;
    }

    private void apply(BatteryData d) {
        int level = Math.max(0, Math.min(100, d.capacity));
        int accent = d.full() ? p.green : d.charging() ? p.teal : p.levelColor(level);

        gauge.setColors(accent, p.surface1, p.base);
        gauge.setLevel(level, true);
        setPercent(level);

        String status = isBlank(d.status) ? "Unknown" : d.status;
        int statusColor = p.statusColor(status);
        statusView.setText(status.toUpperCase(Locale.US));
        statusView.setTextColor(statusColor);
        statusView.setBackground(pill(statusColor));

        String eta = etaText(d);
        etaView.setText(eta);
        etaView.setVisibility(eta.isEmpty() ? View.GONE : View.VISIBLE);

        if (d.source == BatteryData.SOURCE_ROOT) {
            showBadge("ROOT", p.mauve);
        } else if (d.source == BatteryData.SOURCE_SHIZUKU) {
            showBadge("SHIZUKU", p.blue);
        } else if (d.source == BatteryData.SOURCE_SYSFS) {
            showBadge("SYSFS", p.green);
        } else {
            sourceBadge.setVisibility(View.GONE);
        }

        double retention = d.retention();

        healthStat.value.setText(retentionText(retention));
        healthStat.value.setTextColor(p.healthColor(retention));
        healthStat.sub.setText(isBlank(d.health) ? "retention" : capitalize(d.health));

        cycleStat.value.setText(d.cycleCount > 0 ? grouped(d.cycleCount) : "—");

        tempStat.value.setText(Double.isNaN(d.tempC)
                ? "—" : String.format(Locale.US, "%.1f°C", d.tempC));
        tempStat.value.setTextColor(p.tempColor(d.tempC));

        voltageStat.value.setText(Double.isNaN(d.voltageV)
                ? "—" : String.format(Locale.US, "%.3f V", d.voltageV));

        currentStat.value.setText(Double.isNaN(d.currentA)
                ? "—" : grouped(Math.round(d.currentA * 1000)) + " mA");
        currentStat.sub.setText(d.charging() ? "input" : d.full() ? "idle" : "draw");

        powerStat.value.setText(Double.isNaN(d.powerW)
                ? "—" : String.format(Locale.US, "%.2f W", d.powerW));

        fullStat.value.setText(d.chargeFullUAh > 0
                ? grouped(Math.round(d.chargeFullUAh / 1000.0)) + " mAh" : "—");

        designStat.value.setText(d.chargeFullDesignUAh > 0
                ? grouped(Math.round(d.chargeFullDesignUAh / 1000.0)) + " mAh" : "—");

        if (Double.isNaN(retention)) {
            retentionValue.setText("—");
            retentionValue.setTextColor(p.overlay1);
            retentionBar.setColors(p.overlay1, p.surface2);
            retentionBar.setFraction(0f, true);
            retentionSub.setText("Capacity data unavailable");
        } else {
            int healthColor = p.healthColor(retention);
            retentionValue.setText(String.format(Locale.US, "%.1f%%", retention));
            retentionValue.setTextColor(healthColor);
            retentionBar.setColors(healthColor, p.surface2);
            retentionBar.setFraction((float) (retention / 100.0), true);

            long full = Math.round(d.chargeFullUAh / 1000.0);
            long design = Math.round(d.chargeFullDesignUAh / 1000.0);
            long lost = Math.max(0, design - full);
            retentionSub.setText(grouped(full) + " / " + grouped(design)
                    + " mAh  ·  " + grouped(lost) + " mAh lost");
        }

        modelValue.setText(isBlank(d.model) ? "—" : d.model);
        techValue.setText(isBlank(d.technology) ? "—" : capitalize(d.technology));
        healthDetailValue.setText(isBlank(d.health) ? "—" : capitalize(d.health));
        healthDetailValue.setTextColor(p.healthStatusColor(d.health));
        maxVoltageValue.setText(d.maxVoltageUv > 0
                ? String.format(Locale.US, "%.2f V", d.maxVoltageUv / 1_000_000.0) : "—");
        counterValue.setText(d.chargeCounterUAh > 0
                ? grouped(Math.round(d.chargeCounterUAh / 1000.0)) + " mAh" : "—");

        if (d.source == BatteryData.SOURCE_ROOT) {
            sourceView.setText("Battery sensors + root · refresh 2s");
        } else if (d.source == BatteryData.SOURCE_SHIZUKU) {
            sourceView.setText("Battery sensors + Shizuku · refresh 2s");
        } else if (d.source == BatteryData.SOURCE_SYSFS) {
            sourceView.setText("Live sysfs telemetry · refresh 2s");
        } else {
            sourceView.setText("Live system telemetry · refresh 2s");
        }
    }

    private void setPercent(int level) {
        String number = String.valueOf(level);
        SpannableString value = new SpannableString(number + "%");
        value.setSpan(new RelativeSizeSpan(0.42f), number.length(), value.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        value.setSpan(new ForegroundColorSpan(p.subtext0), number.length(), value.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        percentView.setText(value);
    }

    private String etaText(BatteryData d) {
        if (d.full()) {
            return "Fully charged";
        }
        double hours = d.remainingHours();
        if (!Double.isNaN(hours) && hours > 0 && hours < 1000) {
            int minutes = (int) Math.round(hours * 60);
            int h = minutes / 60;
            int m = minutes % 60;
            String time = h > 0 ? h + "h " + m + "m" : m + "m";
            return "≈ " + time + (d.charging() ? " to full" : " left");
        }
        return d.charging() ? "Charging" : "";
    }

    private String retentionText(double retention) {
        return Double.isNaN(retention)
                ? "—" : String.format(Locale.US, "%.1f%%", retention);
    }

    private LinearLayout statRow(Stat left, Stat right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        leftParams.rightMargin = dp(6);
        row.addView(left.view, leftParams);

        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rightParams.leftMargin = dp(6);
        row.addView(right.view, rightParams);

        return row;
    }

    private Stat stat(String title, String value, String sub, int accent) {
        LinearLayout card = card(16);

        TextView label = text(title.toUpperCase(Locale.US), 10f, accent, true);
        label.setLetterSpacing(0.14f);
        card.addView(label);

        TextView valueView = text(value, 22f, p.text, true);
        valueView.setPadding(0, dp(7), 0, 0);
        valueView.setIncludeFontPadding(false);
        card.addView(valueView);

        TextView subView = text(sub, 11f, p.overlay0, false);
        subView.setPadding(0, dp(3), 0, 0);
        card.addView(subView);

        return new Stat(card, valueView, subView);
    }

    private LinearLayout card(int padding) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        card.setBackground(cardBackground());
        return card;
    }

    private GradientDrawable cardBackground() {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{p.surface0, blend(p.surface0, p.surface1, 0.55f)});
        background.setCornerRadius(dp(20));
        background.setStroke(dp(1), withAlpha(p.surface2, 150));
        return background;
    }

    private View section(String title, int accent) {
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.HORIZONTAL);
        holder.setGravity(Gravity.CENTER_VERTICAL);
        holder.setPadding(0, dp(26), 0, dp(10));

        View dot = new View(this);
        GradientDrawable dotBackground = new GradientDrawable();
        dotBackground.setColor(accent);
        dotBackground.setCornerRadius(dp(3));
        dot.setBackground(dotBackground);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(6), dp(6));
        dotParams.rightMargin = dp(8);
        holder.addView(dot, dotParams);

        TextView label = text(title.toUpperCase(Locale.US), 11f, p.overlay1, true);
        label.setLetterSpacing(0.16f);
        holder.addView(label);

        return holder;
    }

    private TextView text(CharSequence value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        }
        return view;
    }

    private void showBadge(String label, int color) {
        sourceBadge.setText(label);
        sourceBadge.setTextColor(color);
        sourceBadge.setBackground(pill(color));
        sourceBadge.setVisibility(View.VISIBLE);
    }

    private GradientDrawable pill(int color) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(withAlpha(color, 38));
        background.setCornerRadius(dp(100));
        background.setStroke(dp(1), withAlpha(color, 95));
        return background;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams topMargin(LinearLayout.LayoutParams params, int topDp) {
        params.topMargin = dp(topDp);
        return params;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static int blend(int from, int to, float amount) {
        float inverse = 1f - amount;
        int r = Math.round(((from >> 16) & 0xFF) * inverse + ((to >> 16) & 0xFF) * amount);
        int g = Math.round(((from >> 8) & 0xFF) * inverse + ((to >> 8) & 0xFF) * amount);
        int b = Math.round((from & 0xFF) * inverse + (to & 0xFF) * amount);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static String grouped(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static final class Tab {
        LinearLayout view;
        TextView label;
        View indicator;
    }

    private static final class Stat {
        final LinearLayout view;
        final TextView value;
        final TextView sub;

        Stat(LinearLayout view, TextView value, TextView sub) {
            this.view = view;
            this.value = value;
            this.sub = sub;
        }
    }
}
