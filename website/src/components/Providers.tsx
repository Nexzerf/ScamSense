"use client";

import { LazyMotion, domMax } from "framer-motion";
import type { ReactNode } from "react";
import { I18nProvider } from "@/i18n/I18nProvider";

export function Providers({ children }: { children: ReactNode }) {
  return (
    <I18nProvider>
      <LazyMotion features={domMax} strict>
        {children}
      </LazyMotion>
    </I18nProvider>
  );
}
