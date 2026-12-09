# OnTumMai download site (โอนทำไม?)

Single-page, bilingual (TH default / EN) download site for the OnTumMai Android app.
Next.js (static export) + Tailwind CSS v4 + Framer Motion.

```bash
npm install
npm run dev        # http://localhost:3000
npm run build      # static site in out/ — upload that folder to any static host
```

Deployed on Vercel from this repository with Root Directory `website` (framework: Next.js).


## Publishing a new APK

The page reads version, file path, size and SHA-256 from `src/data/release.json`.
Never edit size or checksum by hand; run:

```bash
npm run release -- ../dist/OnTumMai-v1.40.0.apk 1.40.0
```

This copies the APK to `public/downloads/ontummai-v<version>.apk` (committed, so the
Vercel build serves it; git stores it once even with the copy in `dist/`) and records its
real size and SHA-256. Remove the previous version's file from `public/downloads/`. Until it has been run, the page hides the size and
checksum and shows "file coming soon". Then `npm run build`.

`release.json` also holds `minAndroid` (shown in Requirements) and `contactEmail`
(the footer shows it only when set).

## Where things are

| What | File |
|---|---|
| All copy, Thai | `src/i18n/th.json` (source of truth) |
| All copy, English | `src/i18n/en.json` (type-checked against the Thai keys) |
| Team / advisors | `src/data/team.ts` |
| Hero illustration (inline SVG) | `src/components/Grandma.tsx` |
| Colours, type scale, motion | `src/app/globals.css` |

Design rules kept in code: 18px root (body never below 18px), tap targets ≥ 48px,
amber `#F5A524` only on scam-alert UI, all motion off under `prefers-reduced-motion`.
