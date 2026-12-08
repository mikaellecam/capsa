# GitHub Releases, Obtainium (Staging OTA) & IzzyOnDroid Setup Guide

This repository is pre-configured for zero-cable Android updates via **GitHub Actions + Obtainium** (for Staging builds on every push to `main`) and **IzzyOnDroid / F-Droid** (for official `v*.*.*` releases).

---

## 1. Create Your Permanent Release Keystore (One-Time)

Run this **outside** the repository (e.g., in `~/keys/`) and back up the `.jks` file safely — Android requires the exact same signing key for every future in-place update:

```bash
mkdir -p ~/keys
keytool -genkeypair -v \
  -keystore ~/keys/capsa-release.jks \
  -keyalg RSA -keysize 4096 -validity 10000 \
  -alias capsa
```

Convert it to a single-line base64 string for GitHub Actions:

```bash
base64 -w 0 ~/keys/capsa-release.jks > ~/keys/capsa-release.jks.b64
```

> Never commit `.jks` or `.b64` files to git (already ignored by `.gitignore`).

---

## 2. Create GitHub Repo & Add Signing Secrets

1. Create a public GitHub repository (e.g., `https://github.com/<your-username>/capsa`).
2. Add the following 4 **Repository Secrets** in **GitHub → Settings → Secrets and variables → Actions → New repository secret**:
   - `CAPSA_KEYSTORE_BASE64` — contents of `~/keys/capsa-release.jks.b64`
   - `CAPSA_KEYSTORE_PASSWORD` — keystore password you chose
   - `CAPSA_KEY_ALIAS` — `capsa`
   - `CAPSA_KEY_PASSWORD` — key password (same as keystore password if unchanged)
3. Connect your local repo and push `main`:

```bash
git remote add origin git@github.com:<your-username>/capsa.git
git push -u origin main
```

Pushing to `main` automatically runs:
- **`.github/workflows/ci.yml`** (Detekt + unit tests + debug build)
- **`.github/workflows/staging-release.yml`** (signed **`Capsa Staging`** APK published as a GitHub Pre-release `staging-<run_number>`, pruning old staging pre-releases beyond the newest 8).

---

## 3. Subscribe to Capsa Staging in Obtainium (OTA Updates on Your Phone)

1. Install **Obtainium** on your phone.
2. Tap **Add App** and enter:
   - **App source URL:** `https://github.com/<your-username>/capsa`
   - **Include prereleases:** **ON**
   - **Filter APKs by regular expression:** `capsa-staging-.*\.apk$`
   - **Fallback to older releases:** **ON**
   - **Verify latest tag:** **OFF** *(lets Obtainium track every new `staging-<N>` pre-release smoothly)*
3. Tap **Add** → **Install**!

Because **Capsa Staging** uses package ID `app.capsa.staging` and label **Capsa Staging**, it installs cleanly side-by-side with stable **Capsa** (`app.capsa`) and updates automatically in 1 tap via Obtainium whenever you push to `main`.

> **Tip — Backing up your existing Debug library into Staging:**
> In your current **Capsa Debug** app, go to **Profile → Data, Trackers & Backup → Export Portable Backup JSON**, then open **Capsa Staging** and import that JSON (or re-import your EPUBs).

---

## 4. Publish a Stable Release & Submit to IzzyOnDroid

Whenever you are ready to ship an official stable release (for **Obtainium Stable** and **IzzyOnDroid**):

1. Update `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (for `v0.1.0`, `versionCode = 100` → `100.txt`).
2. Tag and push:

```bash
git tag v0.1.0
git push origin v0.1.0
```

`.github/workflows/release.yml` builds and publishes the signed, reproducible `capsa-v0.1.0.apk` (with `dependenciesInfo.includeInApk = false`) as an official GitHub Release.

### Submitting to IzzyOnDroid
1. Make sure you have added a standard FOSS `LICENSE` file (e.g., GPL-3.0 or Apache-2.0) at the root of the GitHub repo and published at least one non-prerelease tag (`v0.1.0`).
2. Open an app inclusion issue on `https://gitlab.com/IzzyOnDroid/repo/-/issues` with:
   - **App Name:** Capsa
   - **Package ID:** `app.capsa`
   - **Source Repository:** `https://github.com/<your-username>/capsa`
   - **License:** *(your chosen OSI/FOSS license)*
   - **APK Source:** GitHub Releases (`capsa-v*.apk`, ignoring `staging-*` prereleases)
   - **Fastlane Metadata:** Included at `fastlane/metadata/android/en-US/`
   - **Reproducible Builds:** Compliant (`dependenciesInfo { includeInApk = false; includeInBundle = false }`, 100% FOSS dependencies, zero proprietary SDKs)
   - **Anti-Features:** None (100% Clean Core, offline-first, no trackers/ads)
