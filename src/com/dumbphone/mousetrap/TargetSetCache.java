package com.dumbphone.mousetrap;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Parses the secure-setting representation into an immutable snapshot. */
final class TargetSetCache {
    private final Set<String> defaults;
    private volatile Entry cached;

    private static final class Entry {
        final String raw;
        final Set<String> targets;
        Entry(String raw, Set<String> targets) {
            this.raw = raw;
            this.targets = targets;
        }
    }

    TargetSetCache(Set<String> defaults) {
        this.defaults = Collections.unmodifiableSet(new LinkedHashSet<>(defaults));
    }
    Set<String> resolve(String raw) {
        if (raw == null) return defaults;
        Entry prior = cached;
        if (prior != null && prior.raw.equals(raw)) return prior.targets;
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String line : raw.split("\n")) {
            String pkg = line.trim();
            if (!pkg.isEmpty()) result.add(pkg);
        }
        Set<String> snapshot = Collections.unmodifiableSet(result);
        cached = new Entry(raw, snapshot);
        return snapshot;
    }
}
