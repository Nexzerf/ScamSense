"use client";

import { m } from "framer-motion";
import { useId, useState } from "react";
import { useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconPlus } from "./Icons";

type Item = { q: string; a: string };

/**
 * Questions and answers. Every answer stays in the HTML (closed ones are collapsed and inert),
 * so search engines and AI assistants can read them without clicking.
 */
export function Faq({
  id = "faq",
  kicker,
  title,
  items,
  className = "mx-auto max-w-[1200px] px-4 pb-20 sm:px-6 md:pb-28",
  stacked = false,
}: {
  /** One column (heading above the questions), for narrow layouts such as the check page. */
  stacked?: boolean;
  id?: string;
  kicker?: string;
  title?: string;
  items?: Item[];
  className?: string;
}) {
  const { t } = useI18n();
  const list = items ?? t.faq.items;
  const [open, setOpen] = useState<number | null>(0);
  const base = useId();
  return (
    <section id={id} aria-labelledby={`${id}-title`} className={className}>
      <div className={stacked ? "grid gap-2" : "grid gap-8 lg:grid-cols-[0.8fr_1.2fr] lg:gap-16"}>
        <SectionHead id={`${id}-title`} kicker={kicker ?? t.faq.kicker} title={title ?? t.faq.title} />
        <Reveal className="divide-y divide-line rounded-[1.75rem] bg-white px-6 ring-1 ring-line sm:px-8">
          {list.map((item, i) => {
            const isOpen = open === i;
            const panel = `${base}-${i}`;
            return (
              <div key={item.q}>
                <h3>
                  <button
                    type="button"
                    id={`${panel}-q`}
                    aria-expanded={isOpen}
                    aria-controls={panel}
                    onClick={() => setOpen(isOpen ? null : i)}
                    className="flex min-h-16 w-full items-center justify-between gap-4 py-4 text-left text-lg font-semibold"
                  >
                    {item.q}
                    <IconPlus className={`size-6 shrink-0 transition-transform duration-300 ${isOpen ? "rotate-45" : ""}`} />
                  </button>
                </h3>
                <m.div
                  id={panel}
                  role="region"
                  aria-labelledby={`${panel}-q`}
                  data-motion
                  inert={!isOpen}
                  initial={false}
                  animate={isOpen ? { height: "auto", opacity: 1 } : { height: 0, opacity: 0 }}
                  transition={{ duration: 0.28, ease: "easeOut" }}
                  className="overflow-hidden"
                >
                  <p className="pb-6 text-muted">{item.a}</p>
                </m.div>
              </div>
            );
          })}
        </Reveal>
      </div>
    </section>
  );
}
