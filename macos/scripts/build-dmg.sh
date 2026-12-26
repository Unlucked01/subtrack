#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
MACOS_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
REPO_ROOT="$(cd "$MACOS_DIR/.." && pwd)"

VERSION="1.1"
DIST_DIR="$MACOS_DIR/dist"
APP_BUNDLE="$DIST_DIR/SubTrack.app"
DMG_PATH="$DIST_DIR/SubTrack-${VERSION}-macOS.dmg"
ICONSET_DIR="$DIST_DIR/AppIcon.iconset"
DMG_STAGING="$DIST_DIR/dmg-staging"

echo "==> Running Swift tests..."
(cd "$MACOS_DIR" && swift test)

echo "==> Building macOS release binary..."
(cd "$MACOS_DIR" && swift build -c release)
BIN_PATH="$MACOS_DIR/.build/release/SubTrack"

echo "==> Generating Forma AppIcon.icns..."
rm -rf "$APP_BUNDLE" "$ICONSET_DIR" "$DMG_STAGING" "$DMG_PATH"
mkdir -p "$ICONSET_DIR" "$APP_BUNDLE/Contents/MacOS" "$APP_BUNDLE/Contents/Resources/Fonts"

python3 - "$ICONSET_DIR" <<'PY'
import math, pathlib, sys
from PIL import Image, ImageDraw

out_dir = pathlib.Path(sys.argv[1])
bg = (0x17, 0x19, 0x1E, 255)
white = (255, 255, 255, 255)
emerald = (0x1E, 0x9A, 0x5F, 255)

def render_icon(size):
    scale = 4 if size <= 256 else 2
    S = size * scale
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    pad = int(round(S * 0.095))
    tile = S - 2 * pad
    corner = int(round(tile * 0.225))
    draw.rounded_rectangle([pad, pad, S - 1 - pad, S - 1 - pad], radius=corner, fill=bg)

    def pt(x, y):
        nx = (x - 18.0) / 72.0
        ny = (y - 18.0) / 72.0
        return (pad + nx * tile, pad + ny * tile)

    cx, cy = 54.0, 54.0
    radius = 19.0
    stroke = 5.2 / 72.0 * tile
    half_w = stroke / 2.0

    start_deg, end_deg = -6.0, 276.0
    steps = 360
    for i in range(steps + 1):
        ang = math.radians(start_deg + (end_deg - start_deg) * i / steps)
        px, py = pt(cx + radius * math.cos(ang), cy + radius * math.sin(ang))
        draw.ellipse([px - half_w, py - half_w, px + half_w, py + half_w], fill=white)

    dot_ang = math.radians(-45.0)
    dx, dy = pt(cx + radius * math.cos(dot_ang), cy + radius * math.sin(dot_ang))
    dr = 4.6 / 72.0 * tile
    draw.ellipse([dx - dr, dy - dr, dx + dr, dy + dr], fill=emerald)
    return img.resize((size, size), Image.Resampling.LANCZOS)

sizes = [
    ("icon_16x16.png", 16),
    ("icon_16x16@2x.png", 32),
    ("icon_32x32.png", 32),
    ("icon_32x32@2x.png", 64),
    ("icon_128x128.png", 128),
    ("icon_128x128@2x.png", 256),
    ("icon_256x256.png", 256),
    ("icon_256x256@2x.png", 512),
    ("icon_512x512.png", 512),
    ("icon_512x512@2x.png", 1024),
]
for name, px in sizes:
    render_icon(px).save(out_dir / name)
PY

iconutil -c icns "$ICONSET_DIR" -o "$APP_BUNDLE/Contents/Resources/AppIcon.icns"
rm -rf "$ICONSET_DIR"

echo "==> Assembling SubTrack.app..."
cp "$BIN_PATH" "$APP_BUNDLE/Contents/MacOS/SubTrack"
chmod +x "$APP_BUNDLE/Contents/MacOS/SubTrack"
cp "$MACOS_DIR/Resources/Info.plist" "$APP_BUNDLE/Contents/Info.plist"
cp "$REPO_ROOT/app/src/main/res/font/manrope_variable.ttf" "$APP_BUNDLE/Contents/Resources/Fonts/Manrope-Variable.ttf"

echo "==> Signing SubTrack.app (ad-hoc)..."
codesign --force --deep --sign - "$APP_BUNDLE"
codesign --verify --deep --strict "$APP_BUNDLE"

echo "==> Packaging SubTrack-${VERSION}-macOS.dmg..."
mkdir -p "$DMG_STAGING"
cp -R "$APP_BUNDLE" "$DMG_STAGING/SubTrack.app"
ln -s /Applications "$DMG_STAGING/Applications"
hdiutil create -volname "SubTrack" -srcfolder "$DMG_STAGING" -ov -format UDZO "$DMG_PATH"
rm -rf "$DMG_STAGING"

ls -lh "$DMG_PATH"
du -sh "$APP_BUNDLE"
echo "==> Done: $DMG_PATH"
