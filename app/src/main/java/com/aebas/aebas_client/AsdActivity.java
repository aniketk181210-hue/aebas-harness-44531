package com.aebas.aebas_client;

import android.app.Activity;

public class AsdActivity extends Activity {
    public native String NativeCollectAeBasMetadata();
    public native int AESCrypt2(int mode, byte[] data);
}
