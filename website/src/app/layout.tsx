import type { Metadata, Viewport } from "next";
import { IBM_Plex_Sans_Thai, Plus_Jakarta_Sans } from "next/font/google";
import th from "@/i18n/th.json";
import { Providers } from "@/components/Providers";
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
  title: th.meta.title,
  description: th.meta.description,
  openGraph: { title: th.meta.title, description: th.meta.description, type: "website", locale: "th_TH" },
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
