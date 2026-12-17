"use client";

import { m, useScroll, useSpring } from "framer-motion";
import { useEffect, useRef, useState } from "react";
import { useI18n } from "@/i18n/I18nProvider";
import { Logo } from "./Logo";
import { DownloadButton } from "./Download";
import { IconChevron, IconClose, IconGlobe, IconMenu } from "./Icons";

/** One button: a globe and the language it switches to ("English" on the Thai page, "ไทย" on the English one). */
export function LangToggle() {
  const { lang, setLang, t } = useI18n();
  const to = lang === "th" ? "en" : "th";
  return (
    <button
      type="button"
      onClick={() => setLang(to)}
      aria-label={t.nav.switchLang}
      className="inline-flex min-h-11 shrink-0 items-center gap-2 rounded-full px-3 text-[0.95rem] font-semibold text-ink ring-1 ring-line transition-colors hover:bg-canvas"
    >
      <IconGlobe className="size-5" />
      <span lang={to}>{to === "en" ? "English" : "ไทย"}</span>
    </button>
  );
}

type Link = readonly [href: string, label: string];

/** "About the app": the section links, as a disclosure (button + list), closed by Esc, a click outside or a choice. */
function AboutMenu({ items, label, active }: { items: Link[]; label: string; active: string | null }) {
  const [open, setOpen] = useState(false);
  const wrap = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const on = items.some(([href]) => href === active);
  useEffect(() => {
    if (!open) return;
    const away = (e: PointerEvent) => wrap.current && !wrap.current.contains(e.target as Node) && setOpen(false);
    const esc = (e: KeyboardEvent) => {
      if (e.key === "Escape") {
        setOpen(false);
        button.current?.focus();
      }
    };
    document.addEventListener("pointerdown", away);
    document.addEventListener("keydown", esc);
    return () => {
      document.removeEventListener("pointerdown", away);
      document.removeEventListener("keydown", esc);
    };
  }, [open]);
  return (
    <div
      ref={wrap}
      className="relative"
      onBlur={(e) => !e.currentTarget.contains(e.relatedTarget as Node | null) && setOpen(false)}
    >
      <button
        ref={button}
        type="button"
        aria-expanded={open}
        aria-controls="about-menu"
        onClick={() => setOpen((v) => !v)}
        className={`inline-flex items-center gap-1 whitespace-nowrap rounded-full px-3 py-2 text-[0.95rem] transition-colors hover:text-ink ${on || open ? "text-ink" : "text-muted"}`}
      >
        {label}
        <IconChevron className={`size-4 transition-transform duration-200 ${open ? "rotate-180" : ""}`} />
      </button>
      {open && (
        <ul id="about-menu" className="absolute right-0 top-full mt-2 w-72 rounded-2xl bg-white p-2 shadow-[0_12px_32px_-16px_rgb(29_31_36/0.3)] ring-1 ring-line">
          {items.map(([href, text]) => (
            <li key={href}>
              <a
                href={href}
                onClick={() => setOpen(false)}
                aria-current={href === active ? "true" : undefined}
                className="flex min-h-12 items-center rounded-xl px-3 text-[0.95rem] hover:bg-canvas aria-[current]:font-semibold"
              >
                {text}
              </a>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

/** `onHome` false: section links lead back to the home page (used on /versions/, /check/). `current`: this page's own link. */
export function Navbar({ onHome = true, current }: { onHome?: boolean; current?: string }) {
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const [scrollActive, setActive] = useState<string | null>(null);
  const active = current ?? scrollActive;
  const { scrollYProgress } = useScroll();
  const progress = useSpring(scrollYProgress, { stiffness: 220, damping: 40, restDelta: 0.001 });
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
  // Four entries in the bar: the three things people come for, and "About the app" for the rest.
  const main: Link[] = [
    [`${base}#demo`, t.nav.demo],
    ["/check/", t.nav.check],
    ["/articles/", t.nav.articles],
  ];
  const about: Link[] = [
    [`${base}#features`, t.nav.features],
    [`${base}#connect`, t.nav.connect],
    [`${base}#requirements`, t.nav.requirements],
    [`${base}#team`, t.nav.team],
    ["/versions/", t.nav.versions],
  ];
  const isActive = (href: string) => active === href || (href.startsWith(base + "#") && active === href.slice(base.length));

  return (
    <header className="sticky top-0 z-40 border-b border-line bg-white [view-transition-name:header]">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-3 focus:rounded-full focus:bg-ink focus:px-4 focus:py-2 focus:text-white">
        {t.nav.skip}
      </a>
      {/* Three zones: logo left, the menu centred, language and download right (one row, balanced). */}
      <nav className="mx-auto flex h-[4.5rem] max-w-[1200px] items-center gap-3 px-4 sm:px-6 xl:grid xl:grid-cols-[1fr_auto_1fr]">
        <a href={onHome ? "#top" : "/"} className="mr-auto shrink-0 justify-self-start rounded-xl">
          <Logo />
        </a>
        <ul className="hidden items-center gap-1 xl:flex">
          {main.map(([href, label]) => (
            <li key={href} className="relative">
              {isActive(href) && (
                <m.span
                  layoutId="nav-pill"
                  data-motion
                  className="absolute inset-0 rounded-full bg-canvas"
                  transition={{ type: "spring", stiffness: 380, damping: 34 }}
                />
              )}
              <a
                href={href}
                aria-current={isActive(href) ? (href === current ? "page" : "true") : undefined}
                className={`relative block whitespace-nowrap rounded-full px-3 py-2 text-[0.95rem] transition-colors hover:text-ink ${isActive(href) ? "text-ink" : "text-muted"}`}
              >
                {label}
              </a>
            </li>
          ))}
          <li>
            <AboutMenu items={about} label={t.nav.about} active={active === null ? null : about.find(([h]) => isActive(h))?.[0] ?? null} />
          </li>
        </ul>
        <div className="flex items-center gap-3 justify-self-end">
        <LangToggle />
        <DownloadButton compact className="hidden !min-h-11 !px-5 text-[0.95rem] sm:inline-flex" />
        <button
          type="button"
          className="grid size-12 shrink-0 place-items-center rounded-full ring-1 ring-line xl:hidden"
          aria-expanded={open}
          aria-controls="mobile-menu"
          aria-label={open ? t.nav.close : t.nav.menu}
          onClick={() => setOpen((v) => !v)}
        >
          {open ? <IconClose /> : <IconMenu />}
        </button>
        </div>
      </nav>
      <m.div aria-hidden="true" style={{ scaleX: progress }} className="absolute inset-x-0 -bottom-px h-[2px] origin-left bg-accent" />
      {open && (
        <div id="mobile-menu" className="border-t border-line bg-white px-4 pb-6 pt-2 sm:px-6 xl:hidden">
          <div className="mx-auto grid max-w-[1200px] gap-x-10 sm:grid-cols-2">
            <ul>
              {main.map(([href, label]) => (
                <li key={href}>
                  <a href={href} onClick={() => setOpen(false)} className="flex min-h-14 items-center border-b border-line text-lg font-semibold">
                    {label}
                  </a>
                </li>
              ))}
            </ul>
            <div>
              <p className="pb-1 pt-5 text-sm font-semibold text-muted sm:pt-3">{t.nav.about}</p>
              <ul>
                {about.map(([href, label]) => (
                  <li key={href}>
                    <a href={href} onClick={() => setOpen(false)} className="flex min-h-14 items-center border-b border-line text-lg">
                      {label}
                    </a>
                  </li>
                ))}
              </ul>
            </div>
          </div>
          <DownloadButton className="mt-5 w-full sm:hidden" />
        </div>
      )}
    </header>
  );
}
