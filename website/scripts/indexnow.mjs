// Tells Bing (and the other IndexNow engines: Yandex, Naver, Seznam) that the site's pages changed,
// so they recrawl now instead of waiting. Run after a production deploy: `npm run indexnow`.
// The key is public on purpose: the engines check that https://<site>/<key>.txt holds it.
import { readdirSync } from "node:fs";

const site = (process.env.NEXT_PUBLIC_SITE_URL ?? "https://ontummai.pncs.space").replace(/\/$/, "");
const file = readdirSync(new URL("../public/", import.meta.url)).find((f) => /^[0-9a-f]{32}\.txt$/.test(f));
if (!file) throw new Error("No IndexNow key file (32 hex characters + .txt) in public/");
const key = file.slice(0, -4);

// Submit what the live sitemap lists, so only pages that are really deployed go out.
const xml = await (await fetch(`${site}/sitemap.xml`)).text();
const urlList = [...xml.matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1]);
if (!urlList.length) throw new Error(`No URLs in ${site}/sitemap.xml`);

const res = await fetch("https://api.indexnow.org/indexnow", {
  method: "POST",
  headers: { "Content-Type": "application/json; charset=utf-8" },
  body: JSON.stringify({ host: new URL(site).host, key, keyLocation: `${site}/${file}`, urlList }),
});
// 200 and 202 both mean accepted; 403 means the key file isn't live yet.
console.log(`IndexNow: ${res.status} ${res.statusText} for ${urlList.length} URLs`);
if (!res.ok) process.exit(1);
