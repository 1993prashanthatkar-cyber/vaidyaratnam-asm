#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
PROPS_FILE="$ROOT_DIR/version.properties"
FIREBASE_JSON="$ROOT_DIR/firebase.json"
RELEASES_DIR="$ROOT_DIR/releases"
LATEST_DIR="$RELEASES_DIR/latest"
PREV_DIR="$RELEASES_DIR/previous"
HISTORY_FILE="$RELEASES_DIR/history.json"
MANIFEST_OUT="$LATEST_DIR/release-manifest.json"
ASSET_MANIFEST="$ROOT_DIR/app/src/main/assets/release_manifest.json"
HTML_OUT="$RELEASES_DIR/index.html"
GRADLE_APK="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"

mkdir -p "$LATEST_DIR" "$PREV_DIR" "$ROOT_DIR/app/src/main/assets"

DEPLOY_HOSTING="${DEPLOY_HOSTING:-false}"
SKIP_BUMP="${SKIP_BUMP:-false}"
NOTES_OVERRIDE=""
for arg in "$@"; do
  case "$arg" in
    --deploy) DEPLOY_HOSTING="true" ;;
    --skip-bump) SKIP_BUMP="true" ;;
    *) NOTES_OVERRIDE="$arg" ;;
  esac
done

BACKUP_PROPS="$(mktemp)"
cp "$PROPS_FILE" "$BACKUP_PROPS"
cleanup_on_error() {
  echo "Release pipeline failed — restoring previous version.properties."
  cp "$BACKUP_PROPS" "$PROPS_FILE"
  rm -f "$BACKUP_PROPS"
}
trap cleanup_on_error ERR

python3 - "$PROPS_FILE" "$NOTES_OVERRIDE" "$SKIP_BUMP" <<'PY'
import sys, datetime
props_path, notes_override, skip_bump = sys.argv[1], sys.argv[2], sys.argv[3].lower() == "true"
props = {}
order = []
with open(props_path, "r", encoding="utf-8") as f:
    for line in f:
        line = line.rstrip("\n")
        if "=" in line and not line.strip().startswith("#"):
            k, v = line.split("=", 1)
            props[k.strip()] = v.strip()
            order.append(k.strip())

if not skip_bump:
    props["versionPatch"] = str(int(props.get("versionPatch", "0")) + 1)
    props["buildNumber"] = str(int(props.get("buildNumber", "0")) + 1)
