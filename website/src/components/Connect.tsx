"use client";

import { useI18n } from "@/i18n/I18nProvider";
import { Reveal } from "./Reveal";

/**
 * Family: the setup reads as four short sentences, and the proof is the SMS itself (the same text
 * the app sends, from the demo), shown the way it lands on a family member's phone.
 */
export function Connect() {
  const { t } = useI18n();
  const c = t.connect;
  return (
    <section id="connect" aria-labelledby="connect-title" className="px-3 sm:px-6">
      <div className="mx-auto grid max-w-[1200px] items-center gap-10 rounded-[var(--radius-panel)] bg-accent-soft px-5 py-12 sm:px-10 md:py-20 lg:grid-cols-[1.1fr_0.9fr] lg:gap-16 lg:px-14">
        <div>
          <Reveal>
            <h2 id="connect-title" className="text-[2rem] font-bold sm:text-5xl">
              {c.title}
            </h2>
            <p className="mt-4 text-lg text-muted">{c.sub}</p>
          </Reveal>
          <ol className="mt-8 grid gap-4">
            {c.steps.map((s, i) => (
              <Reveal as="li" key={s.title} i={i} className="grid grid-cols-[2.25rem_1fr] gap-x-3">
                <span aria-hidden="true" className="font-[family-name:var(--font-en)] text-2xl font-bold leading-snug text-accent-ink">
                  {i + 1}
                </span>
                <p>
                  <span className="font-bold">{s.title}</span>
                  <span className="text-muted"> · {s.body}</span>
                </p>
              </Reveal>
            ))}
          </ol>
        </div>

        <Reveal i={2} className="mx-auto w-full max-w-sm">
          <figure>
            <figcaption className="text-center text-sm font-semibold text-muted">{t.family.smsLabel}</figcaption>
            <div className="mt-4 rounded-[2rem] bg-white p-5 shadow-[0_24px_48px_-24px_rgba(31,85,224,0.35)] sm:p-6">
              <p className="text-center text-sm text-muted">{t.family.smsFrom}</p>
              <p className="mt-4 max-w-[92%] rounded-3xl rounded-bl-md bg-canvas px-4 py-3 leading-relaxed">{t.demo.call.sms}</p>
              <p className="mt-2 pl-1 text-sm text-muted">14:05</p>
            </div>
          </figure>
        </Reveal>
      </div>
    </section>
  );
}
