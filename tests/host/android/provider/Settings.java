package android.provider;
import android.content.ContentResolver;
public final class Settings {
    public static final class Secure {
        public static String value;
        public static int reads;
        public static boolean writeAccepted = true;
        public static String getString(ContentResolver resolver, String key) { reads++; return value; }
        public static boolean putString(ContentResolver resolver, String key, String next) {
            if (!writeAccepted) return false;
            value = next;
            return true;
        }
    }
}
