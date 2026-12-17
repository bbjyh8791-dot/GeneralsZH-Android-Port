# Release update channel

Publish `manifest.json` and its ECDSA P-256 signature as `manifest.json.sig` in this directory. The launcher accepts only manifests signed by the public key embedded in `UpdateManager.PUBLIC_KEY_B64`. Optional engine artifacts must match the signed manifest's SHA-256 values and the APK's `requires_libs` fingerprints.
