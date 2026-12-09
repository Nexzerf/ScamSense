"use client";

import { AnimatePresence, m } from "framer-motion";
import { useId, useState } from "react";
import { useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconPlus } from "./Icons";

export function Faq() {
  const { t } = useI18n();
  const [open, setOpen] = useState<number | null>(0);
  const base = useId();
  return (
    <section id="faq" aria-labelledby="faq-title" className="mx-auto max-w-[1200px] px-4 pb-20 sm:px-6 md:pb-28">
      <div className="grid gap-8 lg:grid-cols-[0.8fr_1.2fr] lg:gap-16">
        <SectionHead id="faq-title" kicker={t.faq.kicker} title={t.faq.title} />
        <Reveal className="divide-y divide-line rounded-[1.75rem] bg-white px-6 ring-1 ring-line sm:px-8">
          {t.faq.items.map((item, i) => {
            const isOpen = open === i;
            const id = `${base}-${i}`;
            return (
              <div key={i}>
                <h3>
                  <button
                    type="button"
                    aria-expanded={isOpen}
                    aria-controls={id}
                    onClick={() => setOpen(isOpen ? null : i)}
                    className="flex min-h-16 w-full items-center justify-between gap-4 py-4 text-left text-lg font-semibold"
                  >
                    {item.q}
                    <IconPlus className={`size-6 shrink-0 transition-transform duration-300 ${isOpen ? "rotate-45" : ""}`} />
                  </button>
                </h3>
                <AnimatePresence initial={false}>
                  {isOpen && (
                    <m.div
                      id={id}
                      role="region"
                      data-motion
                      initial={{ height: 0, opacity: 0 }}
                      animate={{ height: "auto", opacity: 1 }}
                      exit={{ height: 0, opacity: 0 }}
                      transition={{ duration: 0.28, ease: "easeOut" }}
                      className="overflow-hidden"
                    >
                      <p className="pb-6 text-muted">{item.a}</p>
                    </m.div>
                  )}
                </AnimatePresence>
              </div>
            );
          })}
        </Reveal>
      </div>
    </section>
  );
}
