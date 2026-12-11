"use client";

import { useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconLock } from "./Icons";

export function Privacy() {
  const { t } = useI18n();
  const p = t.privacy;
  return (
    <section id="privacy" aria-labelledby="privacy-title" className="mx-auto max-w-[1200px] px-4 py-20 sm:px-6 md:py-28">
      <SectionHead id="privacy-title" kicker={p.kicker} title={p.title} sub={p.sub} />
      <div className="grid gap-5 lg:grid-cols-[1.4fr_1fr]">
        <Reveal className="rounded-[1.75rem] bg-white p-7 ring-1 ring-line sm:p-9">
          <h3 className="text-xl font-bold">{p.permsTitle}</h3>
          <dl className="mt-5 grid gap-x-8 gap-y-5 sm:grid-cols-2">
            {p.perms.map((x) => (
              <div key={x.name}>
                <dt className="font-semibold">{x.name}</dt>
                <dd className="mt-1 text-muted">{x.why}</dd>
              </div>
            ))}
          </dl>
        </Reveal>
        <Reveal i={1} className="rounded-[1.75rem] bg-ink p-7 text-white sm:p-9">
          <h3 className="flex items-center gap-3 text-xl font-bold">
            <IconLock className="size-6" />
            {p.dataTitle}
          </h3>
          <ul className="mt-5 grid gap-4">
            {p.data.map((d) => (
              <li key={d} className="border-t border-white/15 pt-4 text-white/90">
                {d}
              </li>
            ))}
          </ul>
        </Reveal>
      </div>
    </section>
  );
}
