package com.aebas.harness;

import android.Manifest;
import android.app.Activity;
import android.app.AppOpsManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telephony.CellInfo;
import android.telephony.TelephonyManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class MainActivity extends Activity {

    private static final String[] SECTIONS = {
        "BUILD", "SETTINGS", "LOCATION", "PACKAGES", "MAPS", "SELINUX", "NATIVE"
    };

    private static final int COLOR_BG = Color.parseColor("#F3F4F6");
    private static final int COLOR_SURFACE = Color.WHITE;
    private static final int COLOR_DIVIDER = Color.parseColor("#E5E7EB");
    private static final int COLOR_TEXT = Color.parseColor("#111827");
    private static final int COLOR_MUTED = Color.parseColor("#4B5563");
    private static final int COLOR_HEADER_BG = Color.parseColor("#E5E7EB");
    private static final int COLOR_HEADER_TEXT = Color.parseColor("#1F2937");
    private static final int COLOR_BAR_BG = Color.parseColor("#111827");
    private static final int COLOR_BTN_BG = Color.parseColor("#1F2937");
    private static final int COLOR_BTN_PRIMARY = Color.parseColor("#2563EB");

    private static final int COLOR_PASS_BG = Color.parseColor("#DCFCE7");
    private static final int COLOR_PASS_TEXT = Color.parseColor("#166534");
    private static final int COLOR_FAIL_BG = Color.parseColor("#FEE2E2");
    private static final int COLOR_FAIL_TEXT = Color.parseColor("#991B1B");
    private static final int COLOR_INFO_BG = Color.parseColor("#DBEAFE");
    private static final int COLOR_INFO_TEXT = Color.parseColor("#1E40AF");

    private enum Status { PASS, FAIL, INFO }

    private static final class Row {
        final Status status;
        final String key;
        final String value;

        Row(Status status, String key, String value) {
            this.status = status;
            this.key = key;
            this.value = value == null ? "" : value;
        }
    }

    private final Map<String, List<Row>> sectionRows = new LinkedHashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService bgExec = Executors.newSingleThreadExecutor();
    private Runnable nativePollRunnable;
    private LinearLayout listContainer;
    private final List<Button> actionButtons = new ArrayList<>();
    private volatile boolean runningJava = false;

    private final String[] FAKE_GPS = {
        "com.gsmartstudio.fakegps","com.imyfone.anytoandroid","com.locachange.locachange",
        "com.ltp.pro.fakelocation","com.anyto.fakegps","com.lexa.fakegps",
        "com.tenorshare.ianygo.fakegps","com.gps.emulator","com.theappninjas.fakegpsjoystick",
        "com.blogspot.newapphorizons.fakegps","com.fakegps.joy","com.luckydog.mocpogoapp",
        "ru.gavrikov.mocklocations","com.xdoapp.virtualphonenavigation","org.hola.gpsspoofer",
        "com.fakegps.location","com.rosteam.gpsemulator","com.incorporateapps.fakegps.fre",
        "com.chelpus.lackypatch","com.hope.fakegps"
    };

    private final String[] ROOT_MODS = {
        "me.yuki.folk","bin.mt.termex","bin.mt.plus.canary","org.lsposed.manager",
        "com.topjohnwu.magisk","io.github.vvb2060.magisk","me.weishu.kernelsu",
        "me.bmax.apatch","com.tsng.hidemyapplist","org.lsposed.lspatch",
        "de.robv.android.xposed.installer","com.termux","io.github.muntashirakon.AppManager"
    };

    private final String[] MAP_TOKENS = {
        "magisk","zygisk","lsposed","lspatch","xposed","riru","kernelsu","frida",
        "substrate","kpatch","kptools","apd","libkpatch","libkptools","yukizygisk","gum-js-loop"
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ensurePermissions();
        initSections();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(12), dp(12), dp(12), dp(16));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(listContainer);
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom bar: horizontal LinearLayout with 6 equal-weight buttons
        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setBackgroundColor(COLOR_BAR_BG);
        bottomBar.setPadding(dp(4), dp(6), dp(4), dp(6));

        Button bJava = makeBottomButton("Java", false);
        Button bSnap = makeBottomButton("Snap", false);
        Button bMeta = makeBottomButton("Meta", false);
        Button bAes  = makeBottomButton("AES", false);
        Button bAll  = makeBottomButton("All", true);
        Button bExp  = makeBottomButton("Export", false);

        for (Button btn : new Button[]{bJava, bSnap, bMeta, bAes, bAll, bExp}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            blp.setMargins(dp(2), 0, dp(2), 0);
            bottomBar.addView(btn, blp);
            actionButtons.add(btn);
        }
        root.addView(bottomBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        renderList();

        bJava.setOnClickListener(v -> runJavaChecksAsync(null));
        bSnap.setOnClickListener(v -> launchNative("snapshot"));
        bMeta.setOnClickListener(v -> launchNative("metadata"));
        bAes.setOnClickListener(v -> launchNative("aescrypt"));
        bAll.setOnClickListener(v -> runJavaChecksAsync(() -> launchNative("all")));
        bExp.setOnClickListener(v -> exportReport());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (nativePollRunnable != null) {
            mainHandler.removeCallbacks(nativePollRunnable);
        }
        bgExec.shutdownNow();
    }

    private void initSections() {
        sectionRows.clear();
        for (String s : SECTIONS) {
            List<Row> rows = new ArrayList<>();
            if ("NATIVE".equals(s)) {
                rows.add(new Row(Status.INFO, "status", "not run (tap Snap, Meta, AES, or All)"));
            } else {
                rows.add(new Row(Status.INFO, "status", "not run (tap Java or All)"));
            }
            sectionRows.put(s, rows);
        }
    }

    private Button makeBottomButton(String label, boolean primary) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        btn.setPadding(dp(2), dp(10), dp(2), dp(10));
        btn.setMinWidth(0);
        btn.setMinimumWidth(0);
        btn.setMinHeight(0);
        btn.setMinimumHeight(dp(40));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? COLOR_BTN_PRIMARY : COLOR_BTN_BG);
        bg.setCornerRadius(dp(6));
        btn.setBackground(bg);
        return btn;
    }

    private void setChecksEnabled(boolean enabled) {
        for (int i = 0; i < actionButtons.size() - 1; i++) {
            Button btn = actionButtons.get(i);
            btn.setEnabled(enabled);
            btn.setAlpha(enabled ? 1f : 0.6f);
        }
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private void renderList() {
        listContainer.removeAllViews();

        for (String section : SECTIONS) {
            TextView header = new TextView(this);
            header.setText(section);
            header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            header.setTypeface(Typeface.DEFAULT_BOLD);
            header.setTextColor(COLOR_HEADER_TEXT);
            header.setLetterSpacing(0.08f);
            header.setBackgroundColor(COLOR_HEADER_BG);
            header.setPadding(dp(10), dp(6), dp(10), dp(6));

            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = listContainer.getChildCount() == 0 ? 0 : dp(10);
            listContainer.addView(header, hlp);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(COLOR_SURFACE);
            cardBg.setStroke(dp(1), COLOR_DIVIDER);
            card.setBackground(cardBg);

            List<Row> rows = sectionRows.get(section);
            if (rows != null) {
                for (int i = 0; i < rows.size(); i++) {
                    if (i > 0) {
                        View divider = new View(this);
                        divider.setBackgroundColor(COLOR_DIVIDER);
                        card.addView(divider, new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
                    }
                    card.addView(buildRowView(rows.get(i)));
                }
            }

            listContainer.addView(card, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    private View buildRowView(Row row) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.TOP);
        line.setPadding(dp(8), dp(7), dp(8), dp(7));

        TextView badge = new TextView(this);
        badge.setText(row.status.name());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        badge.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(5), dp(2), dp(5), dp(2));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(4));
        switch (row.status) {
            case PASS:
                badgeBg.setColor(COLOR_PASS_BG);
                badge.setTextColor(COLOR_PASS_TEXT);
                break;
            case FAIL:
                badgeBg.setColor(COLOR_FAIL_BG);
                badge.setTextColor(COLOR_FAIL_TEXT);
                break;
            default:
                badgeBg.setColor(COLOR_INFO_BG);
                badge.setTextColor(COLOR_INFO_TEXT);
                break;
        }
        badge.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                dp(40), LinearLayout.LayoutParams.WRAP_CONTENT);
        badgeLp.rightMargin = dp(8);
        line.addView(badge, badgeLp);

        TextView content = new TextView(this);
        content.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        content.setTypeface(Typeface.MONOSPACE);
        content.setTextColor(COLOR_TEXT);
        content.setTextIsSelectable(true);
        if (row.key == null || row.key.isEmpty()) {
            content.setText(row.value);
        } else {
            content.setText(row.key + ": " + row.value);
        }
        line.addView(content, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        return line;
    }

    private void addRow(Map<String, List<Row>> target, String section, Status status, String key, String value) {
        List<Row> rows = target.get(section);
        if (rows != null) {
            rows.add(new Row(status, key, value));
        }
    }

    private void ensurePermissions() {
        List<String> req = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            req.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            req.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
            req.add(Manifest.permission.READ_PHONE_STATE);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.NEARBY_WIFI_DEVICES") != PackageManager.PERMISSION_GRANTED)
            req.add("android.permission.NEARBY_WIFI_DEVICES");
        if (!req.isEmpty()) requestPermissions(req.toArray(new String[0]), 7);
    }

    private void runJavaChecksAsync(Runnable after) {
        if (runningJava) return;
        runningJava = true;
        setChecksEnabled(false);

        for (String s : SECTIONS) {
            if (!"NATIVE".equals(s)) {
                List<Row> rows = sectionRows.get(s);
                if (rows != null) {
                    rows.clear();
                    rows.add(new Row(Status.INFO, "status", "running..."));
                }
            }
        }
        renderList();

        bgExec.execute(() -> {
            Map<String, List<Row>> results = new LinkedHashMap<>();
            for (String s : SECTIONS) {
                if (!"NATIVE".equals(s)) {
                    results.put(s, new ArrayList<>());
                }
            }
            try {
                collectJavaChecks(results);
            } catch (Throwable t) {
                addRow(results, "BUILD", Status.FAIL, "JAVA_ERR", String.valueOf(t));
            }
            mainHandler.post(() -> {
                for (Map.Entry<String, List<Row>> e : results.entrySet()) {
                    sectionRows.put(e.getKey(), e.getValue());
                }
                runningJava = false;
                setChecksEnabled(true);
                renderList();
                if (after != null) after.run();
            });
        });
    }

    private void launchNative(String mode) {
        if (nativePollRunnable != null) {
            mainHandler.removeCallbacks(nativePollRunnable);
        }
        List<Row> nativeRows = new ArrayList<>();
        nativeRows.add(new Row(Status.INFO, "mode", mode + " (starting service...)"));
        sectionRows.put("NATIVE", nativeRows);
        renderList();

        try {
            Intent i = new Intent(this, NativeService.class);
            i.putExtra("mode", mode);
            startService(i);
        } catch (Throwable t) {
            nativeRows.clear();
            nativeRows.add(new Row(Status.FAIL, "start_err", "mode=" + mode + " " + t));
            renderList();
            return;
        }

        final int[] attempts = {0};
        final String m = mode;
        nativePollRunnable = new Runnable() {
            @Override
            public void run() {
                File dir = getExternalFilesDir(null);
                File f = dir == null ? null : new File(dir, "native_out_" + m + ".txt");
                List<Row> parsed = new ArrayList<>();
                boolean done = false;
                if (f != null && f.exists() && f.length() > 0) {
                    try (FileInputStream fis = new FileInputStream(f)) {
                        byte[] buf = new byte[(int) f.length()];
                        int rd = fis.read(buf);
                        if (rd > 0) {
                            String txt = new String(buf, 0, rd, StandardCharsets.UTF_8);
                            done = txt.contains("NATIVE SERVICE DONE");
                            parseNativeOutput(txt, parsed);
                        }
                    } catch (Throwable ignored) {}
                }
                if (parsed.isEmpty()) {
                    parsed.add(new Row(Status.INFO, "mode", m + " (waiting... " + attempts[0] + ")"));
                }
                attempts[0]++;
                if (done) {
                    parsed.add(new Row(Status.INFO, "poll", "done (mode=" + m + ")"));
                    sectionRows.put("NATIVE", parsed);
                    renderList();
                    nativePollRunnable = null;
                } else if (attempts[0] < 40) {
                    sectionRows.put("NATIVE", parsed);
                    renderList();
                    mainHandler.postDelayed(this, 500);
                } else {
                    parsed.add(new Row(Status.INFO, "poll", "timeout (mode=" + m + ")"));
                    sectionRows.put("NATIVE", parsed);
                    renderList();
                    nativePollRunnable = null;
                }
            }
        };
        mainHandler.postDelayed(nativePollRunnable, 300);
    }

    private void parseNativeOutput(String txt, List<Row> out) {
        String[] lines = txt.split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Status st = Status.INFO;
            if (line.contains("ERR=") || line.contains("Exception") || line.contains("Error")) {
                st = Status.FAIL;
            }
            int eq = line.indexOf('=');
            if (!line.startsWith("===") && !line.startsWith("---") && eq > 0 && eq < 32) {
                out.add(new Row(st, line.substring(0, eq), line.substring(eq + 1)));
            } else {
                out.add(new Row(st, "", line));
            }
        }
    }

    private String appOpModeName(int mode) {
        switch (mode) {
            case AppOpsManager.MODE_ALLOWED: return "allowed";
            case AppOpsManager.MODE_IGNORED: return "ignored";
            case AppOpsManager.MODE_ERRORED: return "errored";
            case AppOpsManager.MODE_DEFAULT: return "default";
            case AppOpsManager.MODE_FOREGROUND: return "foreground";
            default: return "unknown(" + mode + ")";
        }
    }

    private String prop(String k) {
        String v = null;
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            v = String.valueOf(c.getMethod("get", String.class).invoke(null, k));
        } catch (Throwable ignored) {}
        if (v == null || v.startsWith("ERR")) {
            try {
                java.lang.Process p = Runtime.getRuntime().exec(new String[]{"getprop", k});
                BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                v = br.readLine();
                br.close();
                p.waitFor();
            } catch (Throwable t) { v = "ERR"; }
        }
        return v == null ? "" : v;
    }

    private Status evalPropStatus(String key, String val) {
        if (val == null || val.isEmpty() || "ERR".equals(val)) return Status.INFO;
        switch (key) {
            case "ro.boot.verifiedbootstate": return "green".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.boot.flash.locked": return "1".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.boot.vbmeta.device_state": return "locked".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.boot.veritymode": return "enforcing".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.debuggable": return "0".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.secure": return "1".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.adb.secure": return "1".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.crypto.state": return "encrypted".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.allow.mock.location": return "0".equals(val) ? Status.PASS : Status.FAIL;
            case "ro.kernel.qemu": return "0".equals(val) ? Status.PASS : Status.FAIL;
            default: return Status.INFO;
        }
    }

    private void collectJavaChecks(Map<String, List<Row>> res) {
        // BUILD
        addRow(res, "BUILD", Status.INFO, "FINGERPRINT", Build.FINGERPRINT);
        addRow(res, "BUILD", Status.INFO, "DEVICE",
                Build.MANUFACTURER + " / " + Build.MODEL + " / " + Build.BRAND);
        boolean testKeys = Build.TAGS != null && Build.TAGS.contains("test-keys");
        addRow(res, "BUILD", testKeys ? Status.FAIL : Status.PASS, "TAGS",
                Build.TAGS == null ? "null" : Build.TAGS);
        addRow(res, "BUILD", Status.INFO, "SECURITY_PATCH", Build.VERSION.SECURITY_PATCH);
        for (String k : new String[]{
            "ro.boot.verifiedbootstate","ro.boot.flash.locked","ro.boot.vbmeta.device_state",
            "ro.boot.veritymode","ro.debuggable","ro.secure","ro.adb.secure","ro.crypto.state",
            "ro.boot.vbmeta.digest","ro.boot.avb_version","ro.allow.mock.location",
            "persist.sys.usb.config","sys.usb.state","ro.kernel.qemu","ro.hardware"
        }) {
            String val = prop(k);
            addRow(res, "BUILD", evalPropStatus(k, val), k, val.isEmpty() ? "(empty)" : val);
        }

        // SETTINGS
        try {
            int adb = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0);
            addRow(res, "SETTINGS", adb == 0 ? Status.PASS : Status.FAIL, "adb_enabled", String.valueOf(adb));
            int dev = Settings.Global.getInt(getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0);
            addRow(res, "SETTINGS", dev == 0 ? Status.PASS : Status.FAIL, "development_settings_enabled", String.valueOf(dev));
            @SuppressWarnings("deprecation")
            int allowMock = Settings.Secure.getInt(getContentResolver(), Settings.Secure.ALLOW_MOCK_LOCATION, 0);
            addRow(res, "SETTINGS", allowMock == 0 ? Status.PASS : Status.FAIL, "allow_mock_location", String.valueOf(allowMock));
            String mockPkg = Settings.Secure.getString(getContentResolver(), "mock_location");
            boolean hasMockPkg = mockPkg != null && !mockPkg.isEmpty();
            addRow(res, "SETTINGS", hasMockPkg ? Status.FAIL : Status.PASS, "mock_location_pkg", hasMockPkg ? mockPkg : "null");
        } catch (Throwable t) {
            addRow(res, "SETTINGS", Status.INFO, "settings_err", String.valueOf(t));
        }
        try {
            AppOpsManager ao = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            int m = ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), getPackageName());
            String name = appOpModeName(m);
            addRow(res, "SETTINGS", "allowed".equals(name) ? Status.FAIL : Status.PASS, "mock_appop", name);
        } catch (Throwable t) {
            addRow(res, "SETTINGS", Status.INFO, "mock_appop_err", String.valueOf(t));
        }

        // LOCATION
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            addRow(res, "LOCATION", Status.INFO, "providers", String.valueOf(lm.getAllProviders()));
            for (String prov : lm.getAllProviders()) {
                try {
                    Location loc = lm.getLastKnownLocation(prov);
                    if (loc == null) {
                        addRow(res, "LOCATION", Status.INFO, "last:" + prov, "null");
                        continue;
                    }
                    boolean mock = isMockLocation(loc);
                    String val = "lat=" + loc.getLatitude()
                            + " lon=" + loc.getLongitude()
                            + " acc=" + loc.getAccuracy()
                            + " isMock=" + mock
                            + " ageMs=" + (System.currentTimeMillis() - loc.getElapsedRealtimeNanos() / 1000000L)
                            + " extras=" + (loc.getExtras() == null ? "null" : loc.getExtras().keySet());
                    addRow(res, "LOCATION", mock ? Status.FAIL : Status.PASS, "last:" + prov, val);
                } catch (Throwable t) {
                    addRow(res, "LOCATION", Status.INFO, "last:" + prov, "ERR=" + t);
                }
            }
        } catch (Throwable t) {
            addRow(res, "LOCATION", Status.INFO, "location_err", String.valueOf(t));
        }

        // Run framework live fix and fused live fix in parallel so total wait stays ~2s
        ExecutorService locPool = Executors.newFixedThreadPool(2);
        try {
            Future<Row> liveFuture = locPool.submit(this::fetchFrameworkLiveLocation);
            Future<Row> fusedFuture = locPool.submit(this::fetchFusedLocation);
            Row liveRow = liveFuture.get();
            Row fusedRow = fusedFuture.get();
            addRow(res, "LOCATION", liveRow.status, liveRow.key, liveRow.value);
            addRow(res, "LOCATION", fusedRow.status, fusedRow.key, fusedRow.value);
        } catch (Throwable t) {
            addRow(res, "LOCATION", Status.INFO, "live_err", String.valueOf(t));
        } finally {
            locPool.shutdownNow();
        }

        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            List<ScanResult> scanResults = wm.getScanResults();
            addRow(res, "LOCATION", Status.INFO, "wifi_scan_count",
                    String.valueOf(scanResults == null ? -1 : scanResults.size()));
            if (scanResults != null) {
                for (int i = 0; i < Math.min(5, scanResults.size()); i++) {
                    ScanResult sr = scanResults.get(i);
                    addRow(res, "LOCATION", Status.INFO, "wifi[" + i + "]",
                            "ssid=" + sr.SSID + " bssid=" + sr.BSSID + " rssi=" + sr.level);
                }
            }
        } catch (Throwable t) {
            addRow(res, "LOCATION", Status.INFO, "wifi_scan_err", String.valueOf(t));
        }

        try {
            TelephonyManager tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            List<CellInfo> cells = tm.getAllCellInfo();
            addRow(res, "LOCATION", Status.INFO, "cell_info_count",
                    String.valueOf(cells == null ? -1 : cells.size()));
            if (cells != null && !cells.isEmpty()) {
                addRow(res, "LOCATION", Status.INFO, "cell[0]", cells.get(0).toString());
            }
            @SuppressWarnings("deprecation")
            Object cellLoc = tm.getCellLocation();
            addRow(res, "LOCATION", Status.INFO, "cell_location", String.valueOf(cellLoc));
        } catch (Throwable t) {
            addRow(res, "LOCATION", Status.INFO, "cell_err", String.valueOf(t));
        }

        // PACKAGES
        int fakeCount = 0;
        for (String pkg : FAKE_GPS) {
            try {
                getPackageManager().getPackageInfo(pkg, 0);
                addRow(res, "PACKAGES", Status.FAIL, "FAKE_GPS", pkg);
                fakeCount++;
            } catch (Throwable ignored) {}
        }
        if (fakeCount == 0) {
            addRow(res, "PACKAGES", Status.PASS, "FAKE_GPS", "none (" + FAKE_GPS.length + " checked)");
        }

        int rootCount = 0;
        for (String pkg : ROOT_MODS) {
            try {
                getPackageManager().getPackageInfo(pkg, 0);
                addRow(res, "PACKAGES", Status.FAIL, "ROOT_MOD", pkg);
                rootCount++;
            } catch (Throwable ignored) {}
        }
        if (rootCount == 0) {
            addRow(res, "PACKAGES", Status.PASS, "ROOT_MOD", "none (" + ROOT_MODS.length + " checked)");
        }

        try {
            String installer = getPackageManager().getInstallSourceInfo(getPackageName()).getInstallingPackageName();
            addRow(res, "PACKAGES", Status.INFO, "installer_self", installer == null ? "null" : installer);
        } catch (Throwable t) {
            addRow(res, "PACKAGES", Status.INFO, "installer_err", String.valueOf(t));
        }

        // MAPS
        try {
            String maps = readFile("/proc/self/maps").toLowerCase(Locale.ROOT);
            int hits = 0;
            for (String tok : MAP_TOKENS) {
                if (maps.contains(tok.toLowerCase(Locale.ROOT))) {
                    addRow(res, "MAPS", Status.FAIL, "HIT", tok);
                    hits++;
                }
            }
            if (hits == 0) {
                addRow(res, "MAPS", Status.PASS, "/proc/self/maps", "clean (" + MAP_TOKENS.length + " tokens checked)");
            }
        } catch (Throwable t) {
            addRow(res, "MAPS", Status.INFO, "maps_err", String.valueOf(t));
        }

        // SELINUX
        try {
            addRow(res, "SELINUX", Status.INFO, "attr/current", readFile("/proc/self/attr/current").trim());
        } catch (Throwable t) {
            addRow(res, "SELINUX", Status.INFO, "ctx_err", String.valueOf(t));
        }
    }

    private boolean isMockLocation(Location loc) {
        return Build.VERSION.SDK_INT >= 31 ? loc.isMock() : loc.isFromMockProvider();
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private Row fetchFrameworkLiveLocation() {
        if (!hasLocationPermission()) {
            return new Row(Status.INFO, "live", "location permission not granted");
        }
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            final Location[] latest = {null};
            final CountDownLatch latch = new CountDownLatch(1);
            final List<CancellationSignal> signals = new ArrayList<>();
            final ExecutorService exec = Executors.newFixedThreadPool(4);
            for (String prov : lm.getAllProviders()) {
                try {
                    CancellationSignal cs = new CancellationSignal();
                    signals.add(cs);
                    lm.getCurrentLocation(prov, cs, exec, loc -> {
                        if (loc != null) {
                            synchronized (latest) {
                                if (latest[0] == null || loc.getElapsedRealtimeNanos() > latest[0].getElapsedRealtimeNanos()) {
                                    latest[0] = loc;
                                }
                            }
                            latch.countDown();
                        }
                    });
                } catch (Throwable ignored) {}
            }
            try { latch.await(2000, TimeUnit.MILLISECONDS); } catch (Throwable ignored) {}
            for (CancellationSignal cs : signals) {
                try { cs.cancel(); } catch (Throwable ignored) {}
            }
            exec.shutdownNow();
            Location loc = latest[0];
            if (loc != null) {
                boolean mock = isMockLocation(loc);
                String val = "lat=" + loc.getLatitude()
                        + " lon=" + loc.getLongitude()
                        + " acc=" + loc.getAccuracy()
                        + " isMock=" + mock
                        + " provider=" + loc.getProvider()
                        + " extras=" + (loc.getExtras() == null ? "null" : loc.getExtras().keySet());
                return new Row(mock ? Status.FAIL : Status.PASS, "live", val);
            }
            return new Row(Status.INFO, "live", "no fix within 2s");
        } catch (Throwable t) {
            return new Row(Status.INFO, "live", "ERR=" + t);
        }
    }

    private Row fetchFusedLocation() {
        if (!hasLocationPermission()) {
            return new Row(Status.INFO, "fused", "location permission not granted");
        }
        CancellationTokenSource cts = new CancellationTokenSource();
        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(this);
            // play-services-location 21.0.1 takes GMS CancellationToken (via CancellationTokenSource)
            Task<Location> task = client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.getToken());
            Location loc = Tasks.await(task, 2000, TimeUnit.MILLISECONDS);
            if (loc != null) {
                boolean mock = isMockLocation(loc);
                String val = "lat=" + loc.getLatitude()
                        + " lon=" + loc.getLongitude()
                        + " acc=" + loc.getAccuracy()
                        + " isMock=" + mock
                        + " provider=" + loc.getProvider();
                return new Row(mock ? Status.FAIL : Status.PASS, "fused", val);
            }
            return new Row(Status.INFO, "fused", "null (no fix)");
        } catch (TimeoutException te) {
            cts.cancel();
            return new Row(Status.INFO, "fused", "no fix within 2s");
        } catch (Throwable t) {
            cts.cancel();
            return new Row(Status.INFO, "fused", "ERR=" + t);
        }
    }

    private String readFile(String p) throws Exception {
        StringBuilder b = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(p))) {
            String l;
            while ((l = r.readLine()) != null) b.append(l).append('\n');
        }
        return b.toString();
    }

    private String buildReportText() {
        StringBuilder out = new StringBuilder();
        for (String section : SECTIONS) {
            if (out.length() > 0) out.append('\n');
            out.append("=== ").append(section).append(" ===\n");
            List<Row> rows = sectionRows.get(section);
            if (rows != null) {
                for (Row r : rows) {
                    out.append('[').append(r.status.name()).append("] ");
                    if (r.key != null && !r.key.isEmpty()) {
                        out.append(r.key).append(": ");
                    }
                    out.append(r.value).append('\n');
                }
            }
        }
        return out.toString();
    }

    private void exportReport() {
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String name = "aebas_harness_report_" + ts + ".txt";
        String txt = buildReportText();
        String msg;
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, name);
            v.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IllegalStateException("MediaStore insert returned null");
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) throw new IllegalStateException("openOutputStream returned null");
                os.write(txt.getBytes(StandardCharsets.UTF_8));
            }
            msg = "EXPORTED: /sdcard/Download/" + name;
        } catch (Throwable t) {
            try {
                File f = new File(getExternalFilesDir(null), name);
                try (FileOutputStream fos = new FileOutputStream(f)) {
                    fos.write(txt.getBytes(StandardCharsets.UTF_8));
                }
                msg = "EXPORTED: " + f.getAbsolutePath();
            } catch (Throwable t2) {
                msg = "EXPORT ERR=" + t2;
            }
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }
}
