#!/usr/bin/env bash
# Archives and exports a signed IPA. Expects the credentials in the environment; see
# docs/release-process.md. Runs only on a disposable CI machine.
set -euo pipefail

output=$1
keychain="$RUNNER_TEMP/signing.keychain-db"
profiles="$HOME/Library/Developer/Xcode/UserData/Provisioning Profiles"
cleanup() {
  security delete-keychain "$keychain" 2>/dev/null || true
  rm -f "$RUNNER_TEMP/certificate.p12"
}
trap cleanup EXIT

keychain_password=$(uuidgen)
echo "$CERTIFICATE" | base64 -D > "$RUNNER_TEMP/certificate.p12"
security create-keychain -p "$keychain_password" "$keychain"
security set-keychain-settings -lut 3600 "$keychain"
security unlock-keychain -p "$keychain_password" "$keychain"
security import "$RUNNER_TEMP/certificate.p12" -P "$CERTIFICATE_PASSWORD" -T /usr/bin/codesign -k "$keychain"
security set-key-partition-list -S apple-tool:,apple: -s -k "$keychain_password" "$keychain" > /dev/null
security list-keychains -d user -s "$keychain"

install_profile() { # base64 content; prints the profile name
  local plist uuid
  mkdir -p "$profiles"
  echo "$1" | base64 -D > "$RUNNER_TEMP/profile"
  plist=$(security cms -D -i "$RUNNER_TEMP/profile")
  uuid=$(/usr/libexec/PlistBuddy -c 'Print UUID' /dev/stdin <<< "$plist")
  mv "$RUNNER_TEMP/profile" "$profiles/$uuid.mobileprovision"
  /usr/libexec/PlistBuddy -c 'Print Name' /dev/stdin <<< "$plist"
}
app_profile=$(install_profile "$APP_PROFILE_FILE")
report_profile=$(install_profile "$REPORT_PROFILE_FILE")

archive="$RUNNER_TEMP/OfflineWellbeing.xcarchive"
xcodebuild archive -project ios/OfflineWellbeing.xcodeproj -scheme OfflineWellbeing \
  -destination 'generic/platform=iOS' -archivePath "$archive" \
  MARKETING_VERSION="$VERSION_NAME" CURRENT_PROJECT_VERSION="$VERSION_CODE" \
  CODE_SIGN_STYLE=Manual CODE_SIGN_IDENTITY='Apple Distribution' DEVELOPMENT_TEAM="$TEAM_ID" \
  APP_PROFILE="$app_profile" REPORT_PROFILE="$report_profile"

options="$RUNNER_TEMP/export.plist"
cat > "$options" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>method</key><string>$EXPORT_METHOD</string>
  <key>destination</key><string>export</string>
  <key>signingStyle</key><string>manual</string>
  <key>teamID</key><string>$TEAM_ID</string>
  <key>provisioningProfiles</key><dict>
    <key>com.offlinewellbeing.app</key><string>$app_profile</string>
    <key>com.offlinewellbeing.app.ActivityReport</key><string>$report_profile</string>
  </dict>
</dict></plist>
PLIST
xcodebuild -exportArchive -archivePath "$archive" -exportOptionsPlist "$options" -exportPath "$RUNNER_TEMP/export"
mkdir -p "$output"
cp "$RUNNER_TEMP"/export/*.ipa "$output/offline-wellbeing-$VERSION_NAME-ios.ipa"
