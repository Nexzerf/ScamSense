import type { Metadata } from "next";
import th from "@/i18n/th.json";
import { ArticlesIndexView } from "@/components/Articles";
import { ArticlesStructuredData } from "@/components/StructuredData";

// A page-level openGraph replaces the root one, so the share image is named again here.
const image = { url: "/opengraph-image.png", width: 1200, height: 630, alt: th.meta.title };
const { title, description } = th.articles.meta;

export const metadata: Metadata = {
  title,
  description,
  alternates: { canonical: "/articles/" },
  openGraph: { title, description, url: "/articles/", siteName: "โอนทำไม? OnTumMai", type: "website", locale: "th_TH", images: [image] },
  twitter: { card: "summary_large_image", title, description, images: [image] },
};

export default function ArticlesPage() {
  return (
    <>
      <ArticlesStructuredData />
      <ArticlesIndexView />
    </>
  );
}
