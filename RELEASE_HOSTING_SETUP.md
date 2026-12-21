# Firebase Hosting Setup for Vaidyaratnam ASM APK Releases

Firebase Hosting is already configured in `firebase.json` and `.firebaserc` for project `gen-lang-client-0967000526` (Firestore database and security rules are untouched).

## One-Time Authorization & First Upload
Run these two commands on a machine with browser access (or with `FIREBASE_TOKEN` set):

```bash
firebase login
./scripts/build_release_apk.sh --deploy --skip-bump
```

Once deployed, these permanent HTTPS URLs become live and verified automatically:
- **Permanent Latest APK URL:** `https://gen-lang-client-0967000526.web.app/latest.apk`
- **Release Download Page (1 button):** `https://gen-lang-client-0967000526.web.app/`
- **Live Release Manifest:** `https://gen-lang-client-0967000526.web.app/latest/release-manifest.json`

## Every Future Release
Run:

```bash
./scripts/build_release_apk.sh --deploy "Bug fixes|Performance improvements"
```

This single command automatically:
1. Bumps `versionPatch` and `buildNumber` in `version.properties` (and rolls back on failure).
2. Builds `app/build/outputs/apk/debug/app-debug.apk`.
3. Archives the previous APK into `releases/previous/`.
4. Publishes only the latest APK to `releases/latest/Vaidyaratnam_ASM_vX.Y.Z.apk`.
5. Updates `firebase.json` redirects (`/latest.apk`), `releases/latest/release-manifest.json`, `app/src/main/assets/release_manifest.json`, and `releases/index.html`.
6. Deploys **Firebase Hosting only** (`firebase deploy --only hosting`).
7. Verifies HTTP `200` and exact `Content-Length` before persisting `latestApkDownloadUrl` in `version.properties`.
