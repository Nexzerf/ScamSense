"use client";

import { useState } from "react";
import { compareVersions, RELEASE, sizeOf, VERSIONS, type Version } from "@/data/release";
import { fmt, useI18n, type Lang } from "@/i18n/I18nProvider";
import { DownloadButton, ReleaseFacts } from "./Download";
import { Footer } from "./Footer";
import { IconArrow, IconCheck, IconCopy, IconDownload } from "./Icons";
import { Navbar } from "./Navbar";
import { PageMeta } from "./PageMeta";
import { Reveal } from "./Reveal";

/** "8 ธันวาคม 2569" / "8 December 2026", read as a calendar date (no time zone shift). */
const dateLabel = (iso: string, lang: Lang) =>
  new Intl.DateTimeFormat(lang === "th" ? "th-TH" : "en-GB", { day: "numeric", month: "long", year: "numeric", timeZone: "UTC" }).format(
    new Date(`${iso}T00:00:00Z`),
  );

export function VersionsView() {
  const { t, lang } = useI18n();
  const v = t.versions;
  const [latest, ...older] = VERSIONS;
  // Builds from sameKeySince on share one signing key and install over each other;
  // anything older needs the old app removed first.
  const sameKey = older.filter((x) => compareVersions(x.version, RELEASE.sameKeySince) >= 0);
  const lastOtherKey = older.find((x) => compareVersions(x.version, RELEASE.sameKeySince) < 0);
  const oldest = VERSIONS[VERSIONS.length - 1];

  return (
    <>
      <PageMeta page="versions" />
      <Navbar onHome={false} />
      <main id="main" className="px-3 sm:px-6">
        <div className="mx-auto max-w-[1200px]">
          {/* Heading */}
          <header id="top" className="px-2 pb-10 pt-8 md:pb-14 md:pt-14">
            <a href="/" className="enter group inline-flex min-h-12 items-center gap-2 font-semibold text-accent-ink" style={{ "--d": "0ms" } as React.CSSProperties}>
              <IconArrow className="size-4 rotate-180 transition-transform group-hover:-translate-x-0.5" />
              {v.back}
            </a>
            <p className="enter mt-6 flex items-center gap-3 text-sm font-semibold tracking-wide text-accent-ink" style={{ "--d": "60ms" } as React.CSSProperties}>
              <span aria-hidden="true" className="h-0.5 w-7 rounded-full bg-accent" />
              {v.kicker}
            </p>
            <h1 className="enter mt-3 text-[2rem] font-bold leading-tight sm:text-5xl" style={{ "--d": "120ms" } as React.CSSProperties}>
              {v.title}
            </h1>
            <p className="enter mt-4 max-w-2xl text-lg text-muted" style={{ "--d": "180ms" } as React.CSSProperties}>
              {v.sub}
            </p>
          </header>

          {/* Latest: the one to install */}
          <Reveal>
            <section aria-labelledby="latest-title" className="rounded-[var(--radius-panel)] bg-white px-5 py-10 ring-1 ring-line sm:px-10 md:py-12 lg:px-14">
              <div className="flex flex-wrap items-center gap-3">
                <span className="inline-flex items-center gap-2 rounded-full bg-accent-soft px-3 py-1 text-sm font-bold text-accent-ink">
                  <span className="relative grid size-2 place-items-center" aria-hidden="true">
                    <span className="anim-ping absolute size-2 rounded-full bg-accent" />
                    <span className="size-2 rounded-full bg-accent" />
                  </span>
                  {v.latest}
                </span>
                <span className="text-sm text-muted">{fmt(v.released, { date: dateLabel(latest.date, lang) })}</span>
              </div>
              <h2 id="latest-title" className="mt-4 text-4xl font-bold sm:text-5xl">
                v{latest.version}
              </h2>
              <div className="mt-8 grid gap-10 lg:grid-cols-[1.1fr_1fr] lg:gap-14">
                <div>
                  <h3 className="font-bold">{v.whatsNew}</h3>
                  <Notes items={latest.notes[lang]} />
                  <DownloadButton className="mt-8 w-full !min-h-14 text-lg sm:w-auto" />
                </div>
                <div className="rounded-2xl bg-canvas p-5 sm:p-6">
                  <ReleaseFacts />
                </div>
              </div>
            </section>
          </Reveal>

          {/* For people who already have an older build */}
          <Reveal>
            <section id="update" aria-labelledby="update-title" className="mt-6 scroll-mt-24 rounded-[var(--radius-panel)] bg-ink px-5 py-10 text-white sm:px-10 md:py-12 lg:px-14">
              <h2 id="update-title" className="text-2xl font-bold sm:text-3xl">
                {v.checkTitle}
              </h2>
              <p className="mt-3 max-w-3xl text-lg text-white/80">{v.checkWhere}</p>
              <ul className="mt-8 grid gap-3 md:grid-cols-3">
                <UpdateCase tone="ok" head={fmt(v.sameHead, { latest: `v${latest.version}` })} body={v.sameBody} />
                {sameKey.length > 0 && (
                  <UpdateCase
                    tone="ok"
                    head={fmt(v.overHead, { from: `v${sameKey[sameKey.length - 1].version}`, to: `v${sameKey[0].version}` })}
                    body={v.overBody}
                  />
                )}
                {lastOtherKey && <UpdateCase tone="warn" head={fmt(v.reinstallHead, { old: `v${lastOtherKey.version}` })} body={v.reinstallBody} />}
              </ul>
              <DownloadButton className="mt-8 w-full sm:w-auto" />
            </section>
          </Reveal>

          {/* Older builds, newest first */}
          <section aria-labelledby="older-title" className="px-2 pt-20 md:pt-28">
            <Reveal className="mb-10 max-w-2xl">
              <h2 id="older-title" className="text-[1.75rem] font-bold sm:text-4xl">
                {v.older}
              </h2>
              <p className="mt-3 text-lg text-muted">{v.olderSub}</p>
            </Reveal>
            <ol className="relative grid gap-5 before:absolute before:bottom-6 before:left-[0.6875rem] before:top-6 before:w-0.5 before:bg-line md:before:left-[11.6875rem]">
              {older.map((x, i) => (
                <OlderVersion key={x.version} x={x} i={i} />
              ))}
            </ol>
            <Reveal>
              <p className="mt-8 pl-10 text-muted md:pl-[13.5rem]">{fmt(v.earlier, { old: `v${oldest.version}` })}</p>
            </Reveal>
          </section>
        </div>
      </main>
      <Footer install={false} />
    </>
  );
}

