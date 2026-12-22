#!/usr/bin/env bash
# Fails unless the finished APK asks for exactly the permissions we expect. Above all, no network.
set -euo pipefail

apk=$1
aapt2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
actual=$("$aapt2" dump permissions "$apk" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" | sort)
expected=$(sort <<'LIST'
android.permission.FOREGROUND_SERVICE
android.permission.PACKAGE_USAGE_STATS
android.permission.RECEIVE_BOOT_COMPLETED
android.permission.WAKE_LOCK
com.offlinewellbeing.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
LIST
)
diff <(echo "$expected") <(echo "$actual") || { echo "Permissions changed (expected on the left)"; exit 1; }
echo "Permissions are as expected; the app cannot use a network"
