#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
IOS_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
DIST_DIR="$IOS_DIR/dist"
BUILD_DIR="$IOS_DIR/build"
APP_NAME="SubTrack"
VERSION="1.1"
IPA_PATH="$DIST_DIR/${APP_NAME}-${VERSION}-iOS.ipa"

echo "==> Generating Xcode project via XcodeGen..."
cd "$IOS_DIR"
xcodegen generate

echo "==> Verifying iOS Simulator build..."
xcodebuild \
  -project "$IOS_DIR/${APP_NAME}.xcodeproj" \
  -scheme "$APP_NAME" \
  -configuration Debug \
  -sdk iphonesimulator \
  -destination "generic/platform=iOS Simulator" \
  CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO \
  CODE_SIGN_IDENTITY="" \
  build \
  -quiet

echo "==> Building unsigned Release for iPhone (iphoneos)..."
rm -rf "$BUILD_DIR/Release-iphoneos"
xcodebuild \
  -project "$IOS_DIR/${APP_NAME}.xcodeproj" \
  -scheme "$APP_NAME" \
  -configuration Release \
  -sdk iphoneos \
  -destination "generic/platform=iOS" \
  CONFIGURATION_BUILD_DIR="$BUILD_DIR/Release-iphoneos" \
  CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO \
  CODE_SIGN_IDENTITY="" \
  AD_HOC_CODE_SIGNING_ALLOWED=NO \
  build \
  -quiet

APP_BUNDLE="$BUILD_DIR/Release-iphoneos/${APP_NAME}.app"
if [[ ! -d "$APP_BUNDLE" ]]; then
  echo "ERROR: ${APP_BUNDLE} was not produced" >&2
  exit 1
fi

echo "==> Packaging ${IPA_PATH}..."
rm -rf "$DIST_DIR"
mkdir -p "$DIST_DIR/Payload"
cp -R "$APP_BUNDLE" "$DIST_DIR/Payload/${APP_NAME}.app"

cd "$DIST_DIR"
rm -f "$IPA_PATH"
zip -qry "$IPA_PATH" Payload
rm -rf "$DIST_DIR/Payload"

echo "==> Done!"
ls -lh "$IPA_PATH"
