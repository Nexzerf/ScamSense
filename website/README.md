# OnTumMai download site (โอนทำไม?)

Bilingual (TH default / EN) download site for the OnTumMai Android app.
Next.js (static export) + Tailwind CSS v4 + Framer Motion.

```bash
npm install
npm run dev        # http://localhost:3000
npm run build      # static site in out/ — upload that folder to any static host
```

Deployed on Vercel from this repository with Root Directory `website` (framework: Next.js).


## Publishing a new APK

Every published version is listed in `src/data/versions.json`, newest first. The home
page always offers the newest one; `/versions/` lists them all with their "what's new"
notes and files, so people on an older build can see what changed and how to update.
Never edit size or checksum by hand; run:

```bash
npm run release -- ../dist/OnTumMai-v1.41.0.apk 1.41.0
```

This copies the APK to `public/downloads/ontummai-v<version>.apk` (committed, so the
Vercel build serves it) and adds or updates that version in `versions.json` with its real
size and SHA-256. A new version starts with empty notes: write them in Thai and English
(`notes.th`, `notes.en`) before you build. Older files stay, so they remain downloadable.

`release.json` holds site-wide facts: `minAndroid` (shown in Requirements),
`contactEmail` (the footer shows it only when set) and `sameKeySince`, the first version
signed with the current key. Versions from there on install over each other; the
versions page tells people on anything older to uninstall first. When the signing key
changes (for example, the first build signed with the release keystore), set it to
that version.

## Where things are

| What | File |
|---|---|
| All copy, Thai | `src/i18n/th.json` (source of truth) |
| All copy, English | `src/i18n/en.json` (type-checked against the Thai keys) |
| Versions, release notes | `src/data/versions.json` |
| Team / advisors / major | `src/data/team.ts` |
| Version history page | `src/components/VersionsView.tsx` |
| Articles (Thai only): text, dates and sources | `src/data/articles.ts` (pages: `src/components/Articles.tsx`, share images: `public/og/article-*.png`) |
| Hero illustration (inline SVG) | `src/components/Grandma.tsx` |
| Colours, type scale, motion | `src/app/globals.css` |
| Site address (canonical, sitemap, share links) | `src/data/site.ts` or `NEXT_PUBLIC_SITE_URL` |
| Page titles, descriptions, keywords (SEO) | `meta` in `src/i18n/th.json` / `en.json` |
| robots.txt, sitemap.xml | `src/app/robots.ts`, `src/app/sitemap.ts` |
| Share preview image (1200×630) | `src/app/opengraph-image.png` |
| Share image of the message check page (1200×630) | `public/og/check.png` |
| Plain summary for AI assistants (`/llms.txt`), built from the page text | `src/app/llms.txt/route.ts` |
| IndexNow key (Bing); `npm run indexnow` after a deploy asks Bing to recrawl the sitemap | `public/<key>.txt`, `scripts/indexnow.mjs` |
| Structured data for Google (app, FAQ) | `src/components/StructuredData.tsx` |

Design rules kept in code: 18px root (body never below 18px), tap targets ≥ 48px,
amber `#F5A524` only on scam-alert UI, all motion off under `prefers-reduced-motion`.

## Search and answer engine checks

Every `npm run build` runs `scripts/check-seo.mjs` after static export and CSP generation.
Run `node scripts/check-seo.mjs` to check an existing export. The checks target
Next.js's generated HTML format. Recheck the tag matchers after Next.js upgrades.

- Give each public page a unique title, description and one descriptive H1.
  Keep its canonical URL, Open Graph URL, sitemap, structured data and
  `llms.txt` entry consistent. Link to it from a relevant page.
- Put the direct answer, scope and limitations in visible HTML. Attribute
  claims to named sources. For test results, state the sample size, model
  version and false positives. Update article dates when content changes.
- Keep the Thai static page as canonical while English is a client-side
  preference. Add reciprocal hreflang links only with separate crawlable
  translations.
- Check the rendered page with JavaScript off. Verify article citations
  and JSON-LD against the visible facts. After an approved deployment,
  use Search Console URL Inspection to confirm the indexed canonical URL.
