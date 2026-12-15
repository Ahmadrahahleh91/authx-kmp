#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
FIXTURE=$(find samples/catalog/shared/src/commonMain -name EmbeddedDemoFixture.kt)
"${KOTLINC:-kotlinc}" "$FIXTURE" scripts/EmbeddedDemoSmoke.kt -include-runtime -d "$TMP/demo.jar"
java -jar "$TMP/demo.jar" > "$TMP/fixture.cjs"
node "$TMP/fixture.cjs"
