"use client";

import { m } from "framer-motion";
import { useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";

const draw = { duration: 1.1, ease: "easeInOut" } as const;

export function Connect() {
  const { t } = useI18n();
  return (
    <section id="connect" aria-labelledby="connect-title" className="mx-auto max-w-[1200px] px-4 py-20 sm:px-6 md:py-28">
      <SectionHead id="connect-title" kicker={t.connect.kicker} title={t.connect.title} sub={t.connect.sub} />
      <div className="relative">
        {/* The line between the numbers draws itself as the stepper enters view. */}
        <m.span
          aria-hidden="true"
          data-motion
          className="absolute bottom-6 left-6 top-6 w-0.5 origin-top bg-accent lg:hidden"
          initial={{ scaleY: 0 }}
          whileInView={{ scaleY: 1 }}
          viewport={{ once: true, margin: "0px 0px -20% 0px" }}
          transition={draw}
        />
        <m.span
          aria-hidden="true"
          data-motion
          className="absolute left-6 right-[calc(25%-1.5rem)] top-6 hidden h-0.5 origin-left bg-accent lg:block"
          initial={{ scaleX: 0 }}
          whileInView={{ scaleX: 1 }}
          viewport={{ once: true, margin: "0px 0px -20% 0px" }}
          transition={draw}
        />
        <ol className="grid gap-8 lg:grid-cols-4 lg:gap-6">
        {t.connect.steps.map((s, i) => (
          <Reveal as="li" key={i} i={i + 2} className="relative flex gap-5 lg:block">
              <span className="relative z-10 grid size-12 shrink-0 place-items-center rounded-full bg-white text-lg font-bold text-accent-ink ring-2 ring-accent">
                {i + 1}
              </span>
              <div className="min-w-0 lg:mt-6 lg:pr-4">
                <h3 className="text-xl font-bold">{s.title}</h3>
                <p className="mt-2 text-muted">{s.body}</p>
                {i === 2 && (
                  <p aria-hidden="true" className="mt-4 inline-flex gap-1 font-mono text-xl font-bold sm:gap-1.5 sm:text-2xl">
                    {"482913".split("").map((c, k) => (
                      <span key={k} className="grid h-11 w-8 place-items-center rounded-lg bg-white ring-1 ring-line sm:h-12 sm:w-9">
                        {c}
                      </span>
                    ))}
                  </p>
                )}
              </div>
          </Reveal>
        ))}
        </ol>
      </div>
    </section>
  );
}
