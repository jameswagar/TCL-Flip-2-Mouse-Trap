package fx;
import android.content.Context;
public final class C {
    public boolean f(Context c, String p) {
        return p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome") || p.equals("org.chromium.chrome");
    }
    /** Private instance methods are direct methods too; they must not match without ACC_STATIC. */
    private boolean h(Context c, String p) {
        return p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome") || p.equals("org.chromium.chrome");
    }
    public boolean callsH(Context c, String p) { return h(c, p); }
}
