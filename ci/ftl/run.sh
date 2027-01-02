#!/usr/bin/env bash
# Only the owner-triggered main workflow can assume the dedicated Test Lab identity.
set -euo pipefail
[[ $PROJECT =~ ^[a-z][a-z0-9-]{4,28}[a-z0-9]$ && $NUMBER =~ ^[0-9]+$ ]]
[[ $MODEL =~ ^[A-Za-z0-9][A-Za-z0-9_.-]*$ && $API =~ ^[0-9]{2}$ && $API -ge 31 ]]
[[ $MODE == check || $MODE == compare ]]
export CLOUDSDK_CORE_PROJECT="$PROJECT"
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

require_unlinked_project() {
  gcloud billing projects describe "$PROJECT" --format=json |
    jq -e --arg project "$PROJECT" '.projectId == $project and .billingEnabled == false
      and (.billingAccountName // "") == ""' >/dev/null || {
        echo 'Billing linked or unverified. Stopping before submission.' >&2
        exit 1
      }
}

require_unlinked_project
test "$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')" = "$NUMBER"
gcloud firebase test android models describe "$MODEL" --format=json |
  jq -e --arg api "$API" '.form == "PHYSICAL" and (.supportedVersionIds | index($api) != null)' >/dev/null ||
  { echo 'Select a physical model and supported API level.' >&2; exit 1; }
echo "Billing unlinked. Physical model $MODEL, API $API." >> "$GITHUB_STEP_SUMMARY"
[[ $MODE == compare ]] || exit 0

default_bucket() {
  local bucket
  bucket=$(gcloud auth print-access-token | sed 's/^/Authorization: Bearer /' |
    curl -fsS -H @- "https://toolresults.googleapis.com/toolresults/v1beta3/projects/$PROJECT/settings" |
    jq -er '.defaultBucket') || return 1
  [[ $bucket =~ ^[a-z0-9][a-z0-9._-]+$ ]] || return 1
  printf '%s' "$bucket"
}

# Best effort only. Never copy names, paths, messages or stack traces into the public job.
junit_counts() {
  local bucket prefix object
  bucket=$(default_bucket) || return 1
  prefix="gs://$bucket/$1/"
  object=$(gcloud storage ls "$prefix**" | grep -E '/test_result_[0-9]+[.]xml$') || return 1
  # Require one report in this run. Reject wildcards, multiple matches and unexpected object names.
  [[ $object == "$prefix"* && ${object#"$prefix"} =~ ^[a-zA-Z0-9_./-]+$ ]] || return 1
  gcloud storage cat -- "$object" | python3 ci/ftl/junit_counts.py
}

cmp packages/effects-{base,pr40}/fixtures.sha256
for label in base pr40; do
  dir="packages/effects-$label"
  output="memix/$GITHUB_RUN_ID-$GITHUB_RUN_ATTEMPT/$label"
  require_unlinked_project
  gcloud firebase test android run --type=instrumentation \
    --app="$dir/androidApp.apk" --test="$dir/baselineprofile.apk" \
    --device="model=$MODEL,version=$API,locale=en,orientation=portrait" \
    --test-targets="class app.memix.baselineprofile.EffectsBenchmark" \
    --environment-variables=androidx.benchmark.output.enable=true \
    --no-auto-google-login --no-record-video --no-performance-metrics --no-use-orchestrator \
    --num-flaky-test-attempts=0 --timeout=8m --results-dir="$output" \
    --directories-to-pull=/sdcard/Android/media/app.memix.baselineprofile >/dev/null 2>&1 || {
      rc=$?
      # Never expose raw CLI output or replace the original exit status with a diagnostic failure.
      counts=$(junit_counts "$output" 2>/dev/null) || counts="JUnit counts unavailable."
      printf 'Test Lab %s failed (exit %d). %s See private Test Lab results.\n' "$label" "$rc" "$counts" |
        tee -a "$GITHUB_STEP_SUMMARY" >&2 || true
      exit "$rc"
    }

  # Keep raw captures, logs and device metadata in Test Lab. Pass auth to curl via stdin.
  bucket=$(default_bucket)
  gcloud storage ls "gs://$bucket/$output/**" > "$label.objects"
  test "$(grep -c -- '-benchmarkData.json$' "$label.objects")" -eq 1
  test "$(grep -c '\.perfetto-trace$' "$label.objects")" -ge 10
  gcloud storage cat "$(grep -- '-benchmarkData.json$' "$label.objects")" > "$label.json"
  # Don't spend the next execution if the first run did not produce usable samples.
  python3 ci/ftl/report.py "$API" "$label.json"
done
python3 ci/ftl/report.py "$API" base.json pr40.json | tee -a "$GITHUB_STEP_SUMMARY"
