# Physical Android comparison for PR #40

P6-02b profiling only. The two SHA pins in the workflow and prepare.py identify main at 953da22 and the reviewed PR at 3b87fdc. A later change to either branch is outside this comparison. Changes to this workflow or its harness build both APK pairs on PRs without Google access. Only a manual run by the repository owner on main can submit work. No change to release packaging or the regular CI workflow.

## One-time setup in the browser

Use a separate Firebase Spark project with no production resources and **no linked billing account**. Never upgrade it to unblock a run. In Google Cloud Shell select the project and review these commands. Set PROJECT to the dedicated project ID.

```bash
set -e
NUMBER=$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')
gcloud services enable cloudbilling.googleapis.com --project="$PROJECT"
gcloud billing projects describe "$PROJECT" --format=json |
  jq -e '.billingEnabled == false and (.billingAccountName // "") == ""'
gcloud services enable iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com testing.googleapis.com toolresults.googleapis.com cloudresourcemanager.googleapis.com --project="$PROJECT"
SA=memix-ftl@$PROJECT.iam.gserviceaccount.com
gcloud iam service-accounts create memix-ftl --project="$PROJECT"
gcloud iam workload-identity-pools create memix-actions --location=global --project="$PROJECT"
gcloud iam workload-identity-pools providers create-oidc github --project="$PROJECT" --location=global --workload-identity-pool=memix-actions \
  --issuer-uri=https://token.actions.githubusercontent.com \
  --attribute-mapping='google.subject=assertion.sub,attribute.repository_id=assertion.repository_id' \
  --attribute-condition="assertion.repository_id=='1408922856' && assertion.repository_owner_id=='25358204' && assertion.actor_id=='25358204' && assertion.event_name=='workflow_dispatch' && assertion.ref=='refs/heads/main' && assertion.workflow_ref=='ahmadpahmiii/memix/.github/workflows/performance-benchmark.yml@refs/heads/main'"
gcloud iam service-accounts add-iam-policy-binding "$SA" --project="$PROJECT" --role=roles/iam.workloadIdentityUser \
  --member="principalSet://iam.googleapis.com/projects/$NUMBER/locations/global/workloadIdentityPools/memix-actions/attribute.repository_id/1408922856"
```

With owner approval only, grant the service account [the role required for the default Test Lab bucket](https://firebase.google.com/docs/test-lab/android/iam-permissions-reference). Editor is broad. Keep the project isolated and revoke this grant when finished.

```bash
gcloud projects add-iam-policy-binding "$PROJECT" --member="serviceAccount:$SA" --role=roles/editor --condition=None
```

In GitHub Settings → Secrets and variables → Actions → Variables, save FTL_PROJECT_ID and FTL_PROJECT_NUMBER. Use repository variables for these identifiers. No key file, signing secrets or production Firebase configuration are needed. Do not give PRs or additional workflows access to this identity.

## Run

1. After this workflow reaches the default branch, open Actions → Effects benchmark → Run workflow. Choose main and check. This checks project identity, billing and device catalog access without a device execution. Use a supported physical phone and API 31 or newer. The default is shiba on API 34. Use `gcloud firebase test android models list --project="$PROJECT"` if unavailable.
2. Confirm two available physical executions under the [daily project quota](https://firebase.google.com/docs/test-lab/usage-quotas-pricing). Select compare once. Each submission rechecks billing. An unknown or linked status stops the job. No retries or paid fallback. Cancelling GitHub Actions might leave a submitted matrix running. Review Test Lab before trying again.
3. Read the aggregate Actions summary. Find raw JSON and Perfetto files in the private Test Lab results under `memix/RUN_ID-ATTEMPT/{base,pr40}`. The [default bucket](https://firebase.google.com/docs/test-lab/reference/toolresults/rest/v1beta3/projects/initializeSettings) normally expires objects after 90 days. Temporary APK artifacts are public on this public repo for one day. Use only the generated fixture and CI placeholder config.
4. Remove the grant when no further comparisons are needed.

```bash
gcloud projects remove-iam-policy-binding "$PROJECT" --member="serviceAccount:$SA" --role=roles/editor --condition=None
```

## Scope of the numbers

The harness injects the same draw callbacks into two disposable checkouts. It opens the real effects-check scene with a generated 1080 × 1920 clip and photo. It uses full compilation and a fresh process per iteration. After allowing one second to settle, it issues the Effects intent, waits until the first three distinct Motion images draw, then issues the Retro intent. The two intervals end on Compose draws. They exclude input delivery and final display presentation. The frame overrun percentage covers the entire recorded journey, including opening the editor. This does not measure sustained scrolling, seek-to-presentation, export, thermal stability or iOS.

Review the traces before interpreting results. Ten samples cannot establish a stable tail percentile. The Android build fingerprint must match, although Test Lab can assign different physical units. Treat missing media, skipped steps, incomplete traces and unavailable devices as unknown. A successful comparison does not close the owner's phone criteria in P6-02b. Revisit the submission backend before [Test Lab shutdown](https://firebase.google.com/docs/test-lab/migrate-faq).
