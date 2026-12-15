#!/usr/bin/env bash
# Refresh the console include without repackaging the rest of the release.
set -euo pipefail

fail() { echo "$*" >&2; exit 1; }
[[ "$CORE_VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fail "Expected Core version X.Y.Z"
regions=$(yq -r '."on".workflow_dispatch.inputs.aws-region.options[] | select(. != "all")' \
  .github/workflows/refresh-console.yml)
[[ -n "$regions" ]] || fail "Missing deployment regions"
if [[ "$TARGET_REGION" != all ]]; then
  [[ "$TARGET_REGION" =~ ^[a-z0-9-]+$ ]] && grep -Fxq -- "$TARGET_REGION" <<< "$regions" \
    || fail "Unknown region"
  regions=$TARGET_REGION
fi

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
base="https://artifacts.formkiq.com/formkiq-core/$CORE_VERSION/console"
for file in catalog.json console-config.json; do
  curl -fsS --retry 3 --max-time 30 --max-filesize 65536 "$base/$file" > "$tmp/$file"
done
version=$(jq -ser --arg core "$CORE_VERSION" --slurpfile cfg "$tmp/console-config.json" '
  select(length == 1) | .[0]
  | select(.coreVersion == $core and (.version | test("^[0-9]+\\.[0-9]+\\.[0-9]+\\z")))
  | "v" + .version
  | select($cfg == [{ConsoleConfig: {Current: {Version: .}}}])
' "$tmp/catalog.json") || fail "Invalid or inconsistent console release"

root="$CORE_VERSION/template.yaml"
key="$CORE_VERSION/console/$version/console-config.json"
get_object() {
  aws s3api get-object --region "$region" --bucket "$bucket" --key "$1" \
    --output json "$2" 2>"$tmp/error" || fail "$region: cannot read $1"
}

# Preflight every target. Change just the URI, preserving the rest of the YAML byte-for-byte.
while read -r region; do
  bucket="formkiq-core-distribution-$region"
  get_object "$root" "$tmp/root.yaml" > "$tmp/$region.json"
  location=$(yq -o=json '.' "$tmp/root.yaml" | jq -er --arg core "$CORE_VERSION" '
    select(.Outputs.FormKiQVersion.Value == $core)
    | select(.Resources.CoreConsole.Properties.Parameters.ConsoleVersion."Fn::FindInMap"
        == ["ConsoleConfig", "Current", "Version"])
    | .Mappings."Fn::Transform" | select(.Name == "AWS::Include") | .Parameters.Location
  ') || fail "$region: missing console include for Core $CORE_VERSION"
  [[ "$location" == "s3://$bucket/$CORE_VERSION/"* ]] || fail "$region: unexpected include location"
  get_object "${location#"s3://$bucket/"}" "$tmp/current.json" > /dev/null
  if jq -se 'length == 2 and .[0] == .[1]' "$tmp/current.json" "$tmp/console-config.json" > /dev/null; then
    echo "$region: already at $version"
    continue
  fi
  [[ "$location" != "s3://$bucket/$key" ]] || fail "$region: conflicting console config"
  jq -Rsje --arg old "$location" --arg new "s3://$bucket/$key" \
    'split($old) | select(length == 2) | join($new)' "$tmp/root.yaml" > "$tmp/$region.yaml" \
    || fail "$region: expected exactly one include URI"
  [[ $(yq -r '.Mappings."Fn::Transform".Parameters.Location' "$tmp/$region.yaml") == "s3://$bucket/$key" ]] \
    || fail "$region: could not update the console include"
done <<< "$regions"

# Stage all includes before switching any root. A previous partial run may have staged them.
while read -r region; do
  [[ -f "$tmp/$region.yaml" ]] || continue
  bucket="formkiq-core-distribution-$region"
  if ! aws s3api put-object --region "$region" --bucket "$bucket" --key "$key" \
    --body "$tmp/console-config.json" --content-type application/json --if-none-match '*' \
    > /dev/null 2>"$tmp/error"; then
    grep -Fq '(PreconditionFailed)' "$tmp/error" || fail "$region: could not stage console config"
    get_object "$key" "$tmp/existing.json" > /dev/null
    jq -se 'length == 2 and .[0] == .[1]' "$tmp/existing.json" "$tmp/console-config.json" \
      > /dev/null || fail "$region: conflicting console config"
  fi
done <<< "$regions"

while read -r region; do
  [[ -f "$tmp/$region.yaml" ]] || continue
  # Keep the root's headers and reject a concurrent deployment.
  headers=$(jq -ce '{ContentType, CacheControl, ContentDisposition, ContentEncoding,
    ContentLanguage, Metadata, IfMatch: .ETag} | with_entries(select(.value != null))
    | select(.IfMatch != null and .IfMatch != "")' "$tmp/$region.json")
  aws s3api put-object --region "$region" --bucket "formkiq-core-distribution-$region" \
    --key "$root" --body "$tmp/$region.yaml" --cli-input-json "$headers" \
    > /dev/null 2>"$tmp/error" || fail "$region: failed to update $root; check for concurrent changes"
  echo "$region: updated Core $CORE_VERSION to Console $version"
done <<< "$regions"
