package ai.protectt.app.security.main.selinux;

public final class SelinuxProbeBridge {
    public static final SelinuxProbeBridge a = new SelinuxProbeBridge();
    public static volatile String b;
    public static volatile boolean c;

    private native String nativeCollectSnapshot();

    public final String a() {
        synchronized (this) {
            if (!c) {
                try {
                    System.loadLibrary("jqfqaufi");
                    c = true;
                } catch (Throwable t) {
                    return "";
                }
            }
            try {
                String s = nativeCollectSnapshot();
                b = s;
                return s;
            } catch (Throwable t) {
                return "";
            }
        }
    }
}
