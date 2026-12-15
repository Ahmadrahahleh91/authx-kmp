#!/usr/bin/env bash
# Optional standalone check, independent of Gradle and Apple SDK.
set -euo pipefail
cd "$(dirname "$0")/.."
KOTLINC="${KOTLINC:-kotlinc}"
KOTLIN_LIB="${KOTLIN_LIB:-$(cd "$(dirname "$(command -v "$KOTLINC")")/../lib" && pwd)}"
COROUTINES_JAR="${COROUTINES_JAR:-$KOTLIN_LIB/kotlinx-coroutines-core-jvm.jar}"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
sources=()
while IFS= read -r f; do sources+=("$f"); done < <(find auth-core/src/commonMain auth-testing/src/commonMain auth-appauth/src/iosMain -name '*.kt')
"$KOTLINC" -Xexplicit-api=strict "${sources[@]}" -cp "$COROUTINES_JAR" -d "$TMP/core.jar"
"$KOTLINC" scripts/CoreSmoke.kt "$(find samples/catalog/shared/src/commonMain -name DuendeDemo.kt)" -cp "$TMP/core.jar:$COROUTINES_JAR" -include-runtime -d "$TMP/smoke.jar"
java -cp "$TMP/smoke.jar:$TMP/core.jar:$COROUTINES_JAR" CoreSmokeKt
