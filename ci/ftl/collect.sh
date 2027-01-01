#!/usr/bin/env bash
# Run inside a disposable target tree. Never copy signing material or raw device reports.
set -euo pipefail
mkdir apks
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -1)
for module in androidApp baselineprofile; do
  mapfile -t files < <(find "$module/build/outputs/apk" -type f -name '*.apk')
  [[ ${#files[@]} == 1 ]] || { echo "Expected one APK from $module"; exit 1; }
  apk="apks/$module.apk"
  cp "${files[0]}" "$apk"
  "$tools/apksigner" verify "$apk"
done
test "$(apkanalyzer manifest application-id apks/androidApp.apk)" = app.memix
test "$(apkanalyzer manifest application-id apks/baselineprofile.apk)" = app.memix.baselineprofile
test "$(apkanalyzer manifest debuggable apks/androidApp.apk)" = false
apkanalyzer manifest print apks/androidApp.apk | grep 'profileable'
apkanalyzer manifest print apks/baselineprofile.apk | grep 'targetPackage="app.memix.baselineprofile"'
sha256sum androidApp/src/benchmarkRelease/assets/{effects-check.mp4,photo.png} > apks/fixtures.sha256
