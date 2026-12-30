package com.aebas.harness;

import android.Manifest;
import android.app.Activity;
import android.app.AppOpsManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Process;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telephony.CellInfo;
import android.telephony.TelephonyManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {

    private TextView out;
    private final StringBuilder sb = new StringBuilder();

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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = 16;
        root.setPadding(p, p, p, p);

        Button bJava = new Button(this); bJava.setText("1. Java");
        Button bSnap = new Button(this); bSnap.setText("2. Snapshot");
        Button bMeta = new Button(this); bMeta.setText("3. Metadata");
        Button bAes  = new Button(this); bAes.setText("4. AES");
        Button bAll  = new Button(this); bAll.setText("5. All");
        Button bExp  = new Button(this); bExp.setText("6. Export");

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(bJava, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row1.addView(bSnap, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row1.addView(bMeta, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(bAes, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row2.addView(bAll, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row2.addView(bExp, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row2);

        out = new TextView(this);
        out.setTextSize(11f);
        out.setTypeface(android.graphics.Typeface.MONOSPACE);
        out.setTextIsSelectable(true);

        ScrollView sv = new ScrollView(this);
        sv.addView(out);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(sv, lp);

        setContentView(root);

        bJava.setOnClickListener(v -> {
            sb.setLength(0);
            try { runJavaChecks(); } catch (Throwable t) { L("JAVA_ERR: " + t); }
            out.setText(sb.toString());
        });

        bSnap.setOnClickListener(v -> launchNative("snapshot"));
        bMeta.setOnClickListener(v -> launchNative("metadata"));
        bAes.setOnClickListener(v -> launchNative("aescrypt"));

        bAll.setOnClickListener(v -> {
            sb.setLength(0);
            try { runJavaChecks(); } catch (Throwable t) { L("JAVA_ERR: " + t); }
            out.setText(sb.toString());
            launchNative("all");
        });

        bExp.setOnClickListener(v -> exportReport());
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

    private void launchNative(String mode) {
        L("\n--- starting native service mode=" + mode + " ---");
        out.setText(sb.toString());
        try {
            Intent i = new Intent(this, NativeService.class);
            i.putExtra("mode", mode);
            startService(i);
        } catch (Throwable t) {
            L("=== NATIVE MODE " + mode + " START ERR: " + t + " ===");
            out.setText(sb.toString());
            return;
        }
        final android.os.Handler h = new android.os.Handler(getMainLooper());
        final int[] attempts = {0};
        final String m = mode;
        Runnable r = new Runnable() {
            @Override public void run() {
                java.io.File dir = getExternalFilesDir(null);
                java.io.File f = dir == null ? null : new java.io.File(dir, "native_out_" + m + ".txt");
                if (f != null && f.exists() && f.length() > 0) {
                    try {
                        FileInputStream fis = new FileInputStream(f);
                        byte[] buf = new byte[(int) f.length()];
                        int rd = fis.read(buf);
                        fis.close();
                        String txt = new String(buf, 0, rd, "UTF-8");
                        int idx = sb.indexOf("\n--- native file content ---\n");
                        if (idx >= 0) sb.setLength(idx);
                        L("\n--- native file content ---\n" + txt);
                        out.setText(sb.toString());
                    } catch (Throwable t) { }
                }
                attempts[0]++;
                if (attempts[0] < 40) {
                    h.postDelayed(this, 500);
                } else {
                    L("\n=== native poll done (mode=" + m + ") ===");
                    out.setText(sb.toString());
                }
            }
        };
        h.postDelayed(r, 300);
    }

    private void L(String s) { sb.append(s).append('\n'); }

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

    private void runJavaChecks() {
        L("=== BUILD / PROPS ===");
        L("FINGERPRINT=" + Build.FINGERPRINT);
        L("MANUFACTURER=" + Build.MANUFACTURER + " MODEL=" + Build.MODEL + " BRAND=" + Build.BRAND);
        L("TAGS=" + Build.TAGS + (Build.TAGS != null && Build.TAGS.contains("test-keys") ? " [FAIL test-keys]" : " [OK]"));
        L("SECURITY_PATCH=" + Build.VERSION.SECURITY_PATCH);
        for (String k : new String[]{
            "ro.boot.verifiedbootstate","ro.boot.flash.locked","ro.boot.vbmeta.device_state",
            "ro.boot.veritymode","ro.debuggable","ro.secure","ro.adb.secure","ro.crypto.state",
            "ro.boot.vbmeta.digest","ro.boot.avb_version","ro.allow.mock.location",
            "persist.sys.usb.config","sys.usb.state","ro.kernel.qemu","ro.hardware"
        }) L(k + "=" + prop(k));

        L("\n=== SETTINGS ===");
        try {
            L("adb_enabled=" + Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0));
            L("development_settings_enabled=" + Settings.Global.getInt(getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0));
            L("allow_mock_location=" + Settings.Secure.getInt(getContentResolver(), Settings.Secure.ALLOW_MOCK_LOCATION, 0));
            L("mock_location_pkg=" + Settings.Secure.getString(getContentResolver(), "mock_location"));
        } catch (Throwable t) { L("settings ERR=" + t); }
        try {
            AppOpsManager ao = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            int m = ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), getPackageName());
            L("mock_appop=" + appOpModeName(m));
        } catch (Throwable t) { L("mock_appop ERR=" + t); }

        L("\n=== LOCATION ===");
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            L("providers=" + lm.getAllProviders());
            for (String prov : lm.getAllProviders()) {
                try {
                    Location loc = lm.getLastKnownLocation(prov);
                    if (loc == null) { L(prov + ": null"); continue; }
                    boolean mock = Build.VERSION.SDK_INT >= 31 ? loc.isMock() : loc.isFromMockProvider();
                    L(prov + ": lat=" + loc.getLatitude() + " lon=" + loc.getLongitude()
                            + " acc=" + loc.getAccuracy() + " isMock=" + mock
                            + " ageMs=" + (System.currentTimeMillis() - loc.getElapsedRealtimeNanos() / 1000000L)
                            + " extras=" + (loc.getExtras() == null ? "null" : loc.getExtras().keySet()));
                } catch (Throwable t) { L(prov + " ERR=" + t); }
            }
        } catch (Throwable t) { L("location ERR=" + t); }

        // live location request via getCurrentLocation (API 30+)
        try {
            LocationManager lm2 = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            final Location[] latest = {null};
            final CountDownLatch latch = new CountDownLatch(1);
            final ExecutorService exec = Executors.newFixedThreadPool(4);
            for (String prov : lm2.getAllProviders()) {
                try {
                    lm2.getCurrentLocation(prov, new android.os.CancellationSignal(), exec, loc -> {
                        if (loc != null) {
                            synchronized (latest) {
                                if (latest[0] == null || loc.getElapsedRealtimeNanos() > latest[0].getElapsedRealtimeNanos())
                                    latest[0] = loc;
                            }
                            latch.countDown();
                        }
                    });
                } catch (Throwable ignored) {}
            }
            try { latch.await(2000, TimeUnit.MILLISECONDS); } catch (Throwable ignored) {}
            exec.shutdownNow();
            Location loc = latest[0];
            if (loc != null) {
                boolean mock = Build.VERSION.SDK_INT >= 31 ? loc.isMock() : loc.isFromMockProvider();
                L("live: lat=" + loc.getLatitude() + " lon=" + loc.getLongitude()
                        + " acc=" + loc.getAccuracy() + " isMock=" + mock
                        + " provider=" + loc.getProvider()
                        + " extras=" + (loc.getExtras() == null ? "null" : loc.getExtras().keySet()));
            } else {
                L("live: no fix within 2s");
            }
        } catch (Throwable t) { L("live ERR=" + t); }

        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            List<ScanResult> res = wm.getScanResults();
            L("wifi_scan_count=" + (res == null ? -1 : res.size()));
            if (res != null) for (int i = 0; i < Math.min(5, res.size()); i++)
                L("  wifi[" + i + "]: ssid=" + res.get(i).SSID + " bssid=" + res.get(i).BSSID + " rssi=" + res.get(i).level);
        } catch (Throwable t) { L("wifi_scan ERR=" + t); }

        try {
            TelephonyManager tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            List<CellInfo> cells = tm.getAllCellInfo();
            L("cell_info_count=" + (cells == null ? -1 : cells.size()));
            if (cells != null && !cells.isEmpty()) L("  cell[0]=" + cells.get(0).toString());
            L("cell_location=" + tm.getCellLocation());
        } catch (Throwable t) { L("cell ERR=" + t); }

        L("\n=== PACKAGES (fake GPS / root-mod) ===");
        for (String pkg : FAKE_GPS) {
            try { getPackageManager().getPackageInfo(pkg, 0); L("FAKE_GPS FOUND: " + pkg); } catch (Throwable ignored) {}
        }
        for (String pkg : ROOT_MODS) {
            try { getPackageManager().getPackageInfo(pkg, 0); L("ROOT_MOD FOUND: " + pkg); } catch (Throwable ignored) {}
        }
        try {
            L("installer_self=" + getPackageManager().getInstallSourceInfo(getPackageName()).getInstallingPackageName());
        } catch (Throwable t) { L("installer ERR=" + t); }

        L("\n=== /proc/self/maps ===");
        try {
            String maps = readFile("/proc/self/maps");
            for (String tok : MAP_TOKENS) if (maps.toLowerCase(Locale.ROOT).contains(tok.toLowerCase(Locale.ROOT)))
                L("MAPS HIT: " + tok);
        } catch (Throwable t) { L("maps ERR=" + t); }

        L("\n=== SELINUX CTX ===");
        try { L("attr/current=" + readFile("/proc/self/attr/current").trim()); } catch (Throwable t) { L("ctx ERR=" + t); }
    }

    private String readFile(String p) throws Exception {
        StringBuilder b = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new FileReader(p))) {
            String l;
            while ((l = r.readLine()) != null) b.append(l).append('\n');
        }
        return b.toString();
    }

    private void exportReport() {
        String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String name = "aebas_harness_report_" + ts + ".txt";
        String txt = sb.toString();
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, name);
            v.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            try (FileOutputStream fos = (FileOutputStream) getContentResolver().openOutputStream(uri)) {
                fos.write(txt.getBytes(StandardCharsets.UTF_8));
            }
            L("\nEXPORTED: /sdcard/Download/" + name);
        } catch (Throwable t) {
            try {
                File f = new File(getExternalFilesDir(null), name);
                try (FileOutputStream fos = new FileOutputStream(f)) {
                    fos.write(txt.getBytes(StandardCharsets.UTF_8));
                }
                L("\nEXPORTED: " + f.getAbsolutePath());
            } catch (Throwable t2) { L("\nEXPORT ERR=" + t2); }
        }
        out.setText(sb.toString());
    }
}