function Notes({ items }: { items: string[] }) {
  return (
    <ul className="mt-3 grid gap-2.5">
      {items.map((c) => (
        <li key={c} className="flex gap-3">
          <IconCheck className="mt-1 size-5 shrink-0 text-accent" />
          <span>{c}</span>
        </li>
      ))}
    </ul>
  );
}

function UpdateCase({ tone, head, body }: { tone: "ok" | "warn"; head: string; body: string }) {
  return (
    <li className="rounded-2xl bg-white/[0.07] p-5 ring-1 ring-white/10">
      <p className={`flex items-center gap-2 font-bold ${tone === "warn" ? "text-amber" : "text-white"}`}>
        <span aria-hidden="true" className={`size-2.5 shrink-0 rounded-full ${tone === "warn" ? "bg-amber" : "bg-[#5b8cff]"}`} />
        {head}
      </p>
      <p className="mt-2 text-white/80">{body}</p>
    </li>
  );
}

function OlderVersion({ x, i }: { x: Version; i: number }) {
  const { t, lang } = useI18n();
  const [copied, setCopied] = useState(false);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(x.sha256);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {}
  };
  const size = sizeOf(x.bytes);
  return (
    <Reveal as="li" i={i} className="relative grid gap-3 pl-10 md:grid-cols-[11rem_1fr] md:gap-10 md:pl-0">
      {/* Timeline dot */}
      <span
        aria-hidden="true"
        className="absolute left-1.5 top-7 size-3 rounded-full bg-white ring-[3px] ring-line md:left-[11.375rem]"
      />
      <div className="md:pt-5 md:text-right">
        <p className="text-2xl font-bold">v{x.version}</p>
        <p className="text-sm text-muted">{dateLabel(x.date, lang)}</p>
      </div>
      <div className="rounded-2xl bg-white p-5 ring-1 ring-line sm:p-6 md:ml-6">
        <Notes items={x.notes[lang]} />
        <div className="mt-5 flex flex-wrap items-center gap-x-4 gap-y-3 border-t border-line pt-5">
          <a href={x.file} download className="btn btn-ghost !min-h-12 whitespace-nowrap text-base text-ink">
            <IconDownload className="btn-icon size-5 shrink-0" />
            {fmt(t.versions.olderDownload, { v: x.version })}
          </a>
          {size && <span className="whitespace-nowrap text-sm text-muted">APK · {size}</span>}
        </div>
        {x.sha256 && (
          <div className="mt-3 flex items-start gap-2">
            <code className="min-w-0 flex-1 break-all rounded-xl bg-canvas px-3 py-2 font-mono text-[0.75rem] leading-relaxed text-muted">
              <span className="font-sans font-semibold text-ink">SHA-256 </span>
              {x.sha256}
            </code>
            <button type="button" onClick={copy} className="btn btn-ghost !min-h-12 !px-3 text-sm" aria-live="polite">
              {copied ? <IconCheck className="size-5" /> : <IconCopy className="size-5" />}
              <span className="sr-only sm:not-sr-only">{copied ? t.download.copied : t.download.copy}</span>
            </button>
          </div>
        )}
      </div>
    </Reveal>
  );
}
