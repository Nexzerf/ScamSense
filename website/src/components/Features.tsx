"use client";

import { useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconFamily, IconMessageSearch, IconPhone, IconShieldPause, IconText, IconVoice } from "./Icons";

const ICONS = [IconShieldPause, IconMessageSearch, IconPhone, IconFamily, IconText, IconVoice];

// 4-column bento: the two wide tiles (first, last) bracket four regular ones.
export function Features() {
  const { t } = useI18n();
  return (
    <section id="features" aria-labelledby="features-title" className="mx-auto max-w-[1200px] px-4 pb-20 sm:px-6 md:pb-28">
      <SectionHead id="features-title" kicker={t.features.kicker} title={t.features.title} />
      <div className="grid gap-4 sm:grid-cols-2 md:grid-cols-4">
        {t.features.items.map((f, i) => {
          const Icon = ICONS[i];
          const wide = i === 0 || i === 5;
          return (
            <Reveal
              key={i}
              i={i}
              className={`lift group flex flex-col rounded-[1.75rem] bg-white p-7 ring-1 ring-line ${wide ? "sm:col-span-2" : ""}`}
            >
              <div className={wide ? "flex flex-col gap-6 sm:flex-row sm:items-start" : ""}>
                <div className="flex-1">
                  <span className="grid size-12 place-items-center rounded-2xl bg-canvas text-ink ring-1 ring-line transition-colors duration-300 group-hover:bg-accent-soft group-hover:text-accent-ink">
                    <Icon className="size-6" />
                  </span>
                  <h3 className="mt-5 text-xl font-bold">{f.title}</h3>
                  <p className="mt-2 text-muted">{f.body}</p>
                </div>
                {i === 0 && <PauseChip />}
                {i === 5 && <VoiceDoodle />}
              </div>
            </Reveal>
          );
        })}
      </div>
    </section>
  );
}

/** A miniature of the real warning: the only amber on this part of the page. */
function PauseChip() {
  const { t } = useI18n();
  return (
    <div aria-hidden="true" className="w-full shrink-0 rounded-2xl bg-amber-soft p-4 ring-1 ring-amber/50 sm:w-56">
      <div className="flex items-center gap-2">
        <span className="grid size-8 place-items-center rounded-full bg-amber font-bold text-ink">!</span>
        <span className="text-sm font-bold text-amber-ink">OnTumMai</span>
      </div>
      <p className="mt-3 font-bold leading-snug">{t.demo.bank.warn.title}</p>
      <div className="mt-3 grid gap-1.5">
        <span className="h-2.5 rounded-full bg-white" />
        <span className="h-2.5 w-3/4 rounded-full bg-white" />
      </div>
    </div>
  );
}

function VoiceDoodle() {
  const bars = [10, 22, 34, 18, 40, 26, 14, 30, 20, 36, 16, 24, 12];
  return (
    <svg aria-hidden="true" viewBox="0 0 220 60" className="h-16 w-full shrink-0 text-accent sm:w-56">
      {bars.map((h, i) => (
        <line key={i} x1={10 + i * 16} x2={10 + i * 16} y1={30 - h / 2} y2={30 + h / 2} stroke="currentColor" strokeWidth="6" strokeLinecap="round" />
      ))}
    </svg>
  );
}
