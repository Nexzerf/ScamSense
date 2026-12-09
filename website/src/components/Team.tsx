"use client";

import { ADVISORS, DEVELOPERS, MAJOR, type Person } from "@/data/team";
import { useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconArrow } from "./Icons";
import { Words } from "./Words";

export function Team() {
  const { t, lang } = useI18n();
  const other = lang === "th" ? "en" : "th";

  const Name = ({ p }: { p: Person }) => (
    <>
      <span lang={lang} className="block text-lg font-bold leading-snug">
        {p.url ? (
          <a href={p.url} target="_blank" rel="noopener noreferrer" className="inline-flex items-start gap-1 text-accent-ink underline decoration-2 underline-offset-4">
            <span><Words text={p[lang]} /></span>
            <IconArrow className="mt-1.5 size-4 shrink-0 -rotate-45" />
            <span className="sr-only">({p.kind === "portfolio" ? t.team.portfolio : t.team.profile})</span>
          </a>
        ) : (
          <Words text={p[lang]} />
        )}
      </span>
      <span lang={other} className="mt-1 block text-muted">
        <Words text={p[other]} />
      </span>
    </>
  );

  return (
    <section id="team" aria-labelledby="team-title" className="px-3 sm:px-6">
      <div className="mx-auto max-w-[1200px] rounded-[var(--radius-panel)] bg-white px-5 py-16 ring-1 ring-line sm:px-10 md:py-20 lg:px-14">
        <SectionHead id="team-title" kicker={t.team.kicker} title={t.team.title} sub={t.team.org} />
        <div className="grid gap-10">
          <Reveal>
            <h3 className="text-sm font-semibold text-muted">{t.team.devs}</h3>
            <p className="mt-2">
              <span lang={lang} className="block font-semibold">
                <Words text={MAJOR[lang]} />
              </span>
              <span lang={other} className="block text-muted">
                <Words text={MAJOR[other]} />
              </span>
            </p>
            <ul className="mt-4 grid gap-3 sm:grid-cols-3">
              {DEVELOPERS.map((p) => (
                <li key={p.en} className="lift rounded-2xl bg-canvas p-5">
                  <Name p={p} />
                </li>
              ))}
            </ul>
          </Reveal>
          <Reveal i={1}>
            <h3 className="text-sm font-semibold text-muted">{t.team.advisors}</h3>
            <ul className="mt-4 grid gap-3 md:grid-cols-2">
              {ADVISORS.map((p) => (
                <li key={p.en} className="rounded-2xl p-5 ring-1 ring-line">
                  <Name p={p} />
                </li>
              ))}
            </ul>
          </Reveal>
        </div>
      </div>
    </section>
  );
}
