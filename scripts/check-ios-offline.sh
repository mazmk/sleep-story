#!/usr/bin/env bash
# Fails if iOS code uses a networking API. iOS has no permission that would prevent it.
set -euo pipefail

cd "$(dirname "$0")/../ios"
if grep -rnE --include='*.swift' 'URLSession|URLRequest|NSURLConnection|WebKit|WKWebView|import Network|CFNetwork|CFSocket|CloudKit|NSUbiquitous|AsyncImage' .; then
  echo "Networking is not allowed in this app"
  exit 1
fi
if grep -n 'XCRemoteSwiftPackageReference' OfflineWellbeing.xcodeproj/project.pbxproj; then
  echo "Third-party packages are not allowed in this app"
  exit 1
fi
echo "No networking code or third-party packages"
