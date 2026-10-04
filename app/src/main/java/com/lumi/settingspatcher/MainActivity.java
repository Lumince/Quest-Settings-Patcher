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
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;


public class MainActivity extends Activity {

    private static final String SETTINGS_PKG = "com.oculus.panelapp.settings";
    private static final String VRSHELL_PKG  = "com.oculus.vrshell";
    private static final String KILL_COMMAND = "am force-stop " + SETTINGS_PKG + "; am force-stop " + VRSHELL_PKG;
    private static final int COLOR_BG       = Color.parseColor("#0F0F1A");
    private static final int COLOR_CARD     = Color.parseColor("#1A1A2E");
    private static final int COLOR_ACCENT   = Color.parseColor("#7B68EE");
    private static final int COLOR_SUCCESS  = Color.parseColor("#4CAF50");
    private static final int COLOR_ERROR    = Color.parseColor("#EF5350");
    private static final int COLOR_WARNING  = Color.parseColor("#FF9800");
    private static final int COLOR_TEXT     = Color.WHITE;
    private static final int COLOR_DIM      = Color.parseColor("#9090B0");
    private static final int COLOR_KILL     = Color.parseColor("#C62828");

    private LinearLayout settingsCard;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean wide = getResources().getConfiguration().screenWidthDp >= 560;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout left = column(columns, wide);
        LinearLayout right = wide ? column(columns, true) : left;
        root.addView(columns, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // ── Device info ─────────────────────────────────────────────────────────

        LinearLayout deviceCard = card(left);
        sectionLabel(deviceCard, "DEVICE INFO");
        row(deviceCard, "Build Incremental", Build.VERSION.INCREMENTAL);
        row(deviceCard, "Android API", String.valueOf(Build.VERSION.SDK_INT));

        // ── VrShell ─────────────────────────────────────────────────────────────

        LinearLayout vrshellCard = card(left);
        sectionLabel(vrshellCard, "VR SHELL");
        PackageInfo vrshell = packageInfo(VRSHELL_PKG);
        if (vrshell == null) {
            note(vrshellCard, "Not installed", COLOR_DIM);
        } else {
            row(vrshellCard, "Version Code", String.valueOf(vrshell.versionCode));
            row(vrshellCard, "Version Name", vrshell.versionName != null ? vrshell.versionName : "—");
        }

        // ── Settings app (status is filled in by the shape check) ────────────────

        settingsCard = card(right);
        sectionLabel(settingsCard, "SETTINGS APP");
        PackageInfo settings = packageInfo(SETTINGS_PKG);
        if (settings == null) {
            note(settingsCard, "Not installed", COLOR_DIM);
        } else {
            row(settingsCard, "Version Code", String.valueOf(settings.versionCode));
            row(settingsCard, "Version Name", settings.versionName != null ? settings.versionName : "—");
            note(settingsCard, "Checking…", COLOR_DIM);
            checkSettings(settings);
        }

        // ── One kill button ─────────────────────────────────────────────────────

        Button killBtn = new Button(this);
        killBtn.setText("Kill Processes");
        killBtn.setTextColor(COLOR_TEXT);
        killBtn.setAllCaps(false);
        killBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        killBtn.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable killBg = new GradientDrawable();
        killBg.setColor(COLOR_KILL);
        killBg.setCornerRadius(dp(12));
        killBtn.setBackground(killBg);
        killBtn.setOnClickListener(v -> killWithRoot());
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(60));
        btnLp.setMargins(0, dp(4), 0, 0);
        root.addView(killBtn, btnLp);

        TextView hint = new TextView(this);
        hint.setText("Restarts Settings and VrShell together");
        hint.setTextColor(COLOR_DIM);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hintLp.setMargins(0, dp(4), 0, 0);
        root.addView(hint, hintLp);

