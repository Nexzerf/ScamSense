import type { MetadataRoute } from "next";
import { SITE_URL } from "@/data/site";
import { RELEASE } from "@/data/release";
import { ARTICLES } from "@/data/articles";

export const dynamic = "force-static";

export default function sitemap(): MetadataRoute.Sitemap {
  const lastModified = new Date(RELEASE.date);
  const latestArticle = new Date(ARTICLES.map((a) => a.modified).sort().at(-1) ?? RELEASE.date);
  return [
    { url: `${SITE_URL}/`, lastModified, changeFrequency: "monthly", priority: 1 },
    { url: `${SITE_URL}/check/`, lastModified, changeFrequency: "monthly", priority: 0.8 },
    { url: `${SITE_URL}/articles/`, lastModified: latestArticle, changeFrequency: "weekly", priority: 0.7 },
    ...ARTICLES.map((a) => ({
      url: `${SITE_URL}/articles/${a.slug}/`,
      lastModified: new Date(a.modified),
      changeFrequency: "monthly" as const,
      priority: 0.7,
    })),
    { url: `${SITE_URL}/versions/`, lastModified, changeFrequency: "monthly", priority: 0.6 },
  ];
}
