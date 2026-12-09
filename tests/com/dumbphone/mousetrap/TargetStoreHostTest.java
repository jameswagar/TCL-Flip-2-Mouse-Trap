package com.dumbphone.mousetrap;
import android.content.Context;
import android.provider.Settings;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
public final class TargetStoreHostTest {
    public static void main(String[] args) {
        Context context = new Context();
        Settings.Secure.value = null;
        require(TargetStore.contains(context, "com.beeper.android"), "missing setting uses defaults");
        Settings.Secure.value = "  app.one\napp.two\napp.one\n";
        require(TargetStore.contains(context, "app.one"), "target membership");
        require(!TargetStore.contains(context, "app.three"), "nonmember excluded");
        Set<String> read = TargetStore.read(context);
        require(read.equals(new LinkedHashSet<>(Arrays.asList("app.one", "app.two"))), "read normalization");
        read.clear();
        require(TargetStore.contains(context, "app.one"), "read remains independently mutable");
        Settings.Secure.value = "app.three";
        require(!TargetStore.contains(context, "app.one"), "external update removes old target");
        require(TargetStore.contains(context, "app.three"), "external update visible immediately");
        Settings.Secure.value = "";
        require(TargetStore.read(context).isEmpty(), "empty setting differs from missing");
        int before = Settings.Secure.reads;
        require(!TargetStore.contains(context, null), "null target never matches");
        require(Settings.Secure.reads == before, "null target avoids settings read");
        TargetStore.write(context, new LinkedHashSet<>(Arrays.asList("app.four", "app.five")));
        require(TargetStore.contains(context, "app.four"), "write visible immediately");
        Settings.Secure.writeAccepted = false;
        boolean thrown = false;
        try { TargetStore.write(context, new LinkedHashSet<>(Arrays.asList("rejected.app"))); }
        catch (IllegalStateException expected) { thrown = true; }
        require(thrown, "write rejection fails loudly");
        require(TargetStore.contains(context, "app.four"), "rejected write preserves prior targets");
        System.out.println("TargetStoreHostTest: PASS");
    }
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
