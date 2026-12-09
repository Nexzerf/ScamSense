import type { Metadata } from "next";
import th from "@/i18n/th.json";
import { CheckView } from "@/components/CheckView";
import { CheckStructuredData } from "@/components/StructuredData";

// A page-level openGraph replaces the root one, so this page names its own share image.
const image = { url: "/og/check.png", width: 1200, height: 630, alt: th.check.meta.imageAlt };

export const metadata: Metadata = {
  title: th.check.meta.title,
  description: th.check.meta.description,
  keywords: th.check.meta.keywords,
  alternates: { canonical: "/check/" },
  openGraph: {
    title: th.check.meta.title,
    description: th.check.meta.description,
    url: "/check/",
    siteName: "โอนทำไม? OnTumMai",
    type: "website",
    locale: "th_TH",
    alternateLocale: "en_US",
    images: [image],
  },
  twitter: { card: "summary_large_image", title: th.check.meta.title, description: th.check.meta.description, images: [image] },
};

export default function CheckPage() {
  return (
    <>
      <CheckStructuredData />
      <CheckView />
    </>
  );
}
