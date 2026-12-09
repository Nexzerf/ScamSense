"use client";

import { useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconCheck, IconFamily, IconGlasses } from "./Icons";

export function Audience() {
  const { t } = useI18n();
  const cards = [
    { ...t.audience.elder, Icon: IconGlasses },
    { ...t.audience.family, Icon: IconFamily },
  ];
  return (
    <section aria-labelledby="audience-title" className="mx-auto max-w-[1200px] px-4 py-20 sm:px-6 md:py-28">
      <SectionHead id="audience-title" kicker={t.audience.kicker} title={t.audience.title} />
      <div className="grid gap-5 md:grid-cols-2">
        {cards.map(({ title, who, points, Icon }, i) => (
          <Reveal key={title} i={i} className="lift rounded-[1.75rem] bg-white p-7 ring-1 ring-line sm:p-9">
            <span className="grid size-14 place-items-center rounded-2xl bg-accent-soft text-accent-ink">
              <Icon className="size-7" />
            </span>
            <h3 className="mt-6 text-2xl font-bold">{title}</h3>
            <p className="mt-2 text-lg text-muted">{who}</p>
            <ul className="mt-6 grid gap-3 border-t border-line pt-6">
              {points.map((p) => (
                <li key={p} className="flex gap-3">
                  <IconCheck className="mt-1 size-5 shrink-0 text-accent-ink" strokeWidth={2.4} />
                  <span>{p}</span>
                </li>
              ))}
            </ul>
          </Reveal>
        ))}
      </div>
    </section>
  );
}
