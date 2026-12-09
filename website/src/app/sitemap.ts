import type { MetadataRoute } from "next";
import { SITE_URL } from "@/data/site";
import { RELEASE } from "@/data/release";

export const dynamic = "force-static";

export default function sitemap(): MetadataRoute.Sitemap {
  const lastModified = new Date(RELEASE.date);
  return [
    { url: `${SITE_URL}/`, lastModified, changeFrequency: "monthly", priority: 1 },
    { url: `${SITE_URL}/check/`, lastModified, changeFrequency: "monthly", priority: 0.8 },
    { url: `${SITE_URL}/versions/`, lastModified, changeFrequency: "monthly", priority: 0.6 },
  ];
}
