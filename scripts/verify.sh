#!/usr/bin/env bash
set -euo pipefail

export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"

./gradlew :shared:verifySqlDelightMigration :shared:testAndroidHostTest :shared:iosSimulatorArm64Test
npm test --prefix web
npm test --prefix auth-service
npm test --prefix mcp

if [[ "${1:-}" == "--e2e" ]]; then
  ./gradlew :shared:wasmJsBrowserDistribution
  npm run test:e2e --prefix web
fi
