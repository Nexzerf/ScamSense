"use client";

import { m } from "framer-motion";
import type { ReactNode } from "react";

/** Fade-up on scroll: opacity 0→1, 16px→0, 500ms ease-out, 60ms stagger per index. */
export function Reveal({ children, i = 0, className, as = "div" }: { children: ReactNode; i?: number; className?: string; as?: "div" | "li" }) {
  const M = as === "li" ? m.li : m.div;
  return (
    <M
      data-motion
      className={className}
      initial={{ opacity: 0, y: 16, filter: "blur(6px)" }}
      whileInView={{ opacity: 1, y: 0, filter: "blur(0px)" }}
      viewport={{ once: true, margin: "0px 0px -8% 0px" }}
      transition={{ duration: 0.6, ease: [0.22, 1, 0.36, 1], delay: i * 0.06 }}
    >
      {children}
    </M>
  );
}

export function SectionHead({ kicker, title, sub, id }: { kicker: string; title: string; sub?: string; id?: string }) {
  return (
    <Reveal className="mb-10 max-w-2xl md:mb-14">
      <p className="mb-3 flex items-center gap-3 text-sm font-semibold tracking-wide text-accent-ink">
        <m.span
          aria-hidden="true"
          data-motion
          className="h-0.5 w-7 origin-left rounded-full bg-accent"
          initial={{ scaleX: 0 }}
          whileInView={{ scaleX: 1 }}
          viewport={{ once: true }}
          transition={{ duration: 0.7, ease: [0.22, 1, 0.36, 1], delay: 0.15 }}
        />
        {kicker}
      </p>
      <h2 id={id} className="text-[1.75rem] font-bold sm:text-4xl">
        {title}
      </h2>
      {sub && <p className="mt-4 text-lg text-muted">{sub}</p>}
    </Reveal>
  );
}
