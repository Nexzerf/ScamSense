"use client";

import { useEffect } from "react";
import { useI18n } from "@/i18n/I18nProvider";

/** Keeps the tab title and meta description in the chosen language. */
export function PageMeta({ page }: { page: "home" | "versions" | "check" }) {
  const { t } = useI18n();
  const meta = page === "home" ? t.meta : page === "check" ? t.check.meta : t.versions.meta;
  useEffect(() => {
    document.title = meta.title;
    document.querySelector('meta[name="description"]')?.setAttribute("content", meta.description);
  }, [meta]);
  return null;
}
