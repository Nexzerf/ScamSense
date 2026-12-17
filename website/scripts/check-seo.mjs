// Verify the static files a crawler receives, without executing client JavaScript.
import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";

const read = (file) => readFileSync(new URL("../out/" + file, import.meta.url), "utf8");
const urls = [...read("sitemap.xml").matchAll(/<loc>([^<]+)<\/loc>/g)].map((m) => m[1]);
const llms = read("llms.txt");
const pages = readdirSync(new URL("../out/", import.meta.url), { recursive: true })
  .filter((path) => /^(?!404\/|_not-found\/)(.*\/)?index\.html$/.test(path));
assert(urls.length && urls.length === pages.length, "Check exported pages against the sitemap");
const origin = new URL(urls[0]).origin;
assert(read("robots.txt").includes("Sitemap: " + origin + "/sitemap.xml"), "Missing sitemap in robots.txt");

const links = new Map();
const titles = new Set();
const descriptions = new Set();
for (const path of pages) {
  const html = read(path);
  const url = origin + "/" + path.replace(/index\.html$/, "");
  assert(!/<meta name="(?:robots|googlebot)" content="[^"]*\b(?:noindex|nofollow|none)\b/i.test(html), path + " blocks indexing or link discovery");
  links.set(url, [...html.matchAll(/<a\b[^>]*\bhref="(\/[^"]*)"/g)]
    .map((match) => new URL(match[1], origin).href.split(/[?#]/)[0])
    .filter((href) => urls.includes(href)));
  assert(urls.includes(url), path + " missing from sitemap");
  assert(llms.includes("(" + url + ")"), path + " missing from llms.txt");
  assert(html.includes(`rel="canonical" href="${url}"`), path + " canonical mismatch");
  assert(html.includes(`property="og:url" content="${url}"`), path + " Open Graph URL mismatch");
  assert.equal(html.match(/<h1\b/g)?.length, 1, path + " needs one main heading");
  const title = html.match(/<title>([^<]+)<\/title>/)?.[1];
  const description = html.match(/<meta name="description" content="([^"]+)"/)?.[1];
  assert(title && !titles.has(title), path + " needs a unique title");
  assert(description && !descriptions.has(description), path + " needs a unique description");
  titles.add(title);
  descriptions.add(description);

  const graph = [...html.matchAll(/<script type="application\/ld\+json">([^<]+)<\/script>/g)]
    .flatMap((m) => JSON.parse(m[1])["@graph"]);
  assert(graph.some((node) => node.url === url), path + " missing structured page data");
  for (const node of graph) {
    if (node["@type"] === "FAQPage") {
      assert(html.includes(`id="${new URL(node["@id"]).hash.slice(1)}"`), path + " broken FAQ anchor");
    }
    if (node["@type"] === "Article") {
      assert(node.author?.length && node.citation?.length && node.dateModified, path + " missing attribution");
    }
  }
}
// Every page should be reachable from the homepage through real HTML links.
const reachable = new Set([origin + "/"]);
for (const url of reachable) {
  for (const target of links.get(url) ?? []) reachable.add(target);
}
for (const url of urls) assert(reachable.has(url), "No crawlable path to " + url);
console.log(`SEO: verified ${pages.length} static pages`);
