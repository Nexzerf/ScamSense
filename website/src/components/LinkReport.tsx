"use client";

import { m } from "framer-motion";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { createPortal } from "react-dom";
import checkApi from "@/data/check-api.json";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import {
  IconAlert, IconArrow, IconBuilding, IconCalendar, IconCheck, IconChevron, IconClose, IconCopy, IconEye, IconInfo, IconList,
  IconPhone, IconRestart, IconShieldAlert, IconShieldCheck, IconStructure,
} from "./Icons";

const API = checkApi.url.replace(/\/$/, "");
const ease = [0.22, 1, 0.36, 1] as const;

/** A link's own check (POST /check/url, also inside a message's answer). No score: it is not calibrated. */
export type LinkVerdict = "dangerous" | "suspicious" | "no_known_risk" | "unknown";
export type Evidence = { source: string; kind: "risk" | "info"; code: string; title: string; detail: string };
export type LinkResult = {
  verdict: LinkVerdict;
  displayHost: string;
  asciiHost: string;
  registrableDomain: string | null;
  scheme?: string;
  path?: string;
  checks: { structure: string; feeds: string; domainAge?: string; destination: string };
  evidence: Evidence[];
  advice: string[];
  feeds: { name: string; state: string; snapshot: string | null }[];
  domain?: { registered: string; ageDays: number | null };
  officialOwner?: string;
  /** A short link that was followed: where it came from; scanUrl is the destination to open. */
  shortLink?: { from: string; steps: number };
  scanUrl?: string;
};

/** Cloudflare's answer about one scan, as check-api passes it on. */
export type Scan = {
  status: "pending" | "done" | "failed";
  finalUrl?: string | null;
  title?: string | null;
  malicious?: boolean | null;
  phishing?: string[];
  scannedAt?: string | null;
  screenshot?: string | null;
  reportUrl?: string;
  errors?: string[];
  reused?: boolean;
  submittedUrl?: string | null;
  gambling?: boolean;
  /** "empty": the rendered page had (almost) nothing to judge, e.g. a loading screen. "blocked": only a bot check was shown. */
  content?: "ok" | "empty" | "blocked" | "unknown";
};

export type ScanState =
  | { k: "off" }
  | { k: "idle" }
  | { k: "running"; sent?: string; since: number }
  | { k: "done"; scan: Scan; sent: string }
  | { k: "error"; code: string; errors?: string[] };

/**
 * Cloudflare's URL Scanner, shared by the preview and the summary tiles. [auto]: start on its own (the
 * link looked suspicious or unknown); otherwise wait for the visitor's button. A "busy" answer (one scan
 * per 10 s on the free plan) is retried by itself a few times.
 */
/** The chat app a link came from: the page is opened as that app's browser on an Android phone. */
export type OpenedFrom = "line" | "telegram" | "messenger" | "android";
export const OPENED_FROM: { id: OpenedFrom; name?: string }[] = [
  { id: "line", name: "LINE" }, { id: "telegram", name: "Telegram" }, { id: "messenger", name: "Messenger" }, { id: "android" },
];

