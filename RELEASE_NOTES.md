# Mouse Trap v1.0.11

More durable compatibility with Dumb Launcher updates. Verified on `v7.19.0-beta.5` (`versionCode 845`).

## Changes

- Finds the mouse-target predicate by what it contains instead of where it sits. The launcher renames its internal packages on every release, but the predicate must reference the package names `com.topjohnwu.magisk`, `com.android.chrome` and `org.chromium.chrome`; Mouse Trap now reads the launcher's DEX metadata (no class loading) and hooks the single static `boolean(Context, String)` method that references all three.
- Keeps the previous package-name lookup (now including the `oc.*` namespace) as a fallback, and still fails closed when there is no match, an ambiguous match, or a match that cannot be verified by reflection.

## Verification

- Host tests build a real DEX with `d8` and cover matches, near-misses (fewer literals, instance or private methods, wrong parameter shapes), switch payloads, truncated and corrupted input, and a mutation check of the instruction-width table.
- The scanner resolved `oc.r0.i` on launcher 845 and `fc.z0.i` on launcher 750, and found no match (so the fallback applies) on launchers 550 and 554. Its instruction walker parsed about 100,000 real methods across those four APKs without error.
- Source and host tests do not prove device behavior; see the device check recorded with the release.

## Updating

Install the signed APK over the existing Mouse Trap installation and restart Dumb Launcher. An in-place update preserves existing selections and LSPosed scope.
