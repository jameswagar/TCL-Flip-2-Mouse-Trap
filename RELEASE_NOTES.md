# Mouse Trap v1.0.9

Compatibility update for Dumb Launcher `v7.10.0-beta.2` (`versionCode 806`).

## Changes

- Discovers the mouse-target predicate in the `nc.*` namespace in addition to `bc.*`, `ec.*`, `fc.*` and `mc.*`, while still requiring exactly one matching method across them.
- Preserves older launcher compatibility and fails closed when discovery is missing, ambiguous, or incomplete.

## Verification

- Host resolver tests cover the new namespace, cross-namespace ambiguity, and the existing launcher shapes.
- The exact installed launcher APK was examined to identify the new predicate; source-level inspection alone does not prove device behavior.

## Updating

Install the signed APK over the existing Mouse Trap installation and restart Dumb Launcher. An in-place update preserves existing selections and LSPosed scope.
