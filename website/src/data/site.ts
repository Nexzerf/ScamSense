/**
 * The site's public address. Used for canonical links, the sitemap, share previews and structured data.
 * When the site moves to its own domain, change this line (or set NEXT_PUBLIC_SITE_URL at build time).
 */
export const SITE_URL = (process.env.NEXT_PUBLIC_SITE_URL ?? "https://ontummai.vercel.app").replace(/\/$/, "");
