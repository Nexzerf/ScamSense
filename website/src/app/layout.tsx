import type { Metadata, Viewport } from "next";
import localFont from "next/font/local";
import th from "@/i18n/th.json";
import { Providers } from "@/components/Providers";
import { SITE_URL } from "@/data/site";
import "./globals.css";

const plexThai = localFont({
  src: [
    { path: "./fonts/ibm-plex-sans-thai-thai-400-normal.woff2", weight: "400" },
    { path: "./fonts/ibm-plex-sans-thai-thai-600-normal.woff2", weight: "600" },
    { path: "./fonts/ibm-plex-sans-thai-thai-700-normal.woff2", weight: "700" },
  ],
  variable: "--plex-thai",
  adjustFontFallback: false,
});
const plexLatin = localFont({
  src: [
    { path: "./fonts/ibm-plex-sans-thai-latin-400-normal.woff2", weight: "400" },
    { path: "./fonts/ibm-plex-sans-thai-latin-600-normal.woff2", weight: "600" },
    { path: "./fonts/ibm-plex-sans-thai-latin-700-normal.woff2", weight: "700" },
  ],
  variable: "--plex-latin",
  adjustFontFallback: false,
});
const jakarta = localFont({
  src: "./fonts/plus-jakarta-sans-latin-wght-normal.woff2",
  weight: "200 800",
  variable: "--font-en",
  preload: false,
});

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: th.meta.title,
  description: th.meta.description,
  robots: { "max-image-preview": "large" },
  applicationName: "OnTumMai (โอนทำไม?)",
  keywords: th.meta.keywords,
  alternates: { canonical: "/" },
  openGraph: {
    title: th.meta.title,
    description: th.meta.description,
    url: "/",
    siteName: "โอนทำไม? OnTumMai",
    type: "website",
    locale: "th_TH",
    alternateLocale: ["en_US"],
  },
  twitter: { card: "summary_large_image", title: th.meta.title, description: th.meta.description },
  formatDetection: { telephone: false },
};

export const viewport: Viewport = { themeColor: "#F6F7F9", width: "device-width", initialScale: 1 };

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="th" className={`${plexThai.variable} ${plexLatin.variable} ${jakarta.variable}`}>
      <body className="font-sans text-base antialiased">
        {/* Without JavaScript, scroll-reveal content must still be visible. */}
        <noscript>
          <style>{`[data-motion]{opacity:1!important;transform:none!important;filter:none!important}`}</style>
        </noscript>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
