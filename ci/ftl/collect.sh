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
# Use the same SDK build-tools as apksigner. The runner has no apkanalyzer on PATH.
aapt="$tools/aapt2"
test "$("$aapt" dump packagename apks/androidApp.apk)" = app.memix
app=$("$aapt" dump xmltree --file AndroidManifest.xml apks/androidApp.apk)
awk '
  /E: / { profile = ($2 == "profileable") }
  /:debuggable\([^)]*\)=true/ { debug = 1 }
  profile && /:shell\([^)]*\)=true/ { shell = 1 }
  profile && /:enabled\([^)]*\)=false/ { disabled = 1 }
  END { exit (debug || disabled || !shell) }
' <<< "$app" || { echo "Expected a non-debuggable app with shell profiling enabled"; exit 1; }

runner=$("$aapt" dump packagename apks/baselineprofile.apk)
test "$runner" = app.memix.baselineprofile
instrumentation=$("$aapt" dump xmltree --file AndroidManifest.xml apks/baselineprofile.apk)
grep -Eq ':targetPackage\([^)]*\)="app\.memix\.baselineprofile"' <<< "$instrumentation"
sha256sum androidApp/src/benchmarkRelease/assets/{effects-check.mp4,photo.png} > apks/fixtures.sha256
