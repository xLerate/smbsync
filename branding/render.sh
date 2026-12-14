#!/usr/bin/env bash
# Renders the store images and legacy launcher PNGs from the SVGs in this directory.
# Needs rsvg-convert (librsvg2-bin) or Inkscape, plus ImageMagick for the opaque feature graphic.
set -euo pipefail
cd "$(dirname "$0")"
root=..
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

render() { # svg width height png
  if command -v rsvg-convert >/dev/null; then rsvg-convert -w "$2" -h "$3" -o "$4" "$1"
  else inkscape "$1" -w "$2" -h "$3" -o "$4" >/dev/null 2>&1; fi
}

glyph=$(sed -n '/<g id="glyph"/,/<\/g>/p' icon-foreground.svg)
color=$(grep -o 'fill="#[0-9A-Fa-f]*"' icon-background.svg | head -1 | cut -d'"' -f2)

# Legacy icons (API < 26) and the store icon: the adaptive layers cropped to the visible 72 dp.
composite() { # shape-element out.svg
  cat > "$2" <<SVG
<svg xmlns="http://www.w3.org/2000/svg" width="72" height="72" viewBox="18 18 72 72">
  $1
  $glyph
</svg>
SVG
}
composite "<rect x=\"18\" y=\"18\" width=\"72\" height=\"72\" fill=\"$color\"/>" "$tmp/square.svg"
composite "<rect x=\"20\" y=\"20\" width=\"68\" height=\"68\" rx=\"14\" fill=\"$color\"/>" "$tmp/legacy.svg"
composite "<circle cx=\"54\" cy=\"54\" r=\"34\" fill=\"$color\"/>" "$tmp/round.svg"

images=$root/fastlane/metadata/android/en-US/images
mkdir -p "$images"
render "$tmp/square.svg" 512 512 "$images/icon.png"
render feature-graphic.svg 1024 500 "$tmp/feature.png"
magick "$tmp/feature.png" -background "$color" -alpha remove -alpha off "$images/featureGraphic.png"

for d in mdpi:48 hdpi:72 xhdpi:96 xxhdpi:144 xxxhdpi:192; do
  dir=$root/app/src/main/res/mipmap-${d%%:*}
  render "$tmp/legacy.svg" "${d##*:}" "${d##*:}" "$dir/ic_launcher.png"
  render "$tmp/round.svg" "${d##*:}" "${d##*:}" "$dir/ic_launcher_round.png"
done
echo "rendered $images/{icon,featureGraphic}.png and legacy mipmaps"
