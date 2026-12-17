"use client";

import { ADVISORS, DEVELOPERS, MAJOR, type Person } from "@/data/team";
import { useI18n } from "@/i18n/I18nProvider";
import { Reveal } from "./Reveal";
import { IconArrow } from "./Icons";
import { Words } from "./Words";

/** The project and the people behind it, as plain text: who made it, where, and where the code is. */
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
      <span lang={other} className="mt-0.5 block text-muted">
        <Words text={p[other]} />
      </span>
    </>
  );

  return (
    <section id="team" aria-labelledby="team-title" className="mx-auto max-w-[1200px] scroll-mt-24 px-4 py-14 sm:px-6 md:py-28">
      <div className="grid gap-10 lg:grid-cols-[1fr_1.1fr] lg:gap-20">
        <Reveal>
          <h2 id="team-title" className="text-[2rem] font-bold sm:text-5xl">
            {t.about.title}
          </h2>
          <p className="mt-5 text-lg text-muted">{t.about.body}</p>
          <a
            href="https://github.com/Nexzerf/ScamSense"
            target="_blank"
            rel="noopener noreferrer"
            className="mt-4 inline-flex min-h-12 items-center gap-2 font-semibold text-accent-ink underline decoration-2 underline-offset-4"
          >
            {t.about.code}
            <IconArrow className="size-4 -rotate-45" />
          </a>
        </Reveal>

        <Reveal i={1} className="grid gap-10">
          <div>
            <h3 className="text-sm font-semibold text-muted">{t.team.devs}</h3>
            <p className="mt-1">
              <span lang={lang} className="font-semibold">
                <Words text={MAJOR[lang]} />
              </span>
            </p>
            <ul className="mt-4 divide-y divide-line border-y border-line">
              {DEVELOPERS.map((p) => (
                <li key={p.en} className="py-4">
                  <Name p={p} />
                </li>
              ))}
            </ul>
          </div>
          <div>
            <h3 className="text-sm font-semibold text-muted">{t.team.advisors}</h3>
            <ul className="mt-4 divide-y divide-line border-y border-line">
              {ADVISORS.map((p) => (
                <li key={p.en} className="py-4">
                  <Name p={p} />
                </li>
              ))}
            </ul>
          </div>
        </Reveal>
      </div>
    </section>
  );
}
