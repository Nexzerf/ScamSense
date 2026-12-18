/**
 * Post-build: add a strict Content-Security-Policy <meta> to every exported HTML page.
 *
 * Next's static export puts a few small inline <script>s in each page (the React payload), and their
 * text changes every build, so a fixed header can't allow them without 'unsafe-inline'. Instead this
 * hashes each page's own inline scripts and allows exactly those: an injected script won't run.
 * Directives a <meta> can't carry (frame-ancestors etc.) are sent as headers from vercel.json.
 */
import { createHash } from "node:crypto";
import { readdirSync, readFileSync, writeFileSync } from "node:fs";
import { join, sep } from "node:path";

// The message checker page also talks to the checking server (check-api/), and only that page.
const checkApi = JSON.parse(readFileSync(new URL("../src/data/check-api.json", import.meta.url), "utf8"));
const CHECK_ORIGIN = new URL(checkApi.url).origin;
const extraConnect = { [`check${sep}index.html`]: [CHECK_ORIGIN] };

const OUT = new URL("../out/", import.meta.url).pathname;
const pages = readdirSync(OUT, { recursive: true }).filter((f) => f.endsWith(".html"));

for (const page of pages) {
  const file = join(OUT, page);
  let html = readFileSync(file, "utf8");
  if (html.includes('http-equiv="Content-Security-Policy"')) continue;

  const hashes = new Set();
  for (const [, attrs, body] of html.matchAll(/<script\b([^>]*)>([\s\S]*?)<\/script>/g)) {
    if (/\bsrc=/.test(attrs) || /type="application\/ld\+json"/.test(attrs) || !body) continue;
    hashes.add(`'sha256-${createHash("sha256").update(body, "utf8").digest("base64")}'`);
  }

  const policy = [
    "default-src 'self'",
    `script-src 'self' ${[...hashes].join(" ")}`,
    "style-src 'self' 'unsafe-inline'", // style="" attributes from animations
    // The checker page shows the scan screenshot, which the checking server serves.
    `img-src 'self' data:${(extraConnect[page] ?? []).map((o) => ` ${o}`).join("")}`,
    "font-src 'self'",
    `connect-src 'self'${(extraConnect[page] ?? []).map((o) => ` ${o}`).join("")}`,
    "frame-src 'none'",
    "worker-src 'none'",
    "manifest-src 'self'",
    "object-src 'none'",
    "base-uri 'none'",
    "form-action 'none'",
    "upgrade-insecure-requests",
  ].join("; ");

  // Right after <meta charset>, before any script, so it covers all of them (and charset stays in the first 1 KB).
  const anchor = html.match(/<meta charSet="utf-8"\/>/i);
  if (!anchor) throw new Error(`csp: no <meta charset> in ${page}`);
  const at = anchor.index + anchor[0].length;
  html = `${html.slice(0, at)}<meta http-equiv="Content-Security-Policy" content="${policy}"/>${html.slice(at)}`;
  writeFileSync(file, html);
  console.log(`csp: ${page} (${hashes.size} inline scripts allowed by hash)`);
}
