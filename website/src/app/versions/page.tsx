import { VersionsStructuredData } from "@/components/StructuredData";
import type { Metadata } from "next";
import th from "@/i18n/th.json";
import { VersionsView } from "@/components/VersionsView";

// A page-level openGraph replaces the root one, so the share image is named again here.
const image = { url: "/opengraph-image.png", width: 1200, height: 630, alt: th.meta.title };

export const metadata: Metadata = {
  title: th.versions.meta.title,
  description: th.versions.meta.description,
  alternates: { canonical: "/versions/" },
  openGraph: {
    title: th.versions.meta.title,
    description: th.versions.meta.description,
    url: "/versions/",
    siteName: "โอนทำไม? OnTumMai",
    type: "website",
    locale: "th_TH",
    images: [image],
  },
  twitter: { card: "summary_large_image", title: th.versions.meta.title, description: th.versions.meta.description, images: [image] },
};

export default function VersionsPage() {
  return (
    <>
      <VersionsStructuredData />
      <VersionsView />
    </>
  );
}
