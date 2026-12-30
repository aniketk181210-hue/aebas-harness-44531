package com.aebas.harness;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

import com.aebas.aebas_client.AsdActivity;
import ai.protectt.app.security.main.selinux.SelinuxProbeBridge;

public class NativeService extends Service {

    private String mode = "snapshot";
    private StringBuilder sb;

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getStringExtra("mode") != null) {
            mode = intent.getStringExtra("mode");
        }
        sb = new StringBuilder();
        sb.append("=== NATIVE SERVICE mode=").append(mode).append(" ===\n");
        flush();

        // 1) Snapshot: only needs libjqfqaufi.so (confirmed safe earlier)
        if (mode.equals("snapshot") || mode.equals("all")) {
            sb.append("\n--- SELINUX SNAPSHOT ---\n");
            flush();
            try {
                System.loadLibrary("jqfqaufi");
                sb.append("loaded jqfqaufi\n");
                flush();
                String s = SelinuxProbeBridge.a.a();
                sb.append("snapshot=").append(s).append('\n');
                flush();
            } catch (Throwable t) {
                sb.append("snapshot ERR=").append(t).append('\n');
                flush();
            }
        }

        // 2) Metadata: load soLibDemo only (skip cqfxnidt/scslssim which crashed the process)
        if (mode.equals("metadata") || mode.equals("all")) {
            sb.append("\n--- LOAD soLibDemo ---\n");
            flush();
            load("soLibDemo");

            sb.append("\n--- METADATA ---\n");
            flush();
            try {
                AsdActivity a = new AsdActivity();
                String m = a.NativeCollectAeBasMetadata();
                sb.append("metadata=").append(m).append('\n');
                flush();
            } catch (Throwable t) {
                sb.append("metadata ERR=").append(t).append('\n');
                flush();
            }
        }

        // 3) AESCrypt2: also only needs soLibDemo
        if (mode.equals("aescrypt")) {
            sb.append("\n--- LOAD soLibDemo ---\n");
            flush();
            load("soLibDemo");

            sb.append("\n--- AESCRYPT2 ---\n");
            flush();
            try {
                AsdActivity a = new AsdActivity();
                int r = a.AESCrypt2(0, new byte[]{1,2,3,4,5,6,7,8});
                sb.append("aescrypt2_ret=").append(r).append('\n');
                flush();
            } catch (Throwable t) {
                sb.append("aescrypt2 ERR=").append(t).append('\n');
                flush();
            }
        }

        if (mode.equals("all")) {
            sb.append("\n--- AESCRYPT2 ---\n");
            flush();
            try {
                AsdActivity a = new AsdActivity();
                int r = a.AESCrypt2(0, new byte[]{1,2,3,4,5,6,7,8});
                sb.append("aescrypt2_ret=").append(r).append('\n');
                flush();
            } catch (Throwable t) {
                sb.append("aescrypt2 ERR=").append(t).append('\n');
                flush();
            }
        }

        sb.append("\n=== NATIVE SERVICE DONE ===\n");
        flush();
        stopSelf();
        return START_NOT_STICKY;
    }

    private void load(String lib) {
        try {
            System.loadLibrary(lib);
            sb.append("loaded ").append(lib).append('\n');
        } catch (Throwable t) {
            sb.append("load ").append(lib).append(" ERR=").append(t).append('\n');
        }
        flush();
    }

    private void flush() {
        try {
            java.io.File dir = getExternalFilesDir(null);
            if (dir == null) return;
            java.io.File f = new java.io.File(dir, "native_out_" + mode + ".txt");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable t) { }
    }
}