export function useScan(url: string, available: boolean, auto: boolean, from: OpenedFrom) {
  const [st, setSt] = useState<ScanState>(available ? { k: "idle" } : { k: "off" });
  const started = useRef(false);
  const gone = useRef(false);
  useEffect(() => () => { gone.current = true; }, []);

  const start = () => {
    if (started.current) return;
    started.current = true;
    const since = Date.now();
    setSt({ k: "running", since });
    const submit = async (attempt: number): Promise<void> => {
      try {
        const res = await fetch(`${API}/check/url/scan`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ url, from }) });
        const o = await res.json();
        if (res.ok && o.scan) return poll(o.scan, o.sentUrl);
        if (o.error === "scan_busy" && attempt < 4) {
          await new Promise((r) => setTimeout(r, Math.min(15, Math.max(3, Number(o.retryAfter) || 10)) * 1000));
          return submit(attempt + 1);
        }
        setSt({ k: "error", code: String(o.error ?? "scan_failed") });
      } catch {
        // No answer: the server may be waking up. Try again a few times before giving up.
        if (attempt < 4 && !gone.current) {
          await new Promise((r) => setTimeout(r, 6000));
          return submit(attempt + 1);
        }
        setSt({ k: "error", code: "network" });
      }
    };
    const poll = async (id: string, sent: string) => {
      setSt({ k: "running", sent, since });
      await new Promise((r) => setTimeout(r, 10000));
      while (!gone.current) {
        try {
          const res = await fetch(`${API}/check/url/scan/${id}`);
          if (res.ok) {
            const scan = (await res.json()) as Scan;
            if (scan.status !== "pending") { setSt({ k: "done", scan, sent }); return; }
          }
        } catch { /* try again */ }
        if (Date.now() - since > 150_000) { setSt({ k: "error", code: "timeout" }); return; }
        await new Promise((r) => setTimeout(r, 6000));
      }
    };
    void submit(0);
  };

  useEffect(() => {
    if (available && auto) start();
    // eslint-disable-next-line react-hooks/exhaustive-deps -- once per result
  }, []);

  const retry = () => { started.current = false; start(); };
  return { st, start, retry };
}

/**
 * What the opened page shows: a scam or gambling page (bad), or a loading screen / blank page with
 * nothing to judge (empty: it can vouch for nothing). Shared by the link report and a message's links.
 */
export function pageFindings(st: ScanState) {
  const page = st.k === "done" ? st.scan : null;
  const pageGambling = !!page && page.status === "done" && page.gambling === true;
  const pageBad = !!page && page.status === "done" && (page.malicious === true || (page.phishing?.length ?? 0) > 0 || pageGambling);
  const pageEmpty = !!page && page.status === "done" && !pageBad && page.content === "empty";
  // Ordinary sites use bot checks too: no warning sign, but the page was not seen, so it is not "clean".
  const pageBlocked = !!page && page.status === "done" && !pageBad && page.content === "blocked";
  return { page, pageGambling, pageBad, pageEmpty, pageBlocked };
}

type Tone = "good" | "bad" | "warn" | "muted" | "busy";

/** Status text colours (the site's own alert colours); "muted" is for "could not check" / "not needed". */
const TONE_TEXT: Record<Tone, string> = {
  good: "text-[#0A5636]",
  bad: "text-[#9B1C1C]",
  warn: "text-amber-ink",
  muted: "text-muted font-normal",
  busy: "text-accent-ink",
};

const HEAD: Record<LinkVerdict, { bg: string; ink: string }> = {
  dangerous: { bg: "bg-[#FDEDED]", ink: "text-[#9B1C1C]" },
  suspicious: { bg: "bg-amber-soft", ink: "text-amber-ink" },
  // Never green: "no risk found in what was checked" is not "safe".
  no_known_risk: { bg: "bg-accent-soft", ink: "text-accent-ink" },
  unknown: { bg: "bg-canvas", ink: "text-ink" },
};

/** Findings that are evidence in themselves; everything else is a warning sign, shown after them. */
const STRONG = new Set(["feed_malware", "feed_phishing", "apk", "brand_lookalike", "mixed_scripts", "page_malicious", "page_gambling", "gambling_name"]);

type Rp = ReturnType<typeof useI18n>["t"]["check"]["report"];

function ageText(days: number, r: Rp) {
  if (days >= 730) return fmt(r.years, { n: Math.floor(days / 365) });
  if (days >= 60) return fmt(r.months, { n: Math.floor(days / 30) });
  if (days === 0) return r.today;
  return fmt(r.days, { n: days });
}

function Section({ id, title, children, note }: { id: string; title: string; children: ReactNode; note?: ReactNode }) {
  return (
    <section aria-labelledby={id} className="py-6">
      <h3 id={id} className="text-[17px] font-bold leading-snug sm:text-lg">{title}</h3>
      {note}
      {children}
    </section>
  );
}

