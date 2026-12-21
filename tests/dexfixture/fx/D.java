package fx;
import android.content.Context;
public final class D {
    public static boolean f(String p, Context c) {
        return p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome") || p.equals("org.chromium.chrome");
    }
    public static int g(Context c, String p) {
        return p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome") || p.equals("org.chromium.chrome") ? 1 : 0;
    }
}
