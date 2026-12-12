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
                {i === 1 && (
                  <div aria-hidden="true" className="mt-4 max-w-64 rounded-2xl bg-white px-4 py-3 ring-1 ring-line">
                    <p className="text-sm text-muted">{t.connect.field}</p>
                    <p className="font-semibold tracking-wide">{t.connect.fieldValue}</p>
                  </div>
                )}
                {i === 2 && (
                  <ul aria-hidden="true" className="mt-4 grid max-w-64 gap-2">
                    {t.connect.toggles.map((label, k) => (
                      <li key={label} className="flex items-center justify-between gap-3 rounded-2xl bg-white px-4 py-2.5 text-sm font-semibold ring-1 ring-line">
                        {label}
                        <m.span
                          data-motion
                          className="flex h-6 w-10 shrink-0 items-center rounded-full bg-accent-btn p-0.5"
                          initial={{ backgroundColor: "#d5d9e0" }}
                          whileInView={{ backgroundColor: "#2c66f8" }}
                          viewport={{ once: true }}
                          transition={{ delay: 0.9 + k * 0.25, duration: 0.3 }}
                        >
                          <m.span
                            data-motion
                            className="size-5 rounded-full bg-white shadow"
                            initial={{ x: 0 }}
                            whileInView={{ x: 16 }}
                            viewport={{ once: true }}
                            transition={{ delay: 0.9 + k * 0.25, type: "spring", stiffness: 500, damping: 30 }}
                          />
                        </m.span>
                      </li>
                    ))}
                  </ul>
                )}
                {i === 3 && (
                  <p aria-hidden="true" className="mt-4 max-w-64 rounded-2xl rounded-tl-md bg-white px-4 py-3 text-sm leading-relaxed ring-1 ring-line">
                    <span className="font-bold">OnTumMai</span> · {t.demo.bank.warn.title}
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
