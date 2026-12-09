#!/usr/bin/env node
// Copies an APK into public/downloads/ and records its real size and SHA-256 in
// src/data/versions.json, so the page never shows a number that is out of step
// with the file it serves. The newest version is the one the site recommends;
// older entries stay listed on /versions/ with their own files.
//
//   npm run release -- <path/to/app.apk> <version> [YYYY-MM-DD]
//   npm run release -- ../dist/OnTumMai-v1.40.0.apk 1.40.0
//
// A new version starts with empty release notes: write them (Thai and English)
// in versions.json before publishing.
import { createHash } from "node:crypto";
import { copyFileSync, readFileSync, statSync, writeFileSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const [apk, version, date = new Date().toISOString().slice(0, 10)] = process.argv.slice(2);
if (!apk || !/^\d+\.\d+\.\d+$/.test(version ?? "")) {
  console.error("usage: npm run release -- <path/to/app.apk> <version, e.g. 1.41.0> [YYYY-MM-DD]");
  process.exit(1);
}
const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const fileName = `ontummai-v${version}.apk`;
const outDir = join(root, "public", "downloads");
mkdirSync(outDir, { recursive: true });
copyFileSync(apk, join(outDir, fileName));

const bytes = statSync(apk).size;
const sha256 = createHash("sha256").update(readFileSync(apk)).digest("hex");
const listPath = join(root, "src", "data", "versions.json");
const list = JSON.parse(readFileSync(listPath, "utf8"));
const old = list.find((v) => v.version === version);
const entry = {
  version,
  date: old?.date ?? date,
  file: `/downloads/${fileName}`,
  bytes,
  sha256,
  notes: old?.notes ?? { th: [], en: [] },
};
const num = (v) => v.split(".").map(Number);
const newestFirst = (a, b) => {
  const [x, y] = [num(a.version), num(b.version)];
  return y[0] - x[0] || y[1] - x[1] || y[2] - x[2];
};
const next = [...list.filter((v) => v.version !== version), entry].sort(newestFirst);
writeFileSync(listPath, JSON.stringify(next, null, 2) + "\n");
console.log(`${fileName}  ${(bytes / 1e6).toFixed(1)} MB  sha256 ${sha256}`);
if (!entry.notes.th.length) console.log(`→ write the "what's new" notes for ${version} in src/data/versions.json`);
