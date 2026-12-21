package fx;
import android.content.Context;
public final class A {
    public static boolean f(Context c, String p) {
        return p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome") || p.equals("org.chromium.chrome");
    }
}
