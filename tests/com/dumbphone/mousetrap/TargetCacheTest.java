package com.dumbphone.mousetrap;

import java.io.File;
import java.nio.file.Files;

public final class TargetCacheTest {
    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("mt-cache").toFile();
        File cache = new File(dir, "code_cache/mousetrap-target.txt");
        File apk = new File(dir, "base.apk");
        Files.write(apk.toPath(), new byte[] {1, 2, 3});
        String key = TargetCache.keyFor(apk);

        assertNull(TargetCache.read(cache, key), "missing file is a miss");
        TargetCache.write(cache, key, new DexTargetScanner.Match("oc.r0", "i"));
        DexTargetScanner.Match hit = TargetCache.read(cache, key);
        if (hit == null || !"oc.r0".equals(hit.className) || !"i".equals(hit.methodName)) {
            throw new AssertionError("round trip");
        }
        assertNull(TargetCache.read(cache, key + "x"), "a different key is a miss");

        Files.write(apk.toPath(), new byte[] {1, 2, 3, 4}); // APK replaced (e.g. launcher update)
        assertNull(TargetCache.read(cache, TargetCache.keyFor(apk)), "changed APK size is a miss");

        Files.write(cache.toPath(), "garbage".getBytes("UTF-8"));
        assertNull(TargetCache.read(cache, key), "malformed content is a miss");
        Files.write(cache.toPath(), ("mousetrap-target-v1\n" + key + "\n\ni\n").getBytes("UTF-8"));
        assertNull(TargetCache.read(cache, key), "empty class name is a miss");
        Files.write(cache.toPath(), ("mousetrap-target-v1\n" + key + "\noc.r0\ni\nextra\n").getBytes("UTF-8"));
        assertNull(TargetCache.read(cache, key), "unexpected extra lines are a miss");
        Files.write(cache.toPath(), new byte[8192]);
        assertNull(TargetCache.read(cache, key), "oversized file is a miss");

        TargetCache.write(null, key, hit); // must not throw
        File blocked = new File(dir, "base.apk/child/cache.txt"); // parent is a file: write fails quietly
        TargetCache.write(blocked, key, hit);

        // Resolver: a stale cache entry that no longer verifies must fall through to a rescan.
        File apk2 = new File(dir, "fake.apk");
        Files.write(apk2.toPath(), new byte[] {0});
        TargetCache.write(cache, TargetCache.keyFor(apk2), new DexTargetScanner.Match("fx.Missing", "f"));
        String[] route = new String[1];
        try {
            HookTargetResolver.resolveByLiterals(TargetCacheTest.class.getClassLoader(),
                    apk2.getPath(), cache, route);
            throw new AssertionError("a non-zip APK must surface an IO error after the stale entry is ignored");
        } catch (java.io.IOException expected) {
            // stale entry was not trusted; the scan ran and failed on the fake APK
        }
        System.out.println("TargetCacheTest: PASS");
    }

    private static void assertNull(Object value, String message) {
        if (value != null) throw new AssertionError(message);
    }
}
