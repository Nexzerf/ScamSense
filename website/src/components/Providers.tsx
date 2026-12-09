"use client";

import { LazyMotion, domAnimation } from "framer-motion";
import type { ReactNode } from "react";
import { I18nProvider } from "@/i18n/I18nProvider";

export function Providers({ children }: { children: ReactNode }) {
  return (
    <I18nProvider>
      <LazyMotion features={domAnimation} strict>
        {children}
      </LazyMotion>
    </I18nProvider>
  );
}
