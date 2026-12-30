package com.aebas.harness;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import com.aebas.aebas_client.AsdActivity;
import ai.protectt.app.security.main.selinux.SelinuxProbeBridge;

public class NativeActivity extends AsdActivity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = "all";
        StringBuilder sb = new StringBuilder();
        sb.append("=== NATIVE PROCESS (:native) mode=").append(mode).append(" ===\n");

        // Same load order as AEBAS startup: helper libs first, then jqfqaufi, then soLibDemo.
        load(sb, "datastore_shared_counter");
        load(sb, "cqfxnidt");
        load(sb, "scslssim");
        load(sb, "jqfqaufi");
        load(sb, "soLibDemo");

        if (mode.equals("snapshot") || mode.equals("all")) {
            sb.append("\n--- PROTECTT SELINUX SNAPSHOT ---\n");
            try {
                sb.append("snapshot=").append(SelinuxProbeBridge.a.a()).append('\n');
            } catch (Throwable t) {
                sb.append("snapshot ERR=").append(t).append('\n');
            }
        }

        if (mode.equals("metadata") || mode.equals("all")) {
            sb.append("\n--- PROTECTT NATIVE METADATA ---\n");
            try {
                sb.append("metadata=").append(NativeCollectAeBasMetadata()).append('\n');
            } catch (Throwable t) {
                sb.append("metadata ERR=").append(t).append('\n');
            }
        }

        if (mode.equals("aescrypt") || mode.equals("all")) {
            sb.append("\n--- AESCrypt2 ---\n");
            try {
                sb.append("aescrypt2_ret=").append(AESCrypt2(0, new byte[]{1,2,3,4,5,6,7,8})).append('\n');
            } catch (Throwable t) {
                sb.append("aescrypt2 ERR=").append(t).append('\n');
            }
        }

        Intent res = new Intent();
        res.putExtra("out", sb.toString());
        res.putExtra("mode", mode);
        setResult(RESULT_OK, res);
        finish();
    }

    private void load(StringBuilder sb, String lib) {
        try { System.loadLibrary(lib); }
        catch (Throwable t) { sb.append("load ").append(lib).append(": ").append(t).append('\n'); }
    }
}
