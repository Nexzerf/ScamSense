"use client";

import { RELEASE, sizeLabel } from "@/data/release";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconInfo } from "./Icons";

export function Requirements() {
  const { t } = useI18n();
  return (
    <section id="requirements" aria-labelledby="req-title" className="px-3 sm:px-6">
      <div className="mx-auto max-w-[1200px] rounded-[var(--radius-panel)] bg-white px-5 py-16 ring-1 ring-line sm:px-10 md:py-20 lg:px-14">
        <SectionHead id="req-title" kicker={t.req.kicker} title={t.req.title} />
        <div className="grid gap-10 lg:grid-cols-2 lg:gap-14">
          <Reveal>
            <h3 className="text-xl font-bold">{t.req.specTitle}</h3>
            <dl className="mt-5 divide-y divide-line border-y border-line">
              {t.req.specs.map((s) => (
                <div key={s.label} className="grid gap-1 py-4 sm:grid-cols-[11rem_1fr] sm:gap-4">
                  <dt className="text-muted">{s.label}</dt>
                  <dd className="font-semibold">{fmt(s.value, { android: RELEASE.minAndroid, size: sizeLabel ?? "~25 MB" })}</dd>
                </div>
              ))}
            </dl>
          </Reveal>
          <Reveal i={1}>
            <h3 className="text-xl font-bold">{t.req.limitTitle}</h3>
            <ul className="mt-5 grid gap-3">
              {t.req.limits.map((l) => (
                <li key={l} className="flex gap-3 rounded-2xl bg-canvas px-4 py-3.5">
                  <IconInfo className="mt-0.5 size-6 shrink-0 text-muted" />
                  <span>{l}</span>
                </li>
              ))}
            </ul>
          </Reveal>
        </div>
      </div>
    </section>
  );
}
