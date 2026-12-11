import type { Metadata, Viewport } from "next";
import { IBM_Plex_Sans_Thai, Plus_Jakarta_Sans } from "next/font/google";
import th from "@/i18n/th.json";
import { Providers } from "@/components/Providers";
import { SITE_URL } from "@/data/site";
import "./globals.css";

const plexThai = IBM_Plex_Sans_Thai({
  subsets: ["thai", "latin"],
  weight: ["400", "600", "700"],
  variable: "--font-th",
  display: "swap",
});
const jakarta = Plus_Jakarta_Sans({
  subsets: ["latin"],
  weight: ["400", "600", "700"],
  variable: "--font-en",
  display: "swap",
  preload: false, // Thai is the default language; IBM Plex Sans Thai also covers Latin until this loads
});

export const metadata: Metadata = {
  metadataBase: new URL(SITE_URL),
  title: th.meta.title,
  description: th.meta.description,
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
    <html lang="th" className={`${plexThai.variable} ${jakarta.variable}`}>
      <body className="font-sans text-base antialiased">
        {/* Without JavaScript, scroll-reveal content must still be visible. */}
        <noscript>
          <style>{`[data-motion]{opacity:1!important;transform:none!important}`}</style>
        </noscript>
        <Providers>{children}</Providers>
      </body>
    </html>
  );
}
