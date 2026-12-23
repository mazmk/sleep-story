#!/usr/bin/env bash
# Builds an IPA for real devices without signing it. It needs no Apple account, but must be signed
# before an iPhone accepts it.
# Usage: VERSION_NAME=1.2.3 VERSION_CODE=1002003 build-unsigned-ipa.sh OUTPUT_DIRECTORY
set -euo pipefail

mkdir -p "$1"
output=$(cd "$1" && pwd)
cd "$(dirname "$0")/.."
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

xcodebuild archive -project ios/SleepStory.xcodeproj -scheme SleepStory \
  -destination 'generic/platform=iOS' -archivePath "$work/SleepStory.xcarchive" \
  MARKETING_VERSION="$VERSION_NAME" CURRENT_PROJECT_VERSION="$VERSION_CODE" CODE_SIGNING_ALLOWED=NO

# An IPA is a ZIP archive with the app inside a Payload folder.
mkdir "$work/Payload"
mv "$work/SleepStory.xcarchive/Products/Applications/SleepStory.app" "$work/Payload/"
app="$work/Payload/SleepStory.app"

platform=$(xcrun vtool -show-build "$app/SleepStory" | awk '$1 == "platform" { print $2 }')
if [ "$platform" != IOS ]; then
  echo "Expected a build for iOS devices, got: $platform" >&2
  exit 1
fi
if [ ! -d "$app/Extensions/ActivityReport.appex" ]; then
  echo "The Screen Time report extension is missing" >&2
  exit 1
fi
signing=$(find "$app" -name _CodeSignature -o -name embedded.mobileprovision)
if [ -n "$signing" ]; then
  echo "Expected no signing files, found: $signing" >&2
  exit 1
fi

ipa="$output/sleep-story-$VERSION_NAME-ios-unsigned.ipa"
rm -f "$ipa"
ditto -c -k --norsrc --keepParent "$work/Payload" "$ipa"
unzip -tq "$ipa"
