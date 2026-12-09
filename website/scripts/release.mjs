#!/usr/bin/env node
// Copies an APK into public/downloads/ and records its real size and SHA-256
// in src/data/release.json, so the page never shows a number that is out of step
// with the file it serves.
//
//   npm run release -- <path/to/app.apk> <version> [YYYY-MM-DD]
//   npm run release -- ../dist/OnTumMai-v1.40.0.apk 1.40.0
import { createHash } from "node:crypto";
import { copyFileSync, readFileSync, statSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const [apk, version, date = new Date().toISOString().slice(0, 10)] = process.argv.slice(2);
if (!apk || !version) {
  console.error("usage: npm run release -- <path/to/app.apk> <version> [YYYY-MM-DD]");
  process.exit(1);
}
const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const fileName = `ontummai-v${version}.apk`;
const outDir = join(root, "public", "downloads");
mkdirSync(outDir, { recursive: true });
copyFileSync(apk, join(outDir, fileName));

const bytes = statSync(apk).size;
const sha256 = createHash("sha256").update(readFileSync(apk)).digest("hex");
const releasePath = join(root, "src", "data", "release.json");
const prev = JSON.parse(readFileSync(releasePath, "utf8"));
const next = { ...prev, version, date, file: `/downloads/${fileName}`, bytes, sha256 };
writeFileSync(releasePath, JSON.stringify(next, null, 2) + "\n");
console.log(`${fileName}  ${(bytes / 1e6).toFixed(1)} MB  sha256 ${sha256}`);
