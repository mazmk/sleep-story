#!/usr/bin/env bash
# Runs the tests on the connected device. If they fail or stall, prints what the device was doing.
set -uo pipefail

cd "$(dirname "$0")/../android"
timeout 8m ./gradlew :app:connectedDebugAndroidTest && exit 0
echo "Tests failed or stalled. End of the device log:"
timeout 30s adb logcat -d -t 600 | grep -E 'TestRunner|AndroidRuntime|ANR|offlinewellbeing|PowerManager' | tail -150
exit 1
