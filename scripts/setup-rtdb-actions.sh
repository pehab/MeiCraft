#!/usr/bin/env bash
# Run once as the project administrator in Google Cloud Shell.
set -euo pipefail
project=meicraft-be298
number=553032246447
pool=meicraft-actions
sa=meicraft-rules
email="$sa@$project.iam.gserviceaccount.com"
repo=1433102768
condition="assertion.repository_id=='$repo' && assertion.repository_owner_id=='65153752' && assertion.ref=='refs/heads/main' && assertion.event_name=='push' && assertion.workflow_ref=='pehab/MeiCraft/.github/workflows/android.yml@refs/heads/main'"
[[ $(gcloud projects describe "$project" --format='value(projectNumber)') == "$number" ]]
gcloud services enable iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com --project="$project"
iam=(gcloud iam workload-identity-pools)
args=(--project="$project" --location=global)
# Dedicated pool. Refuse to trust any existing third-party provider.
if ! "${iam[@]}" describe "$pool" "${args[@]}" >/dev/null 2>&1; then
  "${iam[@]}" create "$pool" "${args[@]}" --display-name='MeiCraft GitHub Actions'
fi
# IAM may acknowledge creation before the pool is visible to providers.list.
errors=$(mktemp)
trap 'rm -f "$errors"' EXIT
for delay in 5 10 15 30 60 60 60 60 0; do
  if providers=$("${iam[@]}" providers list "${args[@]}" --workload-identity-pool="$pool" --format='value(name)' 2>"$errors"); then
    break
  fi
  if (( delay == 0 )) || ! grep -q 'NOT_FOUND' "$errors"; then
    cat "$errors" >&2
    exit 1
  fi
  echo "Google IAM kennt den Pool noch nicht. Neuer Versuch in ${delay}s …" >&2
  sleep "$delay"
done
if [[ -n "$providers" && "$providers" != "projects/$number/locations/global/workloadIdentityPools/$pool/providers/github" ]]; then
  echo "Unerwarteter Anbieter im Pool. Einrichtung abgebrochen." >&2
  exit 1
fi
verb=create-oidc
if [[ -n "$providers" ]]; then verb=update-oidc; fi
"${iam[@]}" providers "$verb" github "${args[@]}" --workload-identity-pool="$pool" \
  --issuer-uri=https://token.actions.githubusercontent.com \
  --attribute-mapping='google.subject=assertion.sub,attribute.repository_id=assertion.repository_id' \
  --attribute-condition="$condition"
if ! gcloud iam service-accounts describe "$email" --project="$project" >/dev/null 2>&1; then
  gcloud iam service-accounts create "$sa" --project="$project" --display-name='MeiCraft RTDB rules'
fi
gcloud iam service-accounts add-iam-policy-binding "$email" --project="$project" \
  --member="principalSet://iam.googleapis.com/projects/$number/locations/global/workloadIdentityPools/$pool/attribute.repository_id/$repo" \
  --role=roles/iam.workloadIdentityUser --condition=None
gcloud projects add-iam-policy-binding "$project" --member="serviceAccount:$email" \
  --role=roles/firebasedatabase.admin --condition=None
echo 'MeiCraft eingerichtet. Die IAM-Änderungen können einige Minuten dauern.'
