#!/bin/sh
# Bundles the plugin into code.js (Figma loads a single file) and zips it for sharing.
set -e
cd "$(dirname "$0")"
cat src/icons.js src/main.js > code.js
rm -f ScamSense-Figma-Plugin.zip
mkdir -p dist && rm -rf dist/ScamSense-Figma-Plugin && mkdir dist/ScamSense-Figma-Plugin
cp manifest.json code.js README.md dist/ScamSense-Figma-Plugin/
(cd dist && rm -f ScamSense-Figma-Plugin.zip && zip -qr ScamSense-Figma-Plugin.zip ScamSense-Figma-Plugin)
echo "built dist/ScamSense-Figma-Plugin.zip"
