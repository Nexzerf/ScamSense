import type { Metadata } from "next";
import th from "@/i18n/th.json";
import { VersionsView } from "@/components/VersionsView";

export const metadata: Metadata = {
  title: th.versions.meta.title,
  description: th.versions.meta.description,
  openGraph: { title: th.versions.meta.title, description: th.versions.meta.description, type: "website", locale: "th_TH" },
};

export default function VersionsPage() {
  return <VersionsView />;
}
