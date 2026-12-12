"use client";

import { useEffect } from "react";
import { useI18n } from "@/i18n/I18nProvider";

type Meta = { title: string; description: string };

/**
 * Keeps the tab title and meta description in the chosen language.
 * `fixed` is for pages written in one language only (articles): the same text in both.
 */
export function PageMeta({ page, fixed }: { page: "home" | "versions" | "check" | "articles"; fixed?: Meta }) {
  const { t } = useI18n();
  const meta: Meta =
    fixed ?? (page === "home" ? t.meta : page === "check" ? t.check.meta : page === "articles" ? t.articles.meta : t.versions.meta);
  useEffect(() => {
    document.title = meta.title;
    document.querySelector('meta[name="description"]')?.setAttribute("content", meta.description);
  }, [meta.title, meta.description]);
  return null;
}
