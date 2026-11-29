#!/bin/sh
# Bundles the plugin into code.js (Figma loads a single file) and zips it for sharing.
set -e
cd "$(dirname "$0")"
cat src/icons.js src/logo.js src/main.js > code.js
rm -f OnTumMai-Figma-Plugin.zip
mkdir -p dist && rm -rf dist/OnTumMai-Figma-Plugin && mkdir dist/OnTumMai-Figma-Plugin
cp manifest.json code.js README.md dist/OnTumMai-Figma-Plugin/
(cd dist && rm -f OnTumMai-Figma-Plugin.zip && zip -qr OnTumMai-Figma-Plugin.zip OnTumMai-Figma-Plugin)
echo "built dist/OnTumMai-Figma-Plugin.zip"
