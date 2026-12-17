"use client";

import { useI18n } from "@/i18n/I18nProvider";
import { Reveal } from "./Reveal";

/**
 * Replaces the old "who it's for" cards and the feature bento: three moments a scam really
 * happens, each read as a row (when → what the scammer says → what the app does). No cards,
 * no icon tiles; the scammer's line is the only amber here (amber is kept for scam UI).
 */
export function Situations() {
  const { t } = useI18n();
  const s = t.situations;
  return (
    <section id="features" aria-labelledby="situations-title" className="mx-auto max-w-[1200px] scroll-mt-24 px-4 py-14 sm:px-6 md:py-28">
      <Reveal className="max-w-3xl">
        <h2 id="situations-title" className="text-[2rem] font-bold sm:text-5xl">
          {s.title}
        </h2>
        <p className="mt-4 text-lg text-muted">{s.sub}</p>
      </Reveal>

      <ol className="mt-8 border-t-2 border-ink md:mt-16">
        {s.items.map((it, i) => (
          <Reveal as="li" key={it.when} i={i} className="grid gap-4 border-b border-line py-7 md:grid-cols-[13rem_1fr_1fr] md:gap-10 md:py-10">
            <p className="flex items-baseline gap-3 md:block">
              <span aria-hidden="true" className="font-[family-name:var(--font-en)] text-4xl font-bold leading-none text-accent md:text-6xl">
                {i + 1}
              </span>
              <span className="text-lg font-bold md:mt-3 md:block">{it.when}</span>
            </p>
            <figure>
              {/* The amber bubble already reads as "the scammer"; the label is for screen readers on phones. */}
              <figcaption className="sr-only text-sm font-semibold text-muted md:not-sr-only md:mb-2 md:block">{s.scamLabel}</figcaption>
              <blockquote className="rounded-2xl rounded-tl-md bg-amber-soft px-5 py-4 leading-relaxed text-ink md:text-lg">
                “{it.scam}”
              </blockquote>
            </figure>
            <div>
              <p className="text-sm font-semibold text-accent-ink">{s.appLabel}</p>
              <ul className="mt-2 grid gap-2.5">
                {it.app.map((a) => (
                  <li key={a} className="flex gap-3">
                    <span aria-hidden="true" className="mt-[0.75em] h-0.5 w-4 shrink-0 rounded-full bg-accent" />
                    <span>{a}</span>
                  </li>
                ))}
              </ul>
            </div>
          </Reveal>
        ))}
      </ol>

      <Reveal className="mt-8 max-w-3xl text-lg">
        <h3 className="inline font-bold">{s.easeTitle}: </h3>
        <p className="inline text-muted">{s.ease.join(" · ")}</p>
      </Reveal>
    </section>
  );
}
