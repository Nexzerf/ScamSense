import type { Metadata } from "next";
import th from "@/i18n/th.json";
import { CheckView } from "@/components/CheckView";

// A page-level openGraph replaces the root one, so the share image is named again here.
const image = { url: "/opengraph-image.png", width: 1200, height: 630, alt: th.meta.title };

export const metadata: Metadata = {
  title: th.check.meta.title,
  description: th.check.meta.description,
  alternates: { canonical: "/check/" },
  openGraph: {
    title: th.check.meta.title,
    description: th.check.meta.description,
    url: "/check/",
    siteName: "โอนทำไม? OnTumMai",
    type: "website",
    locale: "th_TH",
    images: [image],
  },
  twitter: { card: "summary_large_image", title: th.check.meta.title, description: th.check.meta.description, images: [image] },
};

export default function CheckPage() {
  return <CheckView />;
}