        setContentView(root);
        requestRoot();
    }

    /** One column of the body; in the wide layout the two columns share the width equally. */
    private LinearLayout column(LinearLayout parent, boolean wide) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = wide
                ? new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        if (wide && parent.getChildCount() > 0) lp.setMargins(dp(10), 0, 0, 0);
        parent.addView(col, lp);
        return col;
    }

    // ── Support status ───────────────────────────────────────────────────────

    /** "Supported" means the shape search can find ALL its targets in the installed Settings APK */
    private void checkSettings(final PackageInfo pi) {
        new Thread(() -> {
            final ShapeCheck.Result r;
            ShapeCheck.Result tmp = null;
            try {
                tmp = ShapeCheck.run(getPackageManager().getApplicationInfo(SETTINGS_PKG, 0));
            } catch (Throwable ignored) { }
            r = tmp;
            final boolean v81 = pi.versionCode == MainHook.V81_VERSION_CODE;
            runOnUiThread(() -> showSettingsStatus(r, v81));
        }).start();
    }

    private void showSettingsStatus(ShapeCheck.Result r, boolean v81) {
        settingsCard.removeViewAt(settingsCard.getChildCount() - 1);

        // 0 = unsupported, 1 = partly supported, 2 = fully supported
        int level;
        if (r == null) {
            note(settingsCard, "Couldn't read the Settings APK", COLOR_WARNING);
            level = 0;
        } else {
            boolean navOk = v81 || r.navOk();
            boolean homeFine = v81 || !r.hasHome || r.homeOk();       // no Home page in the build is fine
            boolean metaAiFine = v81 || r.metaAiOk();

            // v81 is not obfuscated; it has its own readable-name hooks, so the shape rules don't apply
            statusRow(settingsCard, "Navigation list", navOk, navOk ? (v81 ? "readable names" : null) : "not found");
            if (!v81 && !r.hasHome) {
                statusRow(settingsCard, "Home page", false, "not in this version");
            } else if (v81) {
                statusRow(settingsCard, "Home page", false, "not in this version");
            } else {
                statusRow(settingsCard, "Home page", r.homeOk(), r.homeOk() ? null : "not found");
            }
            statusRow(settingsCard, "Meta AI hide", metaAiFine, metaAiFine ? null : "not found");
            statusRow(settingsCard, "Travel Mode", r.travelOk, r.travelOk ? null : "not found");

            if (!navOk) level = 0;
            else if (homeFine && metaAiFine && r.travelOk) level = 2;
            else level = 1;
        }

        TextView statusTv = new TextView(this);
        statusTv.setText(level == 2 ? "✓  Supported" : level == 1 ? "!  Partially supported" : "✗  Unsupported");
        statusTv.setTextColor(level == 2 ? COLOR_SUCCESS : level == 1 ? COLOR_WARNING : COLOR_ERROR);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusTv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, 0);
        settingsCard.addView(statusTv, lp);

        if (level < 2) {
            TextView notice = new TextView(this);
            notice.setText(level == 1
                    ? "Some features can't be patched on this Settings version. Contact Lumince for support."
                    : "This Settings version changed in a way the module can't follow yet. "
                            + "Contact Lumince for support.");
            notice.setTextColor(COLOR_WARNING);
            notice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            LinearLayout.LayoutParams noticeLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            noticeLp.setMargins(0, dp(4), 0, 0);
            settingsCard.addView(notice, noticeLp);
        }
    }

    // ── Root ─────────────────────────────────────────────────────────────────

    private void requestRoot() {
        new Thread(() -> {
            try {
                Process su = Runtime.getRuntime().exec(new String[]{"su", "-c", "echo ok"});
                su.waitFor();
            } catch (Exception ignored) {}
        }).start();
    }

    private void killWithRoot() {
        new Thread(() -> {
            try {
                Process su = Runtime.getRuntime().exec(new String[]{"su", "-c", KILL_COMMAND});
                int exit = su.waitFor();
                runOnUiThread(() -> Toast.makeText(this,
                        exit == 0 ? "Killed Settings and VrShell" : "Kill failed (exit " + exit + ")",
                        Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Root error: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private PackageInfo packageInfo(String pkg) {
        try {
            return getPackageManager().getPackageInfo(pkg, 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // ── Views ────────────────────────────────────────────────────────────────

    private void note(LinearLayout parent, String text, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        parent.addView(tv);
    }

    private void statusRow(LinearLayout parent, String label, boolean ok, String detail) {
        boolean notApplicable = !ok && "not in this version".equals(detail);
        String value = (ok ? "✓" : notApplicable ? "–" : "✗") + (detail != null ? "  " + detail : "");
        row(parent, label, value);
        LinearLayout last = (LinearLayout) parent.getChildAt(parent.getChildCount() - 1);
        TextView v = (TextView) last.getChildAt(1);
        v.setTextColor(ok ? COLOR_SUCCESS : notApplicable ? COLOR_DIM : COLOR_ERROR);
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = dp(12);
        card.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(COLOR_CARD);
        bg.setCornerRadius(dp(12));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        parent.addView(card, lp);
        return card;
    }

    private void sectionLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COLOR_ACCENT);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(6));
        parent.addView(tv, lp);
    }

    private void row(LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView labelTv = new TextView(this);
        labelTv.setText(label);
        labelTv.setTextColor(COLOR_DIM);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        row.addView(labelTv, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView valueTv = new TextView(this);
        valueTv.setText(value);
        valueTv.setTextColor(COLOR_TEXT);
        valueTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        valueTv.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(valueTv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, 0, 0, dp(3));
        parent.addView(row, rowLp);
    }

    private int dp(int dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp,
                getResources().getDisplayMetrics()));
    }
}
