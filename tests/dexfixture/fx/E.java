package fx;
import android.content.Context;
public final class E {
    /** Switch tables put packed/sparse payloads after the code; the walker must skip them. */
    public static boolean g(Context c, String p) {
        switch (p.length()) {
            case 1: return false;
            case 2: return false;
            case 3: return true;
            case 900: return false;
            case 40000: return true;
            default: break;
        }
        boolean[] table = {true, false, true, false, true};
        return table[p.length() % 5] || p.equals("com.topjohnwu.magisk") || p.equals("com.android.chrome")
                || p.equals("org.chromium.chrome");
    }
}
