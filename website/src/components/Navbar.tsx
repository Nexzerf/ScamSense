"use client";

import { m, useScroll, useSpring } from "framer-motion";
import { useEffect, useState } from "react";
import { useI18n, type Lang } from "@/i18n/I18nProvider";
import { Logo } from "./Logo";
import { DownloadButton } from "./Download";
import { IconClose, IconMenu } from "./Icons";

export function LangToggle() {
  const { lang, setLang, t } = useI18n();
  const opts: { v: Lang; label: string }[] = [
    { v: "th", label: "TH" },
    { v: "en", label: "EN" },
  ];
  return (
    <div role="group" aria-label={t.nav.switchLang} className="flex rounded-full bg-canvas p-1 ring-1 ring-line">
      {opts.map((o) => (
        <button
          key={o.v}
          type="button"
          lang={o.v}
          aria-pressed={lang === o.v}
          onClick={() => setLang(o.v)}
          className={`min-h-10 min-w-12 rounded-full px-3 text-sm font-bold transition-colors ${
            lang === o.v ? "bg-ink text-white" : "text-muted hover:text-ink"
          }`}
        >
          {o.label}
        </button>
      ))}
    </div>
  );
}

/** `onHome` false: section links lead back to the home page (used on /versions/, /check/). `current`: this page's own link. */
export function Navbar({ onHome = true, current }: { onHome?: boolean; current?: string }) {
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const [scrolled, setScrolled] = useState(false);
  const [scrollActive, setActive] = useState<string | null>(null);
  const active = current ?? scrollActive;
  const { scrollYProgress } = useScroll();
  const progress = useSpring(scrollYProgress, { stiffness: 220, damping: 40, restDelta: 0.001 });
  useEffect(() => {
    const on = () => setScrolled(window.scrollY > 8);
    on();
    window.addEventListener("scroll", on, { passive: true });
    return () => window.removeEventListener("scroll", on);
  }, []);
  useEffect(() => {
    if (!open) return;
    const esc = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false);
    window.addEventListener("keydown", esc);
    return () => window.removeEventListener("keydown", esc);
  }, [open]);

  // Highlight the link of the section in the middle of the screen.
  useEffect(() => {
    const ids = ["features", "demo", "connect", "requirements", "team"];
    const io = new IntersectionObserver(
      (entries) => {
        for (const e of entries) if (e.isIntersecting) setActive(`#${e.target.id}`);
      },
      { rootMargin: "-45% 0px -50% 0px" },
    );
    ids.forEach((id) => {
      const el = document.getElementById(id);
      if (el) io.observe(el);
    });
    const top = () => window.scrollY < 300 && setActive(null);
    window.addEventListener("scroll", top, { passive: true });
    return () => {
      io.disconnect();
      window.removeEventListener("scroll", top);
    };
  }, []);

  const base = onHome ? "" : "/";
  // The bar keeps the three things people come for; every section is still in the menu (☰).
  const links = [
    [`${base}#demo`, t.nav.demo],
    ["/check/", t.nav.check],
    ["/articles/", t.nav.articles],
    [`${base}#features`, t.nav.features, "menu-only"],
    [`${base}#connect`, t.nav.connect, "menu-only"],
    [`${base}#requirements`, t.nav.requirements, "menu-only"],
    [`${base}#team`, t.nav.team, "menu-only"],
  ] as const;
  const barLinks = links.filter((l) => l.length === 2);

  return (
    <header className={`sticky top-0 z-40 bg-canvas/95 [view-transition-name:header] transition-shadow ${scrolled ? "shadow-[0_1px_0_#e3e6eb]" : ""}`}>
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-3 focus:rounded-full focus:bg-ink focus:px-4 focus:py-2 focus:text-white">
        {t.nav.skip}
      </a>
      <nav className="mx-auto flex h-[4.5rem] max-w-[1200px] items-center gap-4 px-4 sm:px-6">
        <a href={onHome ? "#top" : "/"} className="mr-auto shrink-0 rounded-xl">
          <Logo />
        </a>
        <ul className="hidden items-center gap-1 xl:flex">
          {barLinks.map(([href, label]) => (
            <li key={href} className="relative">
              {active === href && (
                <m.span
                  layoutId="nav-pill"
                  data-motion
                  className="absolute inset-0 rounded-full bg-white ring-1 ring-line"
                  transition={{ type: "spring", stiffness: 380, damping: 34 }}
                />
              )}
              <a
                href={href}
                aria-current={active === href ? (href === current ? "page" : "true") : undefined}
                className={`relative block whitespace-nowrap rounded-full px-3 py-2 text-[0.95rem] transition-colors hover:text-ink ${active === href ? "text-ink" : "text-muted"}`}
              >
                {label}
              </a>
            </li>
          ))}
        </ul>
        <LangToggle />
        <DownloadButton compact className="hidden !min-h-11 !px-5 text-[0.95rem] sm:inline-flex" />
        <button
          type="button"
          className="grid size-12 shrink-0 place-items-center rounded-full ring-1 ring-line"
          aria-expanded={open}
          aria-controls="mobile-menu"
          aria-label={open ? t.nav.close : t.nav.menu}
          onClick={() => setOpen((v) => !v)}
        >
          {open ? <IconClose /> : <IconMenu />}
        </button>
      </nav>
      <m.div aria-hidden="true" style={{ scaleX: progress }} className="absolute inset-x-0 bottom-0 h-[3px] origin-left bg-accent" />
      {open && (
        <div id="mobile-menu" className="border-t border-line bg-canvas px-4 pb-6 pt-2 sm:px-6">
          <ul className="mx-auto grid max-w-[1200px] sm:grid-cols-2 sm:gap-x-10 xl:grid-cols-4">
            {links.map(([href, label]) => (
              <li key={href}>
                <a href={href} onClick={() => setOpen(false)} className="flex min-h-14 items-center border-b border-line text-lg">
                  {label}
                </a>
              </li>
            ))}
          </ul>
          <DownloadButton className="mt-5 w-full sm:hidden" />
        </div>
      )}
    </header>
  );
}
