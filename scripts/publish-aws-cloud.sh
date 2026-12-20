#!/usr/bin/env bash
# Package the ARM64 release for one or more regional distribution buckets.
set -euo pipefail

if [[ "$#" -lt 2 ]]; then
  echo "Usage: $0 VERSION REGION [REGION ...]" >&2
  exit 2
fi

version="$1"
shift
: "${S3_BUCKET:?S3_BUCKET must identify the source distribution bucket}"
if [[ ! "$version" =~ ^[a-zA-Z0-9][a-zA-Z0-9._+-]*$ ]]; then
  echo "Invalid release version" >&2
  exit 2
fi

for region in "$@"; do
  if [[ ! "$region" =~ ^[a-z]{2}(-[a-z]+)+-[0-9]+$ ]]; then
    echo "Invalid AWS region: $region" >&2
    exit 2
  fi
done

package_workdir="$(mktemp -d)"
trap 'rm -rf -- "$package_workdir"' EXIT
archive="formkiq-core-$version-arm64.zip"
aws s3 cp "s3://$S3_BUCKET/formkiq-core/arm64/$archive" "$package_workdir/$archive"
unzip -q "$package_workdir/$archive" -d "$package_workdir/unpacked"
cd "$package_workdir/unpacked"

assets=(vpc.yaml vpc-import.yaml)
if [[ "${PUBLISH_OPENSEARCH_BASTION:-false}" == "true" ]]; then
  assets+=(opensearch-bastion.yaml)
fi
for region in "$@"; do
  bucket="formkiq-core-distribution-$region"
  output_template="$package_workdir/template-$region.yaml"
  sam package --s3-prefix "$version" --s3-bucket "$bucket" \
    --template-file template.yaml --region "$region" --output-template-file "$output_template"
  aws s3 cp "$output_template" "s3://$bucket/$version/template.yaml" --region "$region"
  for asset in "${assets[@]}"; do
    aws s3 cp "$asset" "s3://$bucket/$version/$asset" --region "$region"
  done
  echo "Published arm64 template: s3://$bucket/$version/template.yaml"
done
