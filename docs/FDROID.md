# F-Droid Distribution & Submission Guide

Viagara Launcher provides a dedicated **`fdroid`** Gradle product flavor designed to meet all F-Droid inclusion requirements and support **Reproducible Builds**.

## Differences in the `fdroid` Flavor

Compared to the `github` flavor:
- **Zero telemetry / tracking SDKs:** `aptabase-kotlin` and `sentry-android` are excluded from the dependency graph and replaced by a no-op `TelemetryManager`. JitPack is scoped exclusively to `com.github.aptabase` so `fdroid` builds never contact JitPack.
- **No self-updater:** `UpdateManager` is replaced by a no-op stub, update/beta UI options are hidden, and the `REQUEST_INSTALL_PACKAGES` permission is omitted from the merged manifest.
- **F-Droid app search:** App store search shortcuts in Universal Search and the Pixel drawer open `https://search.f-droid.org/` instead of Google Play.
- **100% built from source:** No prebuilt `.dex` or binary blobs exist in the repository (`AudioVisualizerDaemon` loads directly from the installed APK).
- **Reproducible Builds:** `dependenciesInfo` is disabled, no build timestamps are embedded in `BuildConfig`, and no CI secrets are passed to `assembleFdroidRelease`.

---

## Release Checklist Before Opening the F-Droid Merge Request

1. Promote the tested changes from `test` to `main` (creating an official stable tag `vX.Y.0`, e.g., `v0.62.0`).
2. Wait for the `Build APK` workflow on `main` to finish and verify that the GitHub Release for `vX.Y.0` contains **`viagara-launcher-fdroid.apk`**.
3. Extract the SHA-256 signing certificate fingerprint from the signed `viagara-launcher-fdroid.apk` (for `AllowedAPKSigningKeys` in Reproducible Builds):
   ```bash
   apksigner verify --print-certs viagara-launcher-fdroid.apk | grep "SHA-256 digest"
   ```
   Or using `keytool`:
   ```bash
   keytool -printcert -jarfile viagara-launcher-fdroid.apk | grep "SHA256:" | tr -d ':' | tr '[:upper:]' '[:lower:]'
   ```
4. Fork [fdroid/fdroiddata](https://gitlab.com/fdroid/fdroiddata) on GitLab, add `metadata/dev.viagaralauncher.yml` using the recipe below (filling in the actual `versionName`, `versionCode`, `commit`, and `AllowedAPKSigningKeys`), and open a Merge Request.

---

## Ready-to-Submit `fdroiddata` Recipe (`metadata/dev.viagaralauncher.yml`)

```yaml
Categories:
  - System
License: GPL-3.0-or-later
AuthorName: S-Marcos-S
SourceCode: https://github.com/S-Marcos-S/viagara-launcher
IssueTracker: https://github.com/S-Marcos-S/viagara-launcher/issues
Changelog: https://github.com/S-Marcos-S/viagara-launcher/releases

AutoName: Viagara Launcher

RepoType: git
Repo: https://github.com/S-Marcos-S/viagara-launcher.git
Binaries: https://github.com/S-Marcos-S/viagara-launcher/releases/download/v%v/viagara-launcher-fdroid.apk

Builds:
  - versionName: 0.62.0
    versionCode: 324
    commit: v0.62.0
    subdir: app
    gradle:
      - fdroid

AllowedAPKSigningKeys: <YOUR_RELEASE_KEY_SHA256_LOWERCASE_HEX>

AutoUpdateMode: Version v%v
UpdateCheckMode: Tags ^v[0-9]+\.[0-9]+\.[0-9]+$
CurrentVersion: 0.62.0
CurrentVersionCode: 324
```

### Reviewer Notes
- **Fastlane metadata** (descriptions, icon, screenshots, and per-version changelogs) is maintained in `fastlane/metadata/android/` (`en-US` and `pt-BR`), which F-Droid ingests automatically.
- **`UpdateCheckMode`** uses `^v[0-9]+\.[0-9]+\.[0-9]+$` so beta pre-release tags (`-beta`) and the floating `latest` tag are automatically ignored.
- **Note on `wallpapers/`:** If F-Droid reviewers request licensing verification for legacy images inside the root `wallpapers/` folder (not bundled in the APK), confirm their licenses or remove unused root assets from the repository.
