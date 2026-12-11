package com.lumi.settingspatcher;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final String SETTINGS_PKG = "com.oculus.panelapp.settings";
    private static final String VRSHELL_PKG  = "com.oculus.vrshell";

    private static final String KILL_COMMAND = "am force-stop " + SETTINGS_PKG + "; am force-stop " + VRSHELL_PKG;

    // Same palette as UX Patcher so the Singularity apps look like one family
    private static final int COLOR_BG      = Color.parseColor("#0F0F1A");
    private static final int COLOR_CARD    = Color.parseColor("#1A1A2E");
    private static final int COLOR_ACCENT  = Color.parseColor("#7B68EE");
    private static final int COLOR_LABEL   = Color.parseColor("#B3A6FF");
    private static final int COLOR_TEXT    = Color.WHITE;
    private static final int COLOR_DIM     = Color.parseColor("#9090B0");
    private static final int COLOR_NAV     = Color.parseColor("#C4C4DC");
    private static final int COLOR_LINE    = Color.parseColor("#22223A");
    private static final int COLOR_KILL    = Color.parseColor("#C62828");
    private static final int COLOR_BUTTON2 = Color.parseColor("#2A2A44");
    private static final int COLOR_SUCCESS = Color.parseColor("#66BB6A");
    private static final int COLOR_ERROR   = Color.parseColor("#EF5350");
    private static final int COLOR_WARN_BG = Color.parseColor("#3D2410");
    private static final int COLOR_WARN_TX = Color.parseColor("#FFCC80");

    private static final int WIDE_DP = 700;
    private static final String STATE_PAGE = "page";

    // ── Pages ─────────────────────────────────────────────────────────────────────────────
    private static final int PAGE_OVERVIEW = 0, PAGE_APPS = 1, PAGE_HELP = 2;
    private static final String[] PAGE_NAMES = {"Overview", "Apps", "Help"};
    private static final String[] PAGE_DESCS = {
            "What this module can patch in the installed Settings app, and the device it's running on.",
            "The Meta apps this module patches.",
            "Setup, logs and support."
    };

    private boolean wide;
    private int currentPage = PAGE_OVERVIEW;
    private final LinearLayout[] pages = new LinearLayout[PAGE_NAMES.length];
    private final TextView[] navItems = new TextView[PAGE_NAMES.length];
    private TextView pageTitle, pageDesc;
    private ScrollView scroll;
    private Button applyBtn;
    private View footer;
    private FrameLayout snackHost;
    private View snackView;
    private final Runnable snackHide = this::hideSnack;

    private PackageInfo settingsPi, vrshellPi;

    // Filled in by the shape check
    private TextView navChip, homeChip, metaAiChip, travelChip, footerSummary;
    private final List<TextView> overallChips = new ArrayList<>();
    private LinearLayout warnCard;
    private TextView warnText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (getActionBar() != null) getActionBar().hide();
        getWindow().setStatusBarColor(COLOR_BG);
        getWindow().setNavigationBarColor(COLOR_BG);

        settingsPi = packageInfo(SETTINGS_PKG);
        vrshellPi = packageInfo(VRSHELL_PKG);

        wide = getResources().getConfiguration().screenWidthDp >= WIDE_DP;
        final int pad = dp(wide ? 28 : 20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(COLOR_BG);
        root.setBaselineAligned(false);

        // ── Side menu ─────────────────────────────────────────────────────────────────────
        root.addView(buildNav(), new LinearLayout.LayoutParams(
                dp(wide ? 220 : 170), LinearLayout.LayoutParams.MATCH_PARENT));
        View navLine = new View(this);
        navLine.setBackgroundColor(COLOR_LINE);
        root.addView(navLine, new LinearLayout.LayoutParams(dp(1), LinearLayout.LayoutParams.MATCH_PARENT));

        // ── Page area: header, scrolling page, Apply bar ──────────────────────────────────
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);
        root.addView(main, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(pad, dp(20), pad, dp(12));
        pageTitle = new TextView(this);
        pageTitle.setTextColor(COLOR_TEXT);
        pageTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        pageTitle.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(pageTitle);
        pageDesc = new TextView(this);
        pageDesc.setTextColor(COLOR_DIM);
        pageDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(4);
        header.addView(pageDesc, descLp);
        main.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout pageHost = new LinearLayout(this);
        pageHost.setOrientation(LinearLayout.VERTICAL);
        pageHost.setPadding(pad, dp(4), pad, dp(32));
        scroll.addView(pageHost, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        main.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        for (int i = 0; i < pages.length; i++) {
            pages[i] = new LinearLayout(this);
            pages[i].setOrientation(LinearLayout.VERTICAL);
            pages[i].setVisibility(View.GONE);
            pageHost.addView(pages[i], new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        buildOverviewPage(pages[PAGE_OVERVIEW]);
        buildAppsPage(pages[PAGE_APPS]);
        buildHelpPage(pages[PAGE_HELP]);

        View footLine = new View(this);
        footLine.setBackgroundColor(COLOR_LINE);
        main.addView(footLine, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        footer = buildFooter(pad);
        main.addView(footer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // keep the Apply bar above any bottom system bar
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, 0, 0, insets.getSystemWindowInsetBottom());
            return insets;
        });

        snackHost = new FrameLayout(this);
        snackHost.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(snackHost);

        int start = savedInstanceState != null ? savedInstanceState.getInt(STATE_PAGE, PAGE_OVERVIEW) : PAGE_OVERVIEW;
        showPage(start);
        requestRoot();
        if (settingsPi != null) checkSettings(settingsPi);
        else showSettingsStatus(null, false, false);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(STATE_PAGE, currentPage);
    }

    // ── Side menu ─────────────────────────────────────────────────────────────────────────

    private View buildNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setPadding(dp(12), dp(20), dp(12), dp(16));

        TextView titleTv = new TextView(this);
        titleTv.setText("Settings Patcher");
        titleTv.setTextColor(COLOR_TEXT);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setPadding(dp(14), 0, dp(14), dp(16));
        nav.addView(titleTv);

        for (int i = 0; i < PAGE_NAMES.length; i++) {
            final int page = i;
            TextView item = new TextView(this);
            item.setText(PAGE_NAMES[i]);
            item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(14), 0, dp(14), 0);
            item.setFocusable(true);
            item.setClickable(true);
            item.setOnClickListener(v -> showPage(page));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
            lp.bottomMargin = dp(4);
            nav.addView(item, lp);
            navItems[i] = item;
        }

        View spacer = new View(this);
        nav.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));

        TextView version = new TextView(this);
        version.setText("Version " + versionName());
        version.setTextColor(COLOR_DIM);
        version.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        version.setPadding(dp(14), 0, dp(14), 0);
        nav.addView(version);
        return nav;
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    private void showPage(int page) {
        if (page < 0 || page >= pages.length) page = PAGE_OVERVIEW;
        currentPage = page;
        for (int i = 0; i < pages.length; i++) {
            boolean sel = i == page;
            pages[i].setVisibility(sel ? View.VISIBLE : View.GONE);
            navItems[i].setTextColor(sel ? COLOR_TEXT : COLOR_NAV);
            navItems[i].setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            navItems[i].setBackground(sel ? rounded(COLOR_BUTTON2, 10) : null);
        }
        pageTitle.setText(PAGE_NAMES[page]);
        pageDesc.setText(PAGE_DESCS[page]);
        scroll.scrollTo(0, 0);
    }

    // ── Apply bar ─────────────────────────────────────────────────────────────────────────

    private View buildFooter(int pad) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(pad, dp(12), pad, dp(16));

        footerSummary = new TextView(this);
        footerSummary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        footerSummary.setText("Checking the Settings app…");
        footerSummary.setTextColor(COLOR_DIM);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = dp(16);
        bar.addView(footerSummary, tlp);

        applyBtn = new Button(this);
        applyBtn.setText("Apply (restart apps)");
        applyBtn.setTextColor(COLOR_TEXT);
        applyBtn.setAllCaps(false);
        applyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        applyBtn.setTypeface(Typeface.DEFAULT_BOLD);
        applyBtn.setBackground(rounded(COLOR_KILL, 8));
        applyBtn.setPadding(dp(24), dp(12), dp(24), dp(12));
        applyBtn.setOnClickListener(v -> killWithRoot());
        bar.addView(applyBtn, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    // ── Overview page ─────────────────────────────────────────────────────────────────────

    private void buildOverviewPage(LinearLayout page) {
        // shown once the shape check finds something it can't patch
        warnCard = newCard();
        warnCard.setBackground(rounded(COLOR_WARN_BG, 14));
        warnText = new TextView(this);
        warnText.setTextColor(COLOR_WARN_TX);
        warnText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        warnText.setLineSpacing(0, 1.2f);
        warnCard.addView(warnText);
        warnCard.setVisibility(View.GONE);
        addCard(page, warnCard);

        LinearLayout patches = card(page);
        cardHeader(patches, "SETTINGS APP PATCHES");
        navChip = featureRow(patches, "Navigation list", "The side menu the other patches change.");
        divider(patches);
        homeChip = featureRow(patches, "Home page", "Shows the hidden Home section.");
        divider(patches);
        metaAiChip = featureRow(patches, "Meta AI hide", "Hides the Meta AI section while its toggle is off.");
        divider(patches);
        travelChip = featureRow(patches, "Travel Mode", "Shows the hidden Travel Mode section.");
        hint(patches, "The module finds what it patches by its shape in the installed Settings app, "
                + "so there's no list of supported version numbers.");

        LinearLayout device = card(page);
        sectionLabel(device, "DEVICE");
        row(device, "Build incremental", Build.VERSION.INCREMENTAL);
        row(device, "Android API", String.valueOf(Build.VERSION.SDK_INT));
    }

    /** A patch line: name and what it does on the left, a status pill on the right */
    private TextView featureRow(LinearLayout parent, String title, String desc) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(8));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(COLOR_TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.addView(t);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(COLOR_DIM);
        d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        d.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(2);
        text.addView(d, dlp);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        textLp.rightMargin = dp(12);
        row.addView(text, textLp);

        TextView chip = chip("Checking…", COLOR_DIM);
        row.addView(chip, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return chip;
    }

    /** Section label on the left, the overall Settings status pill on the right */
    private void cardHeader(LinearLayout card, String label) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(COLOR_LABEL);
        l.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        l.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(l, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView overall = chip("Checking…", COLOR_DIM);
        overallChips.add(overall);
        head.addView(overall, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams headLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headLp.bottomMargin = dp(6);
        card.addView(head, headLp);
    }

    // ── Apps page ─────────────────────────────────────────────────────────────────────────

    private void buildAppsPage(LinearLayout page) {
        LinearLayout settings = card(page);
        cardHeader(settings, "SETTINGS APP");
        versionRows(settings, SETTINGS_PKG, settingsPi);

        LinearLayout vrshell = card(page);
        sectionLabel(vrshell, "VR SHELL");
        versionRows(vrshell, VRSHELL_PKG, vrshellPi);

        LinearLayout note = card(page);
        sectionLabel(note, "APPLYING");
        hint(note, "Apply force-stops Settings and VR Shell so they start again with the patches loaded. "
                + "Restarting VR Shell briefly reloads the home environment.");
    }

    private void versionRows(LinearLayout card, String pkg, PackageInfo pi) {
        if (pi == null) {
            hint(card, "Not installed");
            return;
        }
        row(card, "Package", pkg);
        row(card, "Version code", String.valueOf(pi.versionCode));
        row(card, "Version name", pi.versionName != null ? pi.versionName : "—");
    }

    // ── Support status ────────────────────────────────────────────────────────────────────

    /** "Supported" means the shape search can find ALL its targets in the installed Settings APK */
    private void checkSettings(final PackageInfo pi) {
        new Thread(() -> {
            ShapeCheck.Result tmp = null;
            try {
                tmp = ShapeCheck.run(getPackageManager().getApplicationInfo(SETTINGS_PKG, 0));
            } catch (Throwable ignored) { }
            final ShapeCheck.Result r = tmp;
            final boolean v81 = pi.versionCode == MainHook.V81_VERSION_CODE;
            runOnUiThread(() -> showSettingsStatus(r, v81, true));
        }, "SettingsPatcher-check").start();
    }

    private void showSettingsStatus(ShapeCheck.Result r, boolean v81, boolean installed) {
        if (isFinishing() || isDestroyed()) return;

        // 0 = unsupported, 1 = partly supported, 2 = fully supported
        int level;
        if (!installed) {
            for (TextView c : new TextView[]{navChip, homeChip, metaAiChip, travelChip}) setChip(c, "Not installed", COLOR_DIM);
            for (TextView c : overallChips) setChip(c, "Not installed", COLOR_DIM);
            footerSummary.setText("The Settings app isn't installed");
            footerSummary.setTextColor(COLOR_WARN_TX);
            return;
        }
        if (r == null) {
            for (TextView c : new TextView[]{navChip, homeChip, metaAiChip, travelChip}) setChip(c, "Unknown", COLOR_WARN_TX);
            level = 0;
        } else {
            boolean navOk = v81 || r.navOk();
            boolean homeFine = v81 || !r.hasHome || r.homeOk();       // no Home page in the build is fine
            boolean metaAiFine = v81 || r.metaAiOk();

            // v81 is not obfuscated; it has its own readable-name hooks, so the shape rules don't apply
            okChip(navChip, navOk, v81 ? "Readable names" : "Found");
            if (v81 || !r.hasHome) setChip(homeChip, "Not in this version", COLOR_DIM);
            else okChip(homeChip, r.homeOk(), "Found");
            okChip(metaAiChip, metaAiFine, "Found");
            okChip(travelChip, r.travelOk, "Found");

            if (!navOk) level = 0;
            else if (homeFine && metaAiFine && r.travelOk) level = 2;
            else level = 1;
        }

        String overall = level == 2 ? "Supported" : level == 1 ? "Partially supported" : "Unsupported";
        int color = level == 2 ? COLOR_SUCCESS : level == 1 ? COLOR_WARN_TX : COLOR_ERROR;
        for (TextView c : overallChips) setChip(c, overall, color);

        if (level < 2) {
            warnText.setText(r == null
                    ? "Couldn't read the Settings APK to check it. Contact Lumince for support."
                    : level == 1
                    ? "Some features can't be patched on this Settings version. Contact Lumince for support."
                    : "This Settings version changed in a way the module can't follow yet. "
                            + "Contact Lumince for support.");
            warnCard.setVisibility(View.VISIBLE);
        }
        footerSummary.setText(level == 2 ? "Settings app supported"
                : level == 1 ? "Settings app partially supported" : "Settings app unsupported");
        footerSummary.setTextColor(level == 2 ? COLOR_DIM : COLOR_WARN_TX);
    }

    // ── Help page ─────────────────────────────────────────────────────────────────────────

    private void buildHelpPage(LinearLayout page) {
        LinearLayout setup = card(page);
        sectionLabel(setup, "SETUP");
        hint(setup, "1. Turn on Settings Patcher in Vector (LSPosed).\n"
                + "2. Scope it to Settings, VR Shell and System UX.\n"
                + "3. Press Apply here, and accept the root prompt.");

        LinearLayout logs = card(page);
        sectionLabel(logs, "LOGS");
        hint(logs, "If a patch doesn't show up, grab the module's log over adb:");
        logs.addView(codeBlock("adb logcat -s SettingsPatcher:* AndroidRuntime:E"), codeLp());
        hint(logs, "For a version that shows Partially supported or Unsupported, also send what the "
                + "shape search found:");
        TextView cmd = codeBlock("adb logcat -d -s SettingsPatcher:I | findstr \"STRUCT-\"");
        logs.addView(cmd, codeLp());

        LinearLayout support = card(page);
        sectionLabel(support, "SUPPORT");
        hint(support, "On a partly supported or unsupported version? Contact Lumince with the version name "
                + "of Settings from the Apps page, plus the logs above.");
    }

    // ── Root / kill ───────────────────────────────────────────────────────────────────────

    /** Asked on open so the root prompt shows now, not on the first Apply */
    private void requestRoot() {
        new Thread(() -> {
            try {
                Process su = Runtime.getRuntime().exec(new String[]{"su", "-c", "echo ok"});
                su.waitFor();
            } catch (Exception ignored) {}
        }, "SettingsPatcher-root").start();
    }

    /** Restarts Settings and VR Shell together with one root command */
    private void killWithRoot() {
        applyBtn.setEnabled(false);
        applyBtn.setText("Restarting…");
        new Thread(() -> {
            int exit;
            try {
                Process su = Runtime.getRuntime().exec(new String[]{"su", "-c", KILL_COMMAND});
                exit = su.waitFor();
            } catch (Exception e) {
                exit = -1;
            }
            final int code = exit;
            runOnUiThread(() -> {
                applyBtn.setEnabled(true);
                applyBtn.setText("Apply (restart apps)");
                snack(code == 0 ? "Applied: Settings and VR Shell restarted"
                        : "Restart failed (exit " + code + "). Is root granted?", code != 0);
            });
        }, "SettingsPatcher-kill").start();
    }

    private PackageInfo packageInfo(String pkg) {
        try {
            return getPackageManager().getPackageInfo(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // ── Snackbar ──────────────────────────────────────────────────────────────────────────

    /** A short message bar above the Apply bar; a new one replaces the one showing */
    private void snack(String msg, boolean longer) {
        if (snackHost == null) return;
        if (snackView != null) {
            snackView.animate().cancel();
            snackHost.removeView(snackView);
        }
        snackHost.removeCallbacks(snackHide);

        TextView t = new TextView(this);
        t.setText(msg);
        t.setTextColor(COLOR_TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setMaxWidth(dp(520));
        t.setPadding(dp(16), dp(12), dp(16), dp(12));
        t.setBackground(rounded(Color.parseColor("#33334F"), 8));
        t.setElevation(dp(6));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        lp.bottomMargin = (footer != null && footer.getHeight() > 0 ? footer.getHeight() : dp(72)) + dp(8);
        snackHost.addView(t, lp);
        t.setAlpha(0f);
        t.setTranslationY(dp(16));
        t.animate().alpha(1f).translationY(0f).setDuration(180).start();
        snackView = t;
        snackHost.postDelayed(snackHide, longer ? 4000 : 2500);
    }

    private void hideSnack() {
        final View v = snackView;
        if (v == null || snackHost == null) return;
        snackView = null;
        v.animate().alpha(0f).translationY(dp(16)).setDuration(150)
                .withEndAction(() -> snackHost.removeView(v)).start();
    }

    // ── View helpers ──────────────────────────────────────────────────────────────────────

    /** A small colored pill */
    private TextView chip(String text, int color) {
        TextView chip = new TextView(this);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setPadding(dp(10), dp(4), dp(10), dp(4));
        setChip(chip, text, color);
        return chip;
    }

    private void setChip(TextView chip, String text, int color) {
        chip.setText(text);
        chip.setTextColor(color);
        chip.setBackground(rounded(Color.argb(0x33, Color.red(color), Color.green(color), Color.blue(color)), 12));
    }

    private void okChip(TextView chip, boolean ok, String okText) {
        if (ok) setChip(chip, okText, COLOR_SUCCESS);
        else setChip(chip, "Not found", COLOR_ERROR);
    }

    private TextView codeBlock(String text) {
        TextView cmd = new TextView(this);
        cmd.setText(text);
        cmd.setTextColor(COLOR_TEXT);
        cmd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        cmd.setTypeface(Typeface.MONOSPACE);
        cmd.setTextIsSelectable(true);
        cmd.setPadding(dp(12), dp(10), dp(12), dp(10));
        cmd.setBackground(rounded(Color.parseColor("#22FFFFFF"), 8));
        return cmd;
    }

    private LinearLayout.LayoutParams codeLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(4);
        return lp;
    }

    /** A card that is not yet added to a parent */
    private LinearLayout newCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        card.setPadding(p, p, p, p);
        card.setBackground(rounded(COLOR_CARD, 14));
        return card;
    }

    private void addCard(LinearLayout parent, LinearLayout card) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        parent.addView(card, lp);
    }

    /** A full-width card added to {@code parent} */
    private LinearLayout card(LinearLayout parent) {
        LinearLayout card = newCard();
        addCard(parent, card);
        return card;
    }

    private void sectionLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_LABEL);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(6));
        parent.addView(tv, lp);
    }

    private void hint(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_DIM);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        parent.addView(tv, lp);
    }

    private void divider(LinearLayout parent) {
        View line = new View(this);
        line.setBackgroundColor(COLOR_LINE);
        parent.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
    }

    private void row(LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(4), 0, dp(4));

        TextView labelTv = new TextView(this);
        labelTv.setText(label);
        labelTv.setTextColor(COLOR_DIM);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        row.addView(labelTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueTv = new TextView(this);
        valueTv.setText(value);
        valueTv.setTextColor(COLOR_TEXT);
        valueTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        valueTv.setTextIsSelectable(true);
        row.addView(valueTv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private Button flatButton(String text, int color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(COLOR_TEXT);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setBackground(rounded(color, 8));
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        return b;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private int dp(int dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                getResources().getDisplayMetrics()));
    }
}
