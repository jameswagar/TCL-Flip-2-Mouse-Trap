package com.dumbphone.mousetrap;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.List;

/**
 * Remembers the resolved predicate for one exact launcher APK so the DEX scan runs once per
 * launcher update instead of on every launcher start. The key is the APK's path, size and
 * modification time; any difference, or any malformed content, is a miss and triggers a rescan.
 */
final class TargetCache {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String MAGIC = "mousetrap-target-v1";

    private TargetCache() { }

    static String keyFor(File apk) {
        return apk.getPath() + "|" + apk.length() + "|" + apk.lastModified();
    }

    /** Returns the cached match for exactly this key, or null on any miss or malformed file. */
    static DexTargetScanner.Match read(File cacheFile, String key) {
        try {
            if (cacheFile == null || !cacheFile.isFile() || cacheFile.length() > 4096) return null;
            List<String> lines = Files.readAllLines(cacheFile.toPath(), UTF8);
            if (lines.size() != 4 || !MAGIC.equals(lines.get(0)) || !key.equals(lines.get(1))) return null;
            String className = lines.get(2), methodName = lines.get(3);
            if (className.isEmpty() || methodName.isEmpty()) return null;
            return new DexTargetScanner.Match(className, methodName);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    /** Atomic best-effort write; a failure only costs a rescan next time. */
    static void write(File cacheFile, String key, DexTargetScanner.Match match) {
        if (cacheFile == null) return;
        File tmp = new File(cacheFile.getPath() + ".tmp");
        try {
            File dir = cacheFile.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return;
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write((MAGIC + "\n" + key + "\n" + match.className + "\n" + match.methodName + "\n")
                        .getBytes(UTF8));
                out.getFD().sync();
            } finally {
                out.close();
            }
            if (!tmp.renameTo(cacheFile)) tmp.delete();
        } catch (IOException | RuntimeException ignored) {
            tmp.delete();
        }
    }
}
