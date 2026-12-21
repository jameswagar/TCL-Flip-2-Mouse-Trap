package fx;
import android.content.Context;
public final class G {
    /** Extra parameter: not the (Context, String) predicate shape. */
    public static boolean f(Context c, String p, int extra) {
        return p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome") || p.equals("org.chromium.chrome");
    }
    /** Dense switch compiles to packed-switch with a payload after the code. */
    public static boolean packed(Context c, String p) {
        switch (p.length()) {
            case 0: return false;
            case 1: return true;
            case 2: return false;
            case 3: return true;
            case 4: return false;
            default: break;
        }
        return p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome") || p.equals("org.chromium.chrome");
    }
}