/**
 * A link's answer as a report. Read top to bottom: the verdict and the site, why to be careful, what to
 * do, each check, the page itself, the facts, then the actions. One surface, no boxes inside it.
 */
export function LinkReport({ r, url, from = "line", headRef, onAgain }: { r: LinkResult; url: string; from?: OpenedFrom; headRef: React.RefObject<HTMLHeadingElement | null>; onAgain: () => void }) {
  const { t, lang } = useI18n();
  const c = t.check;
  const rp = c.report;
  const available = r.checks.destination === "available";
  // Opened automatically unless the link is already settled (listed as dangerous) or a confirmed
  // official site: a gambling site on an old, unlisted domain otherwise looks "no risk found".
  const autoScan = available && r.verdict !== "dangerous" && !r.officialOwner;
  const scan = useScan(r.scanUrl ?? url, available, autoScan, from);
  const st = scan.st;
  const [checkedAt] = useState(() => new Date());
  const [copied, setCopied] = useState(false);

  // The page itself, as the scanner's browser saw it, settles a doubtful link.
  const { page, pageGambling, pageBad, pageEmpty, pageBlocked } = pageFindings(st);
  // The page is being opened: no verdict yet, so the answer doesn't flip from "no risk" to "dangerous".
  const pending = autoScan && (st.k === "idle" || st.k === "running");
  const verdict: LinkVerdict = pageBad ? "dangerous" : pageEmpty && r.verdict === "no_known_risk" ? "unknown" : r.verdict;
  const head = HEAD[verdict];
  const risky = verdict === "dangerous" || verdict === "suspicious";
  const locale = lang === "th" ? "th-TH" : "en-GB";
  const when = (d: Date) => d.toLocaleString(locale, { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });

  // ---- why to be careful: evidence first, then warning signs
  const reasons: Evidence[] = [
    ...(pageGambling ? [{ source: "page", kind: "risk" as const, code: "page_gambling", title: rp.reasonGambling, detail: rp.reasonGamblingDetail }] : []),
    ...(pageBad && !pageGambling ? [{ source: "page", kind: "risk" as const, code: "page_malicious", title: rp.reasonPage,
      detail: (page?.phishing?.length ? fmt(rp.reasonPageBrand, { brand: page.phishing.join(", ") }) + " " : "") + rp.reasonPageDetail }] : []),
    ...r.evidence.filter((e) => e.kind === "risk"),
    ...(pageEmpty ? [{ source: "page", kind: "risk" as const, code: "page_empty", title: rp.reasonEmpty, detail: rp.reasonEmptyDetail }] : []),
  ].sort((a, b) => Number(STRONG.has(b.code)) - Number(STRONG.has(a.code)));
  const anyStrong = reasons.some((e) => STRONG.has(e.code));

  // ---- each check, as one row
  const has = (code: string) => r.evidence.some((e) => e.code === code);
  const structureRisks = r.evidence.filter((e) => e.kind === "risk" && e.source === "structure");
  const feedHit = r.evidence.some((e) => e.source === "feed");
  const official = r.evidence.find((e) => e.source === "official");
  const rows: { icon: ReactNode; label: string; value: string; tone: Tone }[] = [
    {
      icon: <IconStructure className="size-5" />, label: rp.tiles.structure,
      value: structureRisks.length ? fmt(rp.structureN, { n: structureRisks.length }) : rp.structureOk,
      tone: structureRisks.some((e) => STRONG.has(e.code)) ? "bad" : structureRisks.length ? "warn" : "good",
    },
    {
      icon: <IconList className="size-5" />, label: rp.tiles.feeds,
      value: feedHit ? rp.listed : r.checks.feeds === "completed" ? rp.notListed : rp.unavailable,
      tone: feedHit ? "bad" : r.checks.feeds === "completed" ? "good" : "muted",
    },
  ];
  if (r.checks.domainAge && r.checks.domainAge !== "not_requested") {
    const days = r.domain?.ageDays;
    rows.push({
      icon: <IconCalendar className="size-5" />, label: rp.tiles.age,
      value: days != null ? (days === 0 ? rp.today : fmt(rp.ageValue, { age: ageText(days, rp) }))
        : has("domain_unregistered") ? rp.unregistered : r.checks.domainAge === "not_applicable" ? rp.notNeeded : rp.unavailable,
      tone: has("domain_new") ? "warn" : days != null ? (days >= 365 ? "good" : "warn") : "muted",
    });
  }
  rows.push({
    icon: <IconBuilding className="size-5" />, label: rp.tiles.official,
    value: official ? (r.officialOwner ?? rp.yes) : rp.notOnList,
    tone: official ? (official.code === "official_platform" ? "warn" : "good") : "muted",
  });
  if (st.k !== "off") {
    rows.push({
      icon: <IconEye className="size-5" />, label: rp.tiles.page,
      value: st.k === "running" ? rp.scanning : st.k === "idle" ? rp.notOpened
        : st.k === "error" || page?.status === "failed" ? rp.unavailable : pageGambling ? rp.pageGambling : pageBad ? rp.pageBad : pageEmpty ? rp.pageEmpty : pageBlocked ? rp.pageBlocked : page?.malicious === false ? rp.pageClean : rp.noVerdict,
      tone: st.k === "running" || pending ? "busy" : pageBad ? "bad" : pageEmpty ? "warn" : page?.malicious === false && !pageBlocked ? "good" : "muted",
    });
  }

  const copy = async () => {
    try { await navigator.clipboard.writeText(r.displayHost); setCopied(true); setTimeout(() => setCopied(false), 2000); } catch { /* not allowed */ }
  };
  const finalUrl = page?.status === "done" ? page.finalUrl : null;
  const moved = !!finalUrl && finalUrl.replace(/\/$/, "") !== `${r.scheme ?? "https"}://${r.asciiHost}${r.path ?? "/"}`.replace(/\/$/, "");

  return (
    <m.div data-motion initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -8 }} transition={{ duration: 0.35, ease }} className="mt-8 scroll-mt-28">
      <article className="rounded-xl bg-white px-4 ring-1 ring-line sm:px-6">
        {/* 1. verdict and site */}
        <header className="pb-6 pt-5">
          {pending ? (
            <div role="status" className="rounded-lg bg-canvas px-4 py-3.5">
              <div className="flex items-center gap-2.5">
                <span aria-hidden="true" className="inline-block size-6 shrink-0 animate-spin rounded-full border-[2.5px] border-accent border-r-transparent motion-reduce:animate-none" />
                <h2 ref={headRef} tabIndex={-1} className="scroll-mt-44 text-[26px] font-bold leading-tight text-ink focus:outline-none sm:text-[28px]">{rp.pendingTitle}</h2>
              </div>
              <p className="mt-1 text-[15px] leading-relaxed text-muted">{rp.pendingSub}</p>
            </div>
          ) : (
          <div className={`rounded-lg px-4 py-3.5 ${head.bg}`}>
            <div className="flex items-center gap-2.5">
              {risky ? <IconShieldAlert className={`size-7 shrink-0 ${head.ink}`} /> : verdict === "no_known_risk" ? <IconShieldCheck className={`size-7 shrink-0 ${head.ink}`} /> : <IconInfo className={`size-7 shrink-0 ${head.ink}`} />}
              <h2 ref={headRef} tabIndex={-1} className={`scroll-mt-44 text-[26px] font-bold leading-tight focus:outline-none sm:text-[28px] ${head.ink}`}>
                {rp.verdict[verdict]}
              </h2>
            </div>
            <p className={`mt-1 text-[15px] leading-relaxed ${head.ink}`}>{pageGambling ? rp.byGambling : pageBad && r.verdict !== "dangerous" ? rp.byPage : pageEmpty && r.verdict === "no_known_risk" ? rp.byEmpty : rp.sub[verdict]}</p>
          </div>
          )}

          <div className="mt-4 flex items-start gap-3">
            <div className="min-w-0 flex-1">
              <p className="text-[13px] text-muted">{r.shortLink ? <>{rp.destOf} <span dir="ltr" className="break-all">{r.shortLink.from}</span></> : rp.website}</p>
              {/* The real site, as text: never a link to open. Shown in full, so a look-alike can't hide. */}
              <p dir="ltr" className="mt-0.5 break-all text-[17px] font-semibold leading-snug text-ink">{r.displayHost}</p>
            </div>
            <button type="button" onClick={copy} className="inline-flex min-h-11 shrink-0 items-center gap-1.5 rounded-lg px-3 text-[14px] font-semibold text-accent-ink ring-1 ring-line hover:bg-canvas">
              {copied ? <IconCheck className="size-4" /> : <IconCopy className="size-4" />}
              {copied ? rp.copied : rp.copy}
            </button>
          </div>
          {r.scheme === "http" && (
            <p className="mt-2 flex gap-1.5 text-[14px] text-amber-ink"><IconAlert className="mt-0.5 size-4 shrink-0" />{rp.noHttps}</p>
          )}
          <p className="mt-2 text-[13px] text-muted">{fmt(rp.checkedAt, { when: when(checkedAt) })}</p>
        </header>

        <div className="divide-y divide-line border-t border-line">
          {/* 2. why to be careful */}
          {!pending && reasons.length > 0 && (
            <Section id="rep-why" title={rp.reasonsTitle}
              note={!anyStrong ? <p className="mt-1 text-[14px] leading-relaxed text-muted">{rp.signalsNote}</p> : undefined}>
              <ul lang="th" className="mt-2 divide-y divide-line">
                {reasons.map((e, i) => (
                  <li key={`${e.code}-${i}`}>
                    <details className="group">
                      <summary className="flex min-h-12 cursor-pointer list-none items-center gap-3 py-2.5 [&::-webkit-details-marker]:hidden">
                        <IconAlert className={`size-5 shrink-0 ${STRONG.has(e.code) ? "text-[#C81E1E]" : "text-amber-ink"}`} />
                        <span className="flex-1 text-[15px] font-semibold leading-snug">{e.title}</span>
                        <IconChevron className="size-4 shrink-0 text-muted transition-transform group-open:rotate-180" />
                      </summary>
                      <p className="pb-3 pl-8 text-[14px] leading-relaxed text-muted">{e.detail}</p>
                    </details>
                  </li>
                ))}
              </ul>
            </Section>
          )}

          {/* 3. what to do */}
          {!pending && (
          <Section id="rep-do" title={rp.adviceTitle}>
            <ul lang="th" className="mt-3 grid gap-2.5">
              {rp.advice[verdict].map((a) => (
                <li key={a} className="flex gap-2.5 text-[15px] leading-relaxed">
                  <IconArrow className={`mt-[3px] size-4 shrink-0 ${risky ? head.ink : "text-accent-ink"}`} />
                  <span>{a}</span>
                </li>
              ))}
            </ul>
          </Section>
          )}

          {/* 4. each check */}
          <Section id="rep-checks" title={rp.checksTitle}>
            <ul className="mt-2 divide-y divide-line">
              {rows.map((x) => (
                <li key={x.label} className="flex min-h-12 items-center gap-3 py-2.5">
                  <span aria-hidden="true" className="shrink-0 text-muted">{x.icon}</span>
                  <span className="flex-1 text-[15px] leading-snug">{x.label}</span>
                  <span className={`max-w-[55%] text-right text-[14px] font-semibold leading-snug ${TONE_TEXT[x.tone]}`}>{x.value}</span>
                </li>
              ))}
            </ul>
          </Section>

          {/* 5. the page itself */}
          {st.k !== "off" && (
            <Section id="rep-page" title={rp.previewTitle}>
              <PagePreview st={st} pageBad={pageBad} onStart={scan.start} onRetry={scan.retry} when={when} />
            </Section>
          )}

          {/* 6. facts */}
          <Section id="rep-facts" title={rp.factsTitle}>
            <dl className="mt-2 divide-y divide-line">
              <Row k={rp.website} v={<span dir="ltr">{r.displayHost}</span>} />
              {r.shortLink && <Row k={rp.shortFrom} v={<span dir="ltr">{r.shortLink.from}</span>} />}
              {r.domain?.registered && (
                <Row k={rp.registeredOn} v={`${new Date(r.domain.registered).toLocaleDateString(locale, { day: "numeric", month: "short", year: "numeric" })}${r.domain.ageDays != null ? ` (${ageText(r.domain.ageDays, rp)})` : ""}`} />
              )}
              {r.officialOwner && <Row k={rp.owner} v={r.officialOwner} />}
              {moved && finalUrl && <Row k={rp.endedAt} v={<span dir="ltr">{finalUrl}</span>} />}
            </dl>
            <details className="group mt-1">
              <summary className="flex min-h-11 cursor-pointer list-none items-center gap-1.5 text-[14px] font-semibold text-accent-ink [&::-webkit-details-marker]:hidden">
                {rp.techTitle}
                <IconChevron className="size-4 transition-transform group-open:rotate-180" />
              </summary>
              <dl className="divide-y divide-line">
                <Row k={rp.checkedLink} v={<span dir="ltr">{`${r.scheme ?? "https"}://${r.displayHost}${r.path ?? ""}`}</span>} />
                {r.asciiHost !== r.displayHost && <Row k={c.link.ascii} v={<span dir="ltr">{r.asciiHost}</span>} />}
                {r.registrableDomain && <Row k={c.link.registrable} v={<span dir="ltr">{r.registrableDomain}</span>} />}
                {finalUrl && !moved && <Row k={rp.endedAt} v={<span dir="ltr">{finalUrl}</span>} />}
                {page?.status === "done" && page.title && <Row k={rp.pageTitle} v={page.title} />}
                {page?.status === "done" && !page.reused && (
                  <Row k={rp.openedAs} v={from === "android" ? rp.openedAsPhone : fmt(rp.openedAsApp, { app: OPENED_FROM.find((o) => o.id === from)?.name ?? "" })} />
                )}
              </dl>
            </details>
          </Section>

          {/* 7. actions */}
          <div className="grid gap-3 py-6 sm:grid-cols-2">
            <button type="button" onClick={onAgain} className="btn btn-primary !min-h-12 !rounded-lg !shadow-none">
              <IconRestart className="size-5" />
              {c.link.again}
            </button>
            {(risky || verdict === "unknown") && (
              <a href="tel:1441" className="btn btn-ghost !min-h-12 !rounded-lg text-ink">
                <IconPhone className="size-5" />
                {c.result.call}
              </a>
            )}
          </div>
        </div>
      </article>
    </m.div>
  );
}

