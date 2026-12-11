import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { ArticleView } from "@/components/Articles";
import { ArticleStructuredData } from "@/components/StructuredData";
import { ARTICLES, articleBySlug } from "@/data/articles";
import { DEVELOPERS } from "@/data/team";

export const dynamicParams = false;

export function generateStaticParams() {
  return ARTICLES.map((a) => ({ slug: a.slug }));
}

export async function generateMetadata({ params }: { params: Promise<{ slug: string }> }): Promise<Metadata> {
  const a = articleBySlug((await params).slug);
  if (!a) return {};
  const url = `/articles/${a.slug}/`;
  const title = `${a.title} — โอนทำไม?`;
  const image = { url: a.image, width: 1200, height: 630, alt: a.imageAlt };
  return {
    title,
    description: a.description,
    keywords: a.keywords,
    authors: DEVELOPERS.map((d) => ({ name: d.th, ...(d.url ? { url: d.url } : {}) })),
    alternates: { canonical: url },
    openGraph: {
      title: a.title,
      description: a.description,
      url,
      siteName: "โอนทำไม? OnTumMai",
      type: "article",
      locale: "th_TH",
      publishedTime: a.published,
      modifiedTime: a.modified,
      authors: DEVELOPERS.map((d) => d.th),
      images: [image],
    },
    twitter: { card: "summary_large_image", title: a.title, description: a.description, images: [image] },
  };
}

export default async function ArticlePage({ params }: { params: Promise<{ slug: string }> }) {
  const a = articleBySlug((await params).slug);
  if (!a) notFound();
  return (
    <>
      <ArticleStructuredData a={a} />
      <ArticleView a={a} />
    </>
  );
}
