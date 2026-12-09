package com.dumbphone.mousetrap;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

public final class TargetSetCacheTest {
    public static void main(String[] args) {
        Set<String> defaults = new LinkedHashSet<>(Arrays.asList("default.one", "default.two"));
        TargetSetCache cache = new TargetSetCache(defaults);
        Set<String> initial = cache.resolve(" first.app \nsecond.app\nfirst.app\n\n");
        require(initial.equals(new LinkedHashSet<>(Arrays.asList("first.app", "second.app"))),
                "trim, deduplicate, and retain order");
        require(initial == cache.resolve(new String(" first.app \nsecond.app\nfirst.app\n\n")),
                "unchanged raw content must reuse parsed snapshot");
        require(cache.resolve("").isEmpty(), "explicit empty setting must not use defaults");
        require(cache.resolve(null).equals(defaults), "missing setting must use defaults");
        require(cache.resolve("third.app").contains("third.app"), "changed value applies immediately");
        require(!cache.resolve("third.app").contains("first.app"), "changed value drops stale target");
        boolean immutable = false;
        try { cache.resolve("third.app").add("extra.app"); }
        catch (UnsupportedOperationException expected) { immutable = true; }
        require(immutable, "shared snapshot must not be mutable");
        defaults.add("later.app");
        require(!cache.resolve(null).contains("later.app"), "defaults copied on construction");
        java.util.concurrent.atomic.AtomicReference<Throwable> failure =
                new java.util.concurrent.atomic.AtomicReference<>();
        Runnable alpha = new Runnable() {
            @Override public void run() { exerciseConcurrent(cache, "alpha.app", failure); }
        };
        Runnable beta = new Runnable() {
            @Override public void run() { exerciseConcurrent(cache, "beta.app", failure); }
        };
        Thread a = new Thread(alpha), b = new Thread(beta);
        a.start(); b.start();
        try { a.join(); b.join(); }
        catch (InterruptedException e) { throw new AssertionError(e); }
        if (failure.get() != null) throw new AssertionError("concurrent resolution", failure.get());
        System.out.println("TargetSetCacheTest: PASS");
    }
    private static void exerciseConcurrent(TargetSetCache cache, String raw,
                                           java.util.concurrent.atomic.AtomicReference<Throwable> failure) {
        try {
            for (int i = 0; i < 20000; i++) {
                Set<String> snapshot = cache.resolve(raw);
                require(snapshot.size() == 1 && snapshot.contains(raw),
                        "each concurrent lookup returns the requested value");
            }
        } catch (Throwable t) { failure.compareAndSet(null, t); }
    }
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
