# Mouse Trap v1.0.8

Compatibility update for newer Dumb Launcher releases.

## Changes

- Discovers the mouse-target predicate in the `mc.*` namespace as well as `bc.*`, `ec.*`, and `fc.*`, while requiring exactly one matching method across them.
- Preserves older launcher compatibility and fails closed when discovery is missing, ambiguous, or incomplete.
- Reuses parsed target selections when the stored value has not changed, while continuing to check the setting for updates on each decision.

## Verification

- Host resolver tests cover prior and new namespaces, cross-namespace ambiguity, and incomplete discovery. Target-store tests cover default, empty, changed, rejected-write, and concurrent lookup cases.
- The exact installed Dumb Launcher v7.1.0-beta.22 APK was examined to identify the new predicate; source-level inspection alone does not prove device behavior.

## Updating

Install the signed APK over the existing Mouse Trap installation and restart Dumb Launcher. An in-place update preserves existing selections and LSPosed scope.
