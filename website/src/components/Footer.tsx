"use client";

import { RELEASE } from "@/data/release";
import { useI18n } from "@/i18n/I18nProvider";
import { DownloadButton, ReleaseFacts } from "./Download";
import { Logo } from "./Logo";
import { Reveal } from "./Reveal";
import { IconArrow, IconPhone } from "./Icons";

/** `install` false: leave out the download + install guide (the /versions/ page has its own). */
export function Footer({ install = true }: { install?: boolean }) {
  const { t, lang } = useI18n();
  const f = t.footer;
  return (
    <footer className="px-3 pb-6 pt-20 sm:px-6 md:pt-28">
      {/* Final CTA + install guide */}
      {install && (
      <section id="install" aria-labelledby="install-title" className="mx-auto max-w-[1200px] rounded-[var(--radius-panel)] bg-white px-5 py-14 ring-1 ring-line sm:px-10 md:py-16 lg:px-14">
        <div className="grid gap-12 lg:grid-cols-2 lg:gap-16">
          <Reveal>
            <h2 id="install-title" className="text-[1.75rem] font-bold sm:text-4xl">
              {f.ctaTitle}
            </h2>
            <p className="mt-3 text-lg text-muted">{f.ctaSub}</p>
            <DownloadButton className="mt-8 w-full !min-h-14 text-lg sm:w-auto" />
            <div className="mt-8 rounded-2xl bg-canvas p-5">
              <ReleaseFacts />
            </div>
            <details className="group mt-6">
              <summary className="flex min-h-12 cursor-pointer list-none items-center gap-2 font-semibold text-accent-ink underline decoration-2 underline-offset-4">
                {f.changelog} · v{RELEASE.version}
              </summary>
              <ul className="mt-3 grid list-disc gap-2 pl-6 text-muted">
                {RELEASE.notes[lang].map((c) => (
                  <li key={c}>{c}</li>
                ))}
              </ul>
            </details>
            <a href="/versions/" className="group mt-2 inline-flex min-h-12 items-center gap-2 font-semibold text-accent-ink underline decoration-2 underline-offset-4">
              {f.allVersions}
              <IconArrow className="size-4 shrink-0 transition-transform group-hover:translate-x-0.5" />
            </a>
          </Reveal>
          <Reveal i={1}>
            <h3 className="text-xl font-bold">{t.download.guideTitle}</h3>
            <p className="mt-2 text-muted">{t.download.guideSub}</p>
            <ol className="mt-6 grid gap-5">
              {t.download.steps.map((s, i) => (
                <li key={i} className="flex gap-4">
                  <span className="grid size-10 shrink-0 place-items-center rounded-full bg-ink font-bold text-white">{i + 1}</span>
                  <div>
                    <p className="font-bold">{s.title}</p>
                    <p className="mt-1 text-muted">{s.body}</p>
                  </div>
                </li>
              ))}
            </ol>
            <p className="mt-6 border-t border-line pt-5 text-sm text-muted">{t.download.verify}</p>
            <p className="mt-2 text-sm text-muted">
              {t.download.upgrade}{" "}
              <a href="/versions/#update" className="inline-flex min-h-12 items-center font-semibold text-accent-ink underline underline-offset-4 sm:min-h-0">
                {t.download.upgradeLink}
              </a>
            </p>
          </Reveal>
        </div>
      </section>
      )}

      {/* Footer meta */}
      <div className="mx-auto mt-10 grid max-w-[1200px] gap-8 px-2 text-sm text-muted md:grid-cols-[1fr_auto] md:items-end">
        <div className="grid gap-4">
          <Logo />
          <p className="max-w-xl">{f.disclaimer}</p>
          <p className="flex flex-wrap gap-x-6 gap-y-2">
            <span>{f.license}</span>
            <a href="/check/" className="font-semibold text-accent-ink underline underline-offset-4">
              {t.check.kicker}
            </a>
            <a href="/articles/" className="font-semibold text-accent-ink underline underline-offset-4">
              {t.articles.kicker}
            </a>
            <a href="/versions/" className="font-semibold text-accent-ink underline underline-offset-4">
              {t.versions.kicker}
            </a>
            {RELEASE.contactEmail && (
              <span>
                {f.contact}:{" "}
                <a href={`mailto:${RELEASE.contactEmail}`} className="font-semibold text-accent-ink underline underline-offset-4">
                  {RELEASE.contactEmail}
                </a>
              </span>
            )}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-3">
          <a href="tel:1441" className="btn btn-ghost text-base text-ink">
            <IconPhone className="size-5" />
            {f.hotline}
          </a>
          <a href="#top" className="btn btn-ghost text-base text-ink">
            {f.top}
          </a>
        </div>
      </div>
    </footer>
  );
}
