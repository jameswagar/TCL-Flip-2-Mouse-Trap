package com.dumbphone.mousetrap;

import android.content.Context;
import dalvik.system.DexFile;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Fail-closed structural resolver for Dumb Launcher mouse-target predicates. */
final class HookTargetResolver {
    private static boolean isHelperPackage(String className) {
        return className.startsWith("bc.") || className.startsWith("ec.")
                || className.startsWith("fc.") || className.startsWith("mc.")
                || className.startsWith("nc.") || className.startsWith("oc.");
    }

    static final class DiscoveryException extends RuntimeException {
        DiscoveryException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    private HookTargetResolver() {}

    /**
     * String constants the predicate needs in order to work. The obfuscator can rename the class
     * and method but not these, so they identify the target across launcher releases.
     */
    static final String[] TARGET_LITERALS = {
            "com.topjohnwu.magisk", "com.android.chrome", "org.chromium.chrome"};

    /**
     * Resolves the predicate from DEX metadata: exactly one static boolean(Context, String)
     * method that references every literal. Returns null when nothing matches (caller falls
     * back to the namespace scan); throws DiscoveryException when the result is ambiguous or
     * cannot be verified. IO or DEX-format problems propagate so the caller can fall back.
     */
    static Method resolveByLiterals(ClassLoader classLoader, String sourceApk,
            java.io.File cacheFile, String[] route) throws java.io.IOException {
        if (sourceApk == null || sourceApk.trim().isEmpty()) return null;
        String key = TargetCache.keyFor(new java.io.File(sourceApk));
        DexTargetScanner.Match cached = TargetCache.read(cacheFile, key);
        if (cached != null) {
            try {
                Method method = verifyMatch(cached, classLoader);
                route[0] = "cached";
                return method;
            } catch (DiscoveryException stale) {
                // Fall through: rescan rather than trust an entry that no longer verifies.
            }
        }
        List<DexTargetScanner.Match> matches = DexTargetScanner.scanApk(sourceApk, TARGET_LITERALS);
        if (matches.isEmpty()) return null;
        if (matches.size() > 1) {
            throw new DiscoveryException("literal scan matched " + matches.size() + " methods", null);
        }
        Method method = verifyMatch(matches.get(0), classLoader);
        TargetCache.write(cacheFile, key, matches.get(0));
        route[0] = "literals";
        return method;
    }

    static Method verifyMatch(DexTargetScanner.Match match, ClassLoader classLoader) {
        try {
            Class<?> clazz = Class.forName(match.className, false, classLoader);
            Method method = clazz.getDeclaredMethod(match.methodName, Context.class, String.class);
            if (!isStaticBooleanContextString(method)) {
                throw new DiscoveryException("literal match has the wrong signature", null);
            }
            return method;
        } catch (ReflectiveOperationException failure) {
            throw new DiscoveryException("literal match could not be loaded", failure);
        }
    }

    static Method selectUniqueCandidate(Iterable<Class<?>> classes) {
        Set<Method> matches = new LinkedHashSet<>();
        Set<Class<?>> seen = new LinkedHashSet<>();
        for (Class<?> clazz : classes) {
            if (clazz == null || !seen.add(clazz)) continue;
            try {
                for (Method method : clazz.getDeclaredMethods()) {
                    if (isStaticBooleanContextString(method)) matches.add(method);
                }
            } catch (Throwable failure) {
                throw new DiscoveryException("candidate method inspection failed", failure);
            }
        }
        return matches.size() == 1 ? matches.iterator().next() : null;
    }

    static List<Class<?>> collectCandidateClasses(ClassLoader classLoader, String sourceApk) {
        if (sourceApk == null || sourceApk.trim().isEmpty()) return new ArrayList<>();
        DexFile dexFile = null;
        try {
            dexFile = new DexFile(sourceApk);
            return collectDexCandidateClasses(dexFile.entries(), classLoader);
        } catch (Throwable failure) {
            throw new DiscoveryException("launcher DEX discovery failed", failure);
        } finally {
            if (dexFile != null) {
                try {
                    dexFile.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    static List<Class<?>> collectDexCandidateClasses(
            Enumeration<String> classNames, ClassLoader classLoader) {
        List<Class<?>> classes = new ArrayList<>();
        Set<Class<?>> seen = new LinkedHashSet<>();
        if (classNames == null || classLoader == null) return classes;
        while (classNames.hasMoreElements()) {
            String className = classNames.nextElement();
            if (className == null || !isHelperPackage(className)) continue;
            try {
                Class<?> candidate = Class.forName(className, false, classLoader);
                if (seen.add(candidate)) classes.add(candidate);
            } catch (Throwable failure) {
                throw new DiscoveryException("launcher class loading failed", failure);
            }
        }
        return classes;
    }

    private static boolean isStaticBooleanContextString(Method method) {
        Class<?>[] params = method.getParameterTypes();
        return Modifier.isStatic(method.getModifiers())
                && method.getReturnType() == boolean.class
                && params.length == 2
                && params[0] == Context.class
                && params[1] == String.class;
    }
}