props["lastUpdatedDate"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d")
if notes_override:
    props["whatsNew"] = notes_override

with open(props_path, "w", encoding="utf-8") as f:
    for k in order:
        f.write(f"{k}={props[k]}\n")
PY

read_prop() {
  grep -E "^$1=" "$PROPS_FILE" | head -n1 | cut -d'=' -f2-
}

V_MAJ="$(read_prop versionMajor)"
V_MIN="$(read_prop versionMinor)"
V_PAT="$(read_prop versionPatch)"
VERSION_NAME="${V_MAJ}.${V_MIN}.${V_PAT}"
BUILD_NUMBER="$(read_prop buildNumber)"
BUILD_DATE="$(read_prop lastUpdatedDate)"
HOSTING_BASE_URL="$(read_prop hostingBaseUrl | sed 's:/*$::')"
DOWNLOAD_URL="$(read_prop latestApkDownloadUrl)"
WHATS_NEW="$(read_prop whatsNew)"
APK_FILENAME="Vaidyaratnam_ASM_v${VERSION_NAME}.apk"

echo "Building Vaidyaratnam ASM v${VERSION_NAME} (Build ${BUILD_NUMBER})..."
(cd "$ROOT_DIR" && ./gradlew :app:assembleDebug)

if [[ ! -s "$GRADLE_APK" ]]; then
  echo "ERROR: Expected APK not found at $GRADLE_APK"
  exit 1
fi

# Archive any previous APK in releases/latest/ to releases/previous/
shopt -s nullglob
for old_apk in "$LATEST_DIR"/*.apk; do
  base="$(basename "$old_apk")"
  if [[ "$base" != "$APK_FILENAME" ]]; then
    mv -f "$old_apk" "$PREV_DIR/$base"
    echo "Archived previous APK: releases/previous/$base"
  fi
done
shopt -u nullglob

# Copy ONLY the latest APK into releases/latest/
DEST_APK="$LATEST_DIR/$APK_FILENAME"
cp -f "$GRADLE_APK" "$DEST_APK"
rm -f "$ROOT_DIR/Vaidyaratnam-ASM-Latest.apk" "$ROOT_DIR/Vaidyaratnam-ASM-Download.zip"

SRC_SHA="$(sha256sum "$GRADLE_APK" | awk '{print $1}')"
DST_SHA="$(sha256sum "$DEST_APK" | awk '{print $1}')"
if [[ "$SRC_SHA" != "$DST_SHA" ]]; then
  echo "ERROR: SHA-256 mismatch between Gradle APK and published APK!"
  exit 1
fi
SIZE_BYTES="$(wc -c < "$DEST_APK" | tr -d ' ')"

# Update firebase.json permanent redirects to point to the latest versioned APK
python3 - "$FIREBASE_JSON" "$APK_FILENAME" <<'PY'
import json, sys
path, apk_name = sys.argv[1], sys.argv[2]
with open(path, "r", encoding="utf-8") as f:
    cfg = json.load(f)
hosting = cfg.setdefault("hosting", {})
hosting["redirects"] = [
    {"source": "/latest.apk", "destination": f"/latest/{apk_name}", "type": 302},
    {"source": "/download-latest", "destination": f"/latest/{apk_name}", "type": 302},
]
with open(path, "w", encoding="utf-8") as f:
    json.dump(cfg, f, indent=2)
    f.write("\n")
PY

write_manifests() {
  local live_url="$1"
  python3 - "$HISTORY_FILE" "$MANIFEST_OUT" "$ASSET_MANIFEST" "$HTML_OUT" \
    "$VERSION_NAME" "$BUILD_NUMBER" "$BUILD_DATE" "$APK_FILENAME" \
    "$SIZE_BYTES" "$DST_SHA" "$live_url" "$WHATS_NEW" <<'PY'
import json, os, sys, html

(hist_path, manifest_path, asset_path, html_path,
 ver, build_str, date_str, apk_name, size_str, sha256,
 dl_url, whats_new_raw) = sys.argv[1:]

build_num = int(build_str)
size_bytes = int(size_str)
size_mb = f"{size_bytes / (1024 * 1024):.1f} MB"
whats_new = [x.strip() for x in whats_new_raw.split("|") if x.strip()]

history = []
if os.path.exists(hist_path):
    try:
        with open(hist_path, "r", encoding="utf-8") as f:
            history = json.load(f)
    except Exception:
        history = []

history = [h for h in history if h.get("versionName") != ver and h.get("buildNumber") != build_num]
current_entry = {
    "appName": "Vaidyaratnam ASM",
    "versionName": ver,
    "buildNumber": build_num,
    "lastUpdatedDate": date_str,
    "apkFileName": apk_name,
    "apkFileSizeBytes": size_bytes,
    "apkFileSizeDisplay": size_mb,
    "sha256": sha256,
    "downloadUrl": dl_url,
    "whatsNew": whats_new,
    "isLatest": True,
}
previous_versions = [dict(item, isLatest=False) for item in history]
with open(hist_path, "w", encoding="utf-8") as f:
    json.dump([current_entry] + previous_versions, f, indent=2)

manifest = dict(current_entry, previousVersions=previous_versions)
for path in (manifest_path, asset_path):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=2)

bullets_html = "\n".join(f"<li>{html.escape(item)}</li>" for item in whats_new)
if previous_versions:
    prev_html = "\n".join(
        f"<div class='prev-row'><div><strong>v{html.escape(str(p.get('versionName','')))}</strong> (Build {html.escape(str(p.get('buildNumber','')))}) &middot; {html.escape(str(p.get('lastUpdatedDate','')))}"
        f"<div class='muted'>{html.escape(str(p.get('apkFileName','')))} &middot; {html.escape(str(p.get('apkFileSizeDisplay','')))}</div></div>"
        f"<span class='old-badge'>Previous Version</span></div>"
        for p in previous_versions
    )
else:
    prev_html = "<p class='muted'>No older releases archived yet.</p>"

href = dl_url if dl_url.startswith("https://") else f"./latest/{apk_name}"
page = f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Download Latest App — Vaidyaratnam ASM</title>
  <style>
    body {{ margin:0; font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif; background:#F8F5F5; color:#1F1616; }}
    .wrap {{ max-width:520px; margin:24px auto; padding:16px; }}
    .hero {{ background:#FFFFFF; border-radius:20px; padding:22px; box-shadow:0 6px 22px rgba(183,28,28,0.10); border:1px solid #EFE2E2; }}
    .brand {{ display:inline-block; background:#E6F4EA; color:#1B7A3D; font-weight:800; font-size:12px; padding:5px 10px; border-radius:999px; letter-spacing:0.4px; }}
    h1 {{ margin:12px 0 4px; font-size:24px; color:#B71C1C; }}
    .sub {{ margin:0 0 16px; color:#6D5A5A; font-size:14px; }}
    .grid {{ display:grid; grid-template-columns:1fr 1fr; gap:10px; margin:16px 0; }}
    .cell {{ background:#FAF5F5; border:1px solid #EFE2E2; border-radius:12px; padding:10px 12px; }}
    .lbl {{ font-size:11px; color:#7B6464; text-transform:uppercase; font-weight:600; }}
    .val {{ font-size:15px; font-weight:700; margin-top:2px; color:#1F1616; }}
    .notes {{ background:#FFF9F9; border-left:4px solid #B71C1C; border-radius:8px; padding:10px 14px; margin:16px 0; }}
    .notes h3 {{ margin:0 0 6px; font-size:14px; color:#B71C1C; }}
    .notes ul {{ margin:0; padding-left:18px; font-size:14px; line-height:1.45; }}
    .btn {{ display:block; text-align:center; background:#B71C1C; color:#FFFFFF; text-decoration:none; font-weight:800; font-size:16px; padding:16px 20px; border-radius:14px; letter-spacing:0.4px; }}
    .btn:hover {{ background:#8B1111; }}
    .file {{ text-align:center; font-size:12px; color:#6D5A5A; margin-top:10px; word-break:break-all; }}
    .steps {{ margin-top:16px; background:#FFFFFF; border-radius:14px; border:1px solid #EFE2E2; padding:14px 16px; font-size:13px; color:#4E3E3E; line-height:1.5; }}
    .steps h3 {{ margin:0 0 6px; color:#B71C1C; font-size:14px; }}
    details {{ margin-top:16px; background:#FFFFFF; border-radius:14px; border:1px solid #EFE2E2; padding:12px 16px; }}
    summary {{ cursor:pointer; font-weight:700; color:#5C4848; }}
    .prev-row {{ display:flex; justify-content:space-between; align-items:center; gap:10px; padding:10px 0; border-bottom:1px solid #F1E8E8; }}
    .prev-row:last-child {{ border-bottom:none; }}
    .old-badge {{ font-size:11px; background:#F1E8E8; color:#6D5A5A; padding:4px 8px; border-radius:999px; white-space:nowrap; }}
    .muted {{ font-size:12px; color:#7B6464; }}
  </style>
</head>
<body>
  <div class="wrap">
    <div class="hero">
      <span class="brand">LATEST STABLE</span>
      <h1>Download Latest App</h1>
      <p class="sub">Vaidyaratnam ASM Sales App &mdash; Only the latest verified APK is shown here.</p>
      <div class="grid">
        <div class="cell"><div class="lbl">App Name</div><div class="val">Vaidyaratnam ASM</div></div>
        <div class="cell"><div class="lbl">Version</div><div class="val">v{html.escape(ver)}</div></div>
        <div class="cell"><div class="lbl">Build Number</div><div class="val">Build {build_num}</div></div>
        <div class="cell"><div class="lbl">Last Updated</div><div class="val">{html.escape(date_str)}</div></div>
        <div class="cell"><div class="lbl">APK File Size</div><div class="val">{html.escape(size_mb)}</div></div>
        <div class="cell"><div class="lbl">Status</div><div class="val" style="color:#1B7A3D;">Latest Stable</div></div>
      </div>
      <div class="notes">
        <h3>What's New in v{html.escape(ver)}</h3>
        <ul>{bullets_html}</ul>
      </div>
      <a class="btn" href="{html.escape(href)}" download="{html.escape(apk_name)}">DOWNLOAD LATEST APK</a>
      <div class="file">File: <strong>{html.escape(apk_name)}</strong><br/>SHA-256: {html.escape(sha256[:16])}...</div>
    </div>
    <div class="steps">
      <h3>Installation Instructions</h3>
      <ol style="margin:0;padding-left:18px;">
        <li>Tap <strong>DOWNLOAD LATEST APK</strong> above.</li>
        <li>Open the completed download <strong>{html.escape(apk_name)}</strong>.</li>
        <li>Allow installing from your browser/Files if asked, then tap <strong>Update / Install</strong>.</li>
      </ol>
    </div>
    <details>
      <summary>Previous Versions ({len(previous_versions)})</summary>
      {prev_html}
    </details>
  </div>
</body>
</html>
"""
with open(html_path, "w", encoding="utf-8") as f:
    f.write(page)
PY
}

write_manifests "$DOWNLOAD_URL"

if [[ "$DEPLOY_HOSTING" == "true" ]]; then
  if ! command -v firebase >/dev/null 2>&1; then
    echo "ERROR: firebase CLI not found. Install firebase-tools and run: firebase login"
    exit 1
  fi
  if [[ -z "${FIREBASE_TOKEN:-}" ]] && ! firebase login:list 2>/dev/null | grep -q "@"; then
    echo "AUTH REQUIRED: Firebase CLI has no authorized account in this environment."
    echo "Run these two commands on your authorized machine or after setting FIREBASE_TOKEN:"
    echo "  1) firebase login"
    echo "  2) ./scripts/build_release_apk.sh --deploy --skip-bump"
    exit 2
  fi

  LIVE_APK_URL="${HOSTING_BASE_URL}/latest/${APK_FILENAME}"
  PERM_URL="${HOSTING_BASE_URL}/latest.apk"
  write_manifests "$LIVE_APK_URL"

  echo "Deploying Firebase Hosting ONLY (Firestore database & rules untouched)..."
  (cd "$ROOT_DIR" && firebase deploy --only hosting)

  echo "Verifying live HTTPS APK download..."
  HTTP_CODE="$(curl -sIL -o /dev/null -w '%{http_code}' "$PERM_URL")"
  REMOTE_LEN="$(curl -sIL "$PERM_URL" | awk 'tolower($1)=="content-length:"{len=$2} END{gsub(/\r/,"",len); print len}')"
  if [[ "$HTTP_CODE" != "200" ]]; then
    echo "ERROR: Permanent download URL returned HTTP $HTTP_CODE ($PERM_URL)"
    exit 1
  fi
  if [[ -n "$REMOTE_LEN" && "$REMOTE_LEN" != "$SIZE_BYTES" ]]; then
    echo "ERROR: Remote size ($REMOTE_LEN) does not match local APK size ($SIZE_BYTES)"
    exit 1
  fi

  # Persist verified live HTTPS URL in version.properties
  python3 - "$PROPS_FILE" "$LIVE_APK_URL" <<'PY'
import sys
path, url = sys.argv[1], sys.argv[2]
lines = []
with open(path, "r", encoding="utf-8") as f:
    for line in f:
        if line.startswith("latestApkDownloadUrl="):
            lines.append(f"latestApkDownloadUrl={url}\n")
        else:
            lines.append(line)
with open(path, "w", encoding="utf-8") as f:
    f.writelines(lines)
PY
  echo "HOSTING LIVE & VERIFIED:"
  echo "  Permanent Latest URL : $PERM_URL"
  echo "  Versioned APK URL    : $LIVE_APK_URL"
  echo "  Release Portal Page  : ${HOSTING_BASE_URL}/"
fi

trap - ERR
rm -f "$BACKUP_PROPS"
echo "SUCCESS: Published $DEST_APK (${SIZE_BYTES} bytes, SHA-256: $DST_SHA)"