function Row({ k, v }: { k: string; v: ReactNode }) {
  return (
    <div className="grid gap-0.5 py-3 sm:grid-cols-[11rem_1fr] sm:gap-4">
      <dt className="text-[14px] text-muted">{k}</dt>
      <dd className="min-w-0 break-words text-[15px] leading-relaxed text-ink [overflow-wrap:anywhere]">{v}</dd>
    </div>
  );
}

/** A small preview of the page; tap to see it whole. Never more prominent than the verdict. */
export function PagePreview({ st, pageBad, onStart, onRetry, when }: { st: ScanState; pageBad: boolean; onStart: () => void; onRetry: () => void; when: (d: Date) => string }) {
  const { t } = useI18n();
  const sc = t.check.scan;
  const rp = t.check.report;
  const [imgFailed, setImgFailed] = useState(false);
  const [open, setOpen] = useState(false);
  const [now, setNow] = useState(Date.now());
  const closeRef = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    if (st.k !== "running") return;
    const i = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(i);
  }, [st.k]);
  useEffect(() => {
    if (!open) return;
    closeRef.current?.focus();
    const onKey = (e: KeyboardEvent) => { if (e.key === "Escape") setOpen(false); };
    document.addEventListener("keydown", onKey);
    return () => document.removeEventListener("keydown", onKey);
  }, [open]);

  const s = st.k === "done" ? st.scan : null;
  const img = s?.status === "done" && s.screenshot && !imgFailed ? `${API}${s.screenshot}` : null;
  const scanned = s?.scannedAt ? when(new Date(s.scannedAt)) : "";

  if (st.k === "idle")
    return (
      <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
        <p className="text-[14px] text-muted">{rp.publicShort}</p>
        <button type="button" onClick={onStart} className="btn btn-ghost !min-h-12 !rounded-lg">
          <IconEye className="size-5" />
          {rp.open}
        </button>
      </div>
    );
  if (st.k === "running")
    return (
      <div role="status" className="mt-3">
        <div className="h-44 animate-pulse rounded-lg bg-canvas sm:h-52 sm:w-72" />
        <p className="mt-2 text-[14px] text-muted">{rp.opening} <span className="tabular-nums">{Math.round((now - st.since) / 1000)} {sc.seconds}</span></p>
      </div>
    );
  if (st.k === "error" || s?.status === "failed")
    return (
      <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
        <p className="text-[14px] text-muted">{st.k === "error" ? ((rp.errors as Record<string, string>)[st.code] ?? rp.errors.scan_failed) : rp.failed}</p>
        {st.k === "error" && <button type="button" onClick={onRetry} className="btn btn-ghost !min-h-12 !rounded-lg">{sc.retry}</button>}
      </div>
    );

  return (
    <div className="mt-3">
      {img ? (
        <button type="button" onClick={() => setOpen(true)} aria-label={rp.enlarge} className="block w-full overflow-hidden rounded-lg ring-1 ring-line sm:w-72">
          {/* eslint-disable-next-line @next/next/no-img-element -- a one-off image from the checking server */}
          <img src={img} alt={sc.screenshotAlt} onError={() => setImgFailed(true)} className="h-44 w-full object-cover object-top sm:h-52" />
        </button>
      ) : (
        <p className="text-[14px] text-muted">{rp.noScreenshot}</p>
      )}
      <div className="mt-2 flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
        <p className={`text-[14px] font-semibold ${pageBad ? "text-[#9B1C1C]" : s?.content === "empty" ? "text-amber-ink" : s?.malicious === false && s.content !== "blocked" ? "text-[#0A5636]" : "text-muted"}`}>
          {s?.gambling ? rp.pageIsGambling : pageBad ? rp.pageIsBad : s?.content === "empty" ? rp.pageIsEmpty : s?.content === "blocked" ? rp.pageIsBlocked : s?.malicious === false ? rp.pageIsClean : rp.pageNoVerdict}
        </p>
        <p className="text-[13px] text-muted">
          {scanned && fmt(s?.reused ? rp.latestAt : rp.scannedAt, { when: scanned })}
          {img && <> · {rp.tapToEnlarge}</>}
        </p>
      </div>

      {open && img && createPortal(
        <div role="dialog" aria-modal="true" aria-label={sc.screenshotAlt} onClick={() => setOpen(false)}
          className="fixed inset-0 z-[100] flex items-center justify-center bg-ink/80 p-4">
          <button ref={closeRef} type="button" onClick={() => setOpen(false)} aria-label={rp.close}
            className="absolute right-3 top-3 grid size-12 place-items-center rounded-lg bg-white text-ink">
            <IconClose className="size-6" />
          </button>
          {/* eslint-disable-next-line @next/next/no-img-element -- the same image, full size */}
          <img src={img} alt={sc.screenshotAlt} onClick={(e) => e.stopPropagation()} className="max-h-[88vh] max-w-full rounded-lg bg-white object-contain" />
        </div>,
        document.body,
      )}
    </div>
  );
}
