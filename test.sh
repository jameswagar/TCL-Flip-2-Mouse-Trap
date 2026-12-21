#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
ANDROID_JAR="/opt/homebrew/share/android-commandlinetools/platforms/android-34/android.jar"
JAVA_HOME="/opt/homebrew/opt/openjdk"
OUT="$ROOT/build/test-classes"
rm -rf "$OUT"
mkdir -p "$OUT"
"$JAVA_HOME/bin/javac" -source 8 -target 8 \
  -bootclasspath "$ANDROID_JAR" \
  -d "$OUT" \
  "$ROOT/src/com/dumbphone/mousetrap/HookTargetResolver.java" \
  "$ROOT/tests/bc/a1.java" \
  "$ROOT/tests/bc/b1.java" \
  "$ROOT/tests/bc/InspectionFailure.java" \
  "$ROOT/tests/bc/MissingDependency.java" \
  "$ROOT/tests/bc/z0.java" \
  "$ROOT/tests/bd/a1.java" \
  "$ROOT/tests/ec/a1.java" \
  "$ROOT/tests/ec/t0.java" \
  "$ROOT/tests/ec/z0.java" \
  "$ROOT/tests/ec/InspectionFailure.java" \
  "$ROOT/tests/ec/MissingDependency.java" \
  "$ROOT/tests/ed/a1.java" \
  "$ROOT/tests/fc/u0.java" \
  "$ROOT/tests/mc/s0.java" \
  "$ROOT/tests/md/s0.java" \
  "$ROOT/tests/nc/t0.java" \
  "$ROOT/tests/oc/r0.java" \
  "$ROOT/src/com/dumbphone/mousetrap/DexTargetScanner.java" \
  "$ROOT/src/com/dumbphone/mousetrap/TargetCache.java" \
  "$ROOT/src/com/dumbphone/mousetrap/TargetSetCache.java" \
  "$ROOT/tests/com/dumbphone/mousetrap/TargetSetCacheTest.java" \
  "$ROOT/tests/com/dumbphone/mousetrap/HookTargetResolverTest.java" \
  "$ROOT/tests/com/dumbphone/mousetrap/DexTargetScannerTest.java" \
  "$ROOT/tests/com/dumbphone/mousetrap/TargetCacheTest.java"
rm "$OUT/bc/MissingDependency.class" "$OUT/ec/MissingDependency.class"
"$JAVA_HOME/bin/java" -cp "$OUT:$ANDROID_JAR" com.dumbphone.mousetrap.HookTargetResolverTest
"$JAVA_HOME/bin/java" -cp "$OUT:$ANDROID_JAR" com.dumbphone.mousetrap.TargetSetCacheTest
"$JAVA_HOME/bin/java" -cp "$OUT:$ANDROID_JAR" com.dumbphone.mousetrap.TargetCacheTest

# Android settings doubles are compiled separately and are never packaged.
STORE_OUT="$ROOT/build/store-test-classes"
rm -rf "$STORE_OUT"
mkdir -p "$STORE_OUT"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -d "$STORE_OUT" \
  "$ROOT/tests/host/android/content/ContentResolver.java" \
  "$ROOT/tests/host/android/content/Context.java" \
  "$ROOT/tests/host/android/provider/Settings.java" \
  "$ROOT/src/com/dumbphone/mousetrap/TargetSetCache.java" \
  "$ROOT/src/com/dumbphone/mousetrap/TargetStore.java" \
  "$ROOT/tests/com/dumbphone/mousetrap/TargetStoreHostTest.java"
"$JAVA_HOME/bin/java" -cp "$STORE_OUT" com.dumbphone.mousetrap.TargetStoreHostTest

# DEX scanner: compile fixture classes, convert to a real DEX with d8, and scan it.
BT="${HOME}/Library/Android/sdk/build-tools/35.0.0"
DEX_OUT="$ROOT/build/dex-fixture"
rm -rf "$DEX_OUT"
mkdir -p "$DEX_OUT/classes" "$DEX_OUT/dex"
"$JAVA_HOME/bin/javac" -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d "$DEX_OUT/classes" "$ROOT"/tests/dexfixture/fx/*.java
"$BT/d8" --min-api 23 --lib "$ANDROID_JAR" --output "$DEX_OUT/dex" "$DEX_OUT"/classes/fx/*.class
"$JAVA_HOME/bin/java" -cp "$OUT:$ANDROID_JAR:$DEX_OUT/classes" \
  com.dumbphone.mousetrap.DexTargetScannerTest "$DEX_OUT/dex/classes.dex"
