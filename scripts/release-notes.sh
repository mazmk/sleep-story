#!/usr/bin/env bash
# Writes release notes that match the files that were really built.
# Usage: release-notes.sh VERSION DIRECTORY
set -euo pipefail

version=$1 directory=$2
previous=$(git describe --tags --abbrev=0 --match 'v*' 2>/dev/null || true)

echo "Version $version, built from commit $(git rev-parse HEAD)."
echo
echo "## Files"
echo
for file in "$directory"/*; do
  name=$(basename "$file")
  case $name in
    *test-key.apk) echo "- \`$name\`: for testing on Android 6 or newer. It is signed with a temporary key, so uninstall the previous version first; that deletes its data." ;;
    *test-key.aab) echo "- \`$name\`: signed with a temporary key. Google Play will not accept it." ;;
    *.apk) echo "- \`$name\`: install directly on Android 6 or newer." ;;
    *.aab) echo "- \`$name\`: for uploading to Google Play." ;;
    *simulator-only.zip) echo "- \`$name\`: runs only in the iOS Simulator on a Mac. It cannot be installed on an iPhone." ;;
    *.ipa) echo "- \`$name\`: signed for the devices or channel its provisioning profile allows." ;;
  esac
done
echo
echo "This release is not published to Google Play or the App Store."
echo
echo "## Changes"
echo
git log --no-merges --format='- %s' ${previous:+"$previous"..}HEAD
