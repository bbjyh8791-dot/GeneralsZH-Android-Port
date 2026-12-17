# Publishing launcher updates

The launcher reads signed update manifests from the same branch as the app:
`development/ongoing-improvements`. Release builds read `updates/`; test builds
(`GX_UPDATE_CHANNEL=test`) read `updates-test/`. There are no separate update branches.

## What is published

- `update/config.json` supplies remote launcher/engine settings.
- `update/features.json` defines remotely controlled feature switches.
- An optional newer engine is packaged from an APK with `--apk`. A settings-only
  publish carries forward the already-published engine unless `--drop-engine` is used.
- `manifest.json` is signed with ECDSA P-256/SHA-256. The private key stays in the
  GitHub Actions secret `UPDATE_SIGNING_KEY`; never commit it.
- The data-package manifest is currently read directly from the configured CDN URL in
  `update/config.json`; this publisher does not mirror it.

The old remote support-card payload is not part of this update format.

## Publish a release update

Run from a clone checked out to `development/ongoing-improvements`:

```bash
python3 scripts/update/publish-update.py --out /tmp/upd
scripts/update/push-updates-branch.sh /tmp/upd updates
```

For a new engine, pass the APK built against the same native libraries players have:

```bash
python3 scripts/update/publish-update.py --apk GeneralsXZH-android-local.apk \
  --out /tmp/upd --note "what changed"
scripts/update/push-updates-branch.sh /tmp/upd updates
```

## Publish a test update

```bash
python3 scripts/update/publish-update.py --channel test --apk <test-apk> --out /tmp/upd
scripts/update/push-updates-branch.sh /tmp/upd updates-test
```

## Sign the manifest

After the unsigned payload is pushed, open **Actions → Sign update → Run workflow**
and choose `updates` or `updates-test`. The workflow signs that directory's
`manifest.json` using `UPDATE_SIGNING_KEY`, then commits only the signature back
to `development/ongoing-improvements`. The launcher ignores an unsigned manifest.

You may also sign locally with a PEM key kept outside the repository by passing
`--key /secure/path/update_signing_key.pem` to `publish-update.py`. Never upload
or commit the private key.

## Integrity and compatibility

The launcher verifies the manifest signature with its embedded public key. Engine
archives are checked against the signed SHA-256 and size, and `requires_libs` prevents
an engine from running against incompatible native libraries. The serial counter
prevents rollback to an older signed manifest. Do not disable these checks.
