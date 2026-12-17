"use client";

import type { ReactNode } from "react";
import { RELEASE, sizeLabel } from "@/data/release";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { Reveal } from "./Reveal";
import { IconArrow } from "./Icons";

/**
 * Test results, limits and privacy in one dark band: real numbers first (the same figures as the
 * real-SMS article), then what the app cannot do and what it keeps. Permissions and phone specs are
 * in the HTML but folded, so the page stays short on a phone.
 */
export function Results() {
  const { t } = useI18n();
  const r = t.results;
  return (
    <section id="requirements" aria-labelledby="results-title" className="mt-4 scroll-mt-24 px-3 sm:px-6">
      <div className="mx-auto max-w-[1200px] rounded-[var(--radius-panel)] bg-ink px-5 py-12 text-white sm:px-10 md:py-20 lg:px-14">
        <Reveal className="max-w-3xl">
          <h2 id="results-title" className="text-[2rem] font-bold sm:text-5xl">
            {r.title}
          </h2>
        </Reveal>

        <dl className="mt-10 grid grid-cols-2 gap-x-6 gap-y-8 sm:mt-12 sm:grid-cols-3 sm:gap-0 sm:divide-x sm:divide-white/15">
          {r.stats.map((s, i) => (
            <Reveal key={s.label} i={i} className={`flex flex-col-reverse sm:px-8 sm:first:pl-0 ${s.of ? "" : "col-span-2 sm:col-span-1"}`}>
              <dt className="mt-2 text-white/75">{s.label}</dt>
              <dd className={`font-bold leading-none ${s.of ? "font-[family-name:var(--font-en)] text-5xl sm:text-6xl" : "text-4xl sm:text-5xl"}`}>
                {s.n}
                {s.of && <span className="text-xl text-white/60 sm:text-2xl">{s.of}</span>}
              </dd>
            </Reveal>
          ))}
        </dl>
        <p className="mt-8 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-white/70">
          <span>{r.note}</span>
          <a href="/articles/real-scam-sms-test/" className="inline-flex min-h-12 items-center gap-1.5 font-semibold text-white underline decoration-2 underline-offset-4">
            {r.method}
            <IconArrow className="size-4" />
          </a>
        </p>

        <div className="mt-10 grid gap-10 border-t border-white/15 pt-10 lg:grid-cols-2 lg:gap-16">
          <Reveal>
            <h3 className="text-xl font-bold">{t.req.limitTitle}</h3>
            <ul className="mt-5 grid gap-3 text-white/85">
              {t.req.limits.map((l) => (
                <li key={l} className="flex gap-3">
                  <span aria-hidden="true" className="mt-[0.75em] h-0.5 w-4 shrink-0 rounded-full bg-white/40" />
                  <span>{l}</span>
                </li>
              ))}
            </ul>
          </Reveal>
          <Reveal i={1}>
            <h3 id="privacy" className="scroll-mt-24 text-xl font-bold">{t.privacy.dataTitle}</h3>
            <ul className="mt-5 grid gap-3 text-white/85">
              {t.privacy.data.map((d) => (
                <li key={d} className="flex gap-3">
                  <span aria-hidden="true" className="mt-[0.75em] h-0.5 w-4 shrink-0 rounded-full bg-[#5b8cff]" />
                  <span>{d}</span>
                </li>
              ))}
            </ul>
          </Reveal>
        </div>

        <div className="mt-10 grid gap-x-16 border-t border-white/15 lg:grid-cols-2">
          <Fold title={r.permsMore}>
            <p className="text-white/70">{t.privacy.sub}</p>
            <dl className="mt-4 grid gap-4">
              {t.privacy.perms.map((x) => (
                <div key={x.name}>
                  <dt className="font-semibold">{x.name}</dt>
                  <dd className="text-white/75">{x.why}</dd>
                </div>
              ))}
            </dl>
          </Fold>
          <Fold title={r.specsMore}>
            <dl className="grid gap-4">
              {t.req.specs.map((s) => (
                <div key={s.label}>
                  <dt className="text-white/70">{s.label}</dt>
                  <dd className="font-semibold">{fmt(s.value, { android: RELEASE.minAndroid, size: sizeLabel ?? "~25 MB" })}</dd>
                </div>
              ))}
            </dl>
          </Fold>
        </div>
      </div>
    </section>
  );
}

/** A native disclosure: the content stays in the HTML (for search engines and find-in-page). */
function Fold({ title, children }: { title: string; children: ReactNode }) {
  return (
    <details className="group border-b border-white/15">
      <summary className="flex min-h-16 cursor-pointer list-none items-center justify-between gap-4 py-4 text-lg font-bold [&::-webkit-details-marker]:hidden">
        {title}
        <span aria-hidden="true" className="grid size-8 shrink-0 place-items-center rounded-full ring-1 ring-white/30 transition-transform group-open:rotate-45">
          +
        </span>
      </summary>
      <div className="pb-6">{children}</div>
    </details>
  );
}
