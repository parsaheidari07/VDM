# VDM — Pure AMOLED Android Download Manager

## GitHub Actions APK Build

This repository includes an automated GitHub Actions workflow (`.github/workflows/android-build.yml`) that builds installable **Debug** and **Release** APKs automatically.

### How to get your APK from GitHub
1. Push this project to a GitHub repository (from AI Studio's GitHub export/push menu or via `git push`).
2. Open the **Actions** tab on GitHub — the **Build VDM Android APK** workflow runs automatically on every push to `main`/`master` (or click **Run workflow** manually).
3. Open the completed workflow run and download **VDM-APKs** under **Artifacts** (`VDM-debug.apk` and `VDM-release.apk`).
4. To publish a GitHub Release automatically with APKs attached, push a version tag such as `v1.0.0`.

### Optional: Sign Release APKs with your own Keystore
Out of the box, the workflow signs Debug and Release APKs automatically so builds succeed immediately. To sign Release APKs with your own permanent upload keystore (alias `upload`), add these three **Repository Secrets** under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`: Base64-encoded `.jks` file (`base64 -w 0 my-upload-key.jks`)
- `STORE_PASSWORD`: Keystore password
- `KEY_PASSWORD`: Key password
