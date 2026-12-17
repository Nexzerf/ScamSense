"use client";

import type React from "react";
import { RELEASE, sizeLabel } from "@/data/release";
import { useI18n } from "@/i18n/I18nProvider";
import { DownloadButton } from "./Download";
import { QrCard } from "./QrCard";
import { Grandma } from "./Grandma";
import { IconArrow, IconCheck } from "./Icons";
import { Words } from "./Words";

export function Hero() {
  const { t } = useI18n();
  return (
    <section id="top" aria-labelledby="hero-title" className="overflow-hidden bg-white">
      {/* No card frame: the hero runs edge to edge in white, straight on from the navbar. */}
      <div className="mx-auto grid max-w-[1200px] items-center gap-6 px-4 pb-10 pt-8 sm:px-6 md:gap-8 lg:grid-cols-[1.2fr_0.8fr] lg:pb-16 lg:pt-12">
        {/* LCP content: not animated in, so it paints immediately. */}
        <div>
          {/* The eyebrow is part of the h1, so the heading carries the search phrase ("แอปกันมิจฉาชีพ…") as well as the slogan. */}
          <h1 id="hero-title" className="text-[2.5rem] font-bold sm:text-6xl lg:text-[4.1rem]">
            <span style={{ "--d": "0ms" } as React.CSSProperties} className="enter mb-5 flex w-fit items-center gap-2 rounded-full bg-accent-soft px-4 py-1.5 text-sm font-semibold leading-normal tracking-normal text-accent-ink">
              {t.hero.eyebrow}
            </span>{" "}
            <span className="block">
              <Words text={t.hero.title} enter={80} />
            </span>
          </h1>
          <Squiggle />
          <ul className="mt-7 grid gap-3 text-lg">
            {t.hero.lines.map((line, i) => (
              <li key={line} className="enter flex gap-3" style={{ "--d": `${450 + i * 90}ms` } as React.CSSProperties}>
                <span aria-hidden="true" className="mt-0.5 grid size-8 shrink-0 place-items-center rounded-full bg-accent-soft text-accent-ink">
                  <IconCheck className="size-[1.1rem]" strokeWidth={2.4} />
                </span>
                <span>{line}</span>
              </li>
            ))}
          </ul>

          {/* Download (with what it is under it) | a thin rule | QR for a phone held next to a computer.
              Stacked only at 1024–1279 px, where the text column is narrow. */}
          <div style={{ "--d": "750ms" } as React.CSSProperties} className="enter mt-9 flex flex-col gap-5 md:flex-row md:items-center md:gap-8 lg:flex-col lg:items-start lg:gap-5 xl:flex-row xl:items-center xl:gap-8">
            <div className="flex flex-col items-stretch gap-2 md:items-center">
              <DownloadButton compact className="w-full !min-h-14 shrink-0 !px-7 text-lg md:w-auto" />
              <span className="text-center text-sm text-muted">{["Android", `v${RELEASE.version}`, sizeLabel].filter(Boolean).join(" · ")}</span>
            </div>
            <span aria-hidden="true" className="hidden h-24 w-px shrink-0 bg-line md:block lg:hidden xl:block" />
            <div className="hidden md:block">
              <QrCard />
            </div>
          </div>
          <p style={{ "--d": "850ms" } as React.CSSProperties} className="enter mt-6 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted">
            <span>{t.hero.notOnStore}</span>
            <a href="#install" className="inline-flex min-h-12 items-center gap-1 font-semibold text-accent-ink underline decoration-2 underline-offset-4">
              {t.hero.howToInstall}
              <IconArrow className="size-4" />
            </a>
          </p>
          <p style={{ "--d": "900ms" } as React.CSSProperties} className="enter mt-1">
            <a href="/check/" className="inline-flex min-h-12 items-center gap-2 font-semibold text-accent-ink underline decoration-2 underline-offset-4">
              {t.hero.checkLink}
              <IconArrow className="size-4 shrink-0" />
            </a>
          </p>
        </div>

        <div className="mx-auto w-full max-w-[19rem] sm:max-w-[22rem] lg:max-w-[21rem]">
          <Grandma label={t.hero.illustrationAlt} />
        </div>
      </div>
    </section>
  );
}

/** A pen underline under the headline, in the same hand as the illustration. */
function Squiggle() {
  return (
    <svg viewBox="0 0 240 16" className="mt-3 h-4 w-48 text-accent" aria-hidden="true">
      <path pathLength="1" className="squiggle" d="M3 10 C40 3 70 14 108 8 S182 3 236 9" fill="none" stroke="currentColor" strokeWidth="4" strokeLinecap="round" />
    </svg>
  );
}
