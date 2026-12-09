"use client";

import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
import { flushSync } from "react-dom";
import th from "./th.json";
import en from "./en.json";

export type Dict = typeof th;
export type Lang = "th" | "en";

// `en` must have exactly the shape of `th`: a missing or renamed key fails the type check.
const dicts: Record<Lang, Dict> = { th, en: en satisfies Dict };
const STORAGE_KEY = "ontummai-lang";

type Ctx = { lang: Lang; t: Dict; setLang: (l: Lang) => void };
const I18nContext = createContext<Ctx>({ lang: "th", t: th, setLang: () => {} });

/** Fills `{name}` placeholders: fmt("Step {n} of 4", { n: 2 }). */
export function fmt(s: string, vars: Record<string, string | number>) {
  return s.replace(/\{(\w+)\}/g, (_, k) => String(vars[k] ?? `{${k}}`));
}

export function I18nProvider({ children }: { children: ReactNode }) {
  // Thai is rendered at build time; a saved or ?lang= choice switches after load.
  const [lang, setLangState] = useState<Lang>("th");

  useEffect(() => {
    const fromUrl = new URLSearchParams(location.search).get("lang");
    let saved: string | null = null;
    try {
      saved = localStorage.getItem(STORAGE_KEY);
    } catch {}
    const pick = fromUrl ?? saved;
    if (pick === "en" || pick === "th") setLangState(pick);
  }, []);

  useEffect(() => {
    const t = dicts[lang];
    document.documentElement.lang = lang;
    document.title = t.meta.title;
    document.querySelector('meta[name="description"]')?.setAttribute("content", t.meta.description);
  }, [lang]);

  const setLang = useCallback((l: Lang) => {
    // Cross-fade the whole page where the browser supports it; otherwise switch at once.
    const apply = () => flushSync(() => setLangState(l));
    if ("startViewTransition" in document && !matchMedia("(prefers-reduced-motion: reduce)").matches) {
      document.startViewTransition(apply);
    } else apply();
    try {
      localStorage.setItem(STORAGE_KEY, l);
    } catch {}
  }, []);

  return <I18nContext.Provider value={{ lang, t: dicts[lang], setLang }}>{children}</I18nContext.Provider>;
}

export const useI18n = () => useContext(I18nContext);
