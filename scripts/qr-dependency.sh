#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
QR_JAR=build/dependencies/zxing-core-3.6.0.jar
QR_SHA=79f35eddfe9d72b3a0c84324a712d6fd4c14263e34cff15cb2ab1f3fad6e5392
mkdir -p build/dependencies
if ! printf '%s  %s\n' "$QR_SHA" "$QR_JAR" | sha256sum --check --status 2>/dev/null; then
 # An overloaded Maven Central runner may receive HTTP 429. Both endpoints
 # must provide exactly the same pinned artifact before it can enter the build.
 path=com/google/zxing/core/3.6.0/core-3.6.0.jar
 for base in https://repo.maven.apache.org/maven2 https://maven-central.storage-download.googleapis.com/maven2; do
  if curl --fail --location --retry 2 --connect-timeout 20 --max-time 120 "$base/$path" -o "$QR_JAR.download"; then
   break
  fi
 done
 printf '%s  %s\n' "$QR_SHA" "$QR_JAR.download" | sha256sum --check --status
 mv "$QR_JAR.download" "$QR_JAR"
fi
