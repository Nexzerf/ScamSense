"use client";

import { m } from "framer-motion";
import { useEffect, useRef, useState, type ReactNode } from "react";
import checkApi from "@/data/check-api.json";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import {
  IconAlert, IconBuilding, IconCalendar, IconEye, IconInfo, IconList, IconLock, IconPhone,
  IconRestart, IconShieldAlert, IconShieldCheck, IconStructure,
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
};

/** Cloudflare's answer about one scan, as check-api passes it on. */
type Scan = {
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
};

type ScanState =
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
function useScan(url: string, available: boolean, auto: boolean) {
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
        const res = await fetch(`${API}/check/url/scan`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ url }) });
        const o = await res.json();
        if (res.ok && o.scan) return poll(o.scan, o.sentUrl);
        if (o.error === "scan_busy" && attempt < 4) {
          await new Promise((r) => setTimeout(r, Math.min(15, Math.max(3, Number(o.retryAfter) || 10)) * 1000));
          return submit(attempt + 1);
        }
        setSt({ k: "error", code: String(o.error ?? "scan_failed") });
      } catch {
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

type Status = "good" | "bad" | "warn" | "neutral" | "busy";

const STATUS_STYLE: Record<Status, { dot: string; pill: string; text: string }> = {
  good: { dot: "bg-[#0F7A4A]", pill: "bg-[#E8F5EE] text-[#0A5636]", text: "text-[#0A5636]" },
  bad: { dot: "bg-[#C81E1E]", pill: "bg-[#FDEDED] text-[#9B1C1C]", text: "text-[#9B1C1C]" },
  warn: { dot: "bg-amber", pill: "bg-amber-soft text-amber-ink", text: "text-amber-ink" },
  neutral: { dot: "bg-muted/50", pill: "bg-canvas text-muted ring-1 ring-line", text: "text-muted" },
  busy: { dot: "bg-accent animate-pulse", pill: "bg-accent-soft text-accent-ink", text: "text-accent-ink" },
};

const HEAD: Record<LinkVerdict, { band: string; ink: string; badge: string }> = {
  dangerous: { band: "bg-[#FDEDED]", ink: "text-[#9B1C1C]", badge: "bg-[#C81E1E] text-white" },
  suspicious: { band: "bg-amber-soft", ink: "text-amber-ink", badge: "bg-amber text-ink" },
  // Never green: "no risk found in what was checked" is not "safe".
  no_known_risk: { band: "bg-accent-soft", ink: "text-accent-ink", badge: "bg-accent text-white" },
  unknown: { band: "bg-canvas", ink: "text-ink", badge: "bg-muted text-white" },
};

function Pill({ s, children }: { s: Status; children: ReactNode }) {
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-sm font-semibold ${STATUS_STYLE[s].pill}`}>
      <span aria-hidden="true" className={`size-1.5 rounded-full ${STATUS_STYLE[s].dot}`} />
      {children}
    </span>
  );
}

function ageText(days: number, r: ReturnType<typeof useI18n>["t"]["check"]["report"]) {
  if (days >= 730) return fmt(r.years, { n: Math.floor(days / 365) });
  if (days >= 60) return fmt(r.months, { n: Math.floor(days / 30) });
  if (days === 0) return r.today;
  return fmt(r.days, { n: days });
}

/** A link's answer, laid out as a report: verdict, the page as Cloudflare saw it, each check, the facts, what to do. */
export function LinkReport({ r, url, headRef, onAgain }: { r: LinkResult; url: string; headRef: React.RefObject<HTMLHeadingElement | null>; onAgain: () => void }) {
  const { t, lang } = useI18n();
  const c = t.check;
  const l = c.link;
  const rp = c.report;
  const sc = c.scan;
  const available = r.checks.destination === "available";
  const scan = useScan(url, available, r.verdict === "suspicious" || r.verdict === "unknown");
  const st = scan.st;
  // Cloudflare's browser found the page itself malicious or phishing: that settles it.
  const pageBad = st.k === "done" && (st.scan.malicious === true || (st.scan.phishing?.length ?? 0) > 0);
  const verdict: LinkVerdict = pageBad ? "dangerous" : r.verdict;
  const head = HEAD[verdict];
  const risky = verdict === "dangerous" || verdict === "suspicious";

  const has = (code: string) => r.evidence.find((e) => e.code === code);
  const structureRisks = r.evidence.filter((e) => e.kind === "risk" && e.source === "structure");
  const feedHit = r.evidence.find((e) => e.source === "feed");
  const official = r.evidence.find((e) => e.source === "official");
  const risks = r.evidence.filter((e) => e.kind === "risk");
  const notes = r.evidence.filter((e) => e.kind === "info" && e.source !== "official" && e.source !== "registry");
  const freshest = r.feeds.map((f) => f.snapshot).filter(Boolean).sort().pop();
  const dateFmt = (iso: string) =>
    new Date(iso).toLocaleDateString(lang === "th" ? "th-TH" : "en-GB", { day: "numeric", month: "short", year: "numeric" });

  // ---- the five checks, as tiles
  const tiles: { icon: ReactNode; label: string; value: string; s: Status }[] = [];
  tiles.push({
    icon: <IconStructure className="size-5" />,
    label: rp.tiles.structure,
    value: structureRisks.length ? fmt(rp.foundN, { n: structureRisks.length }) : rp.noneFound,
    s: structureRisks.some((e) => ["apk", "brand_lookalike", "mixed_scripts"].includes(e.code)) ? "bad" : structureRisks.length ? "warn" : "good",
  });
  tiles.push({
    icon: <IconList className="size-5" />,
    label: rp.tiles.feeds,
    value: feedHit ? rp.listed : r.checks.feeds === "completed" ? rp.notListed : rp.notChecked,
    s: feedHit ? "bad" : r.checks.feeds === "completed" ? "good" : "neutral",
  });
  if (r.checks.domainAge && r.checks.domainAge !== "not_requested") {
    const young = has("domain_new");
    const unreg = has("domain_unregistered");
    tiles.push({
      icon: <IconCalendar className="size-5" />,
      label: rp.tiles.age,
      value: r.domain?.ageDays != null ? ageText(r.domain.ageDays, rp) : unreg ? rp.unregistered : r.checks.domainAge === "not_applicable" ? rp.notNeeded : rp.notChecked,
      s: young ? "bad" : r.domain?.ageDays != null ? (r.domain.ageDays >= 365 ? "good" : "warn") : "neutral",
    });
  }
  tiles.push({
    icon: <IconBuilding className="size-5" />,
    label: rp.tiles.official,
    value: official ? (r.officialOwner ?? rp.yes) : rp.notOnList,
    s: official ? (official.code === "official_platform" ? "warn" : "good") : "neutral",
  });
  if (st.k !== "off") {
    const sv = st.k === "done" ? st.scan : null;
    const bad = !!sv && (sv.malicious === true || (sv.phishing?.length ?? 0) > 0);
    tiles.push({
      icon: <IconEye className="size-5" />,
      label: rp.tiles.page,
      value: st.k === "running" ? rp.scanning : st.k === "idle" ? rp.notOpened : st.k === "error" || sv?.status === "failed" ? rp.couldNotOpen : bad ? rp.pageBad : rp.pageClean,
      s: st.k === "running" ? "busy" : bad ? "bad" : sv?.status === "done" ? "good" : "neutral",
    });
  }

  return (
    <m.div data-motion initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -8 }} transition={{ duration: 0.45, ease }} className="mt-8 scroll-mt-28">
      <article className="overflow-hidden rounded-2xl bg-white shadow-[0_1px_2px_rgb(29_31_36/0.04),0_16px_40px_-24px_rgb(29_31_36/0.35)] ring-1 ring-line">
        {/* ---- verdict */}
        <header className={`px-5 pb-6 pt-6 sm:px-8 ${head.band}`}>
          <p className={`text-sm font-semibold uppercase tracking-wide ${head.ink} opacity-80`}>{rp.kicker}</p>
          <div className="mt-2 flex items-start gap-4">
            <span aria-hidden="true" className={`grid size-12 shrink-0 place-items-center rounded-xl ${head.badge}`}>
              {risky ? <IconShieldAlert className="size-7" /> : verdict === "no_known_risk" ? <IconShieldCheck className="size-7" /> : <IconInfo className="size-7" />}
            </span>
            <div className="min-w-0">
              <h2 ref={headRef} tabIndex={-1} className={`scroll-mt-44 text-2xl font-bold leading-tight focus:outline-none sm:text-[1.7rem] ${head.ink}`}>
                {l.verdict[verdict]}
              </h2>
              <p className={`mt-1 font-semibold ${head.ink}`}>{pageBad && r.verdict !== "dangerous" ? rp.byPage : l.verdictSub[verdict]}</p>
            </div>
          </div>
          {/* The real site, shown like an address bar, as text: never a link to open. */}
          <div className="mt-5 flex min-w-0 items-center gap-2 rounded-xl bg-white px-3.5 py-3 ring-1 ring-line">
            {r.scheme === "http" ? <IconAlert className="size-5 shrink-0 text-amber-ink" /> : <IconLock className="size-5 shrink-0 text-muted" />}
            <p dir="ltr" className="min-w-0 break-all font-[family-name:var(--font-en)] text-[1.05rem] leading-snug">
              <span className="font-bold text-ink">{r.displayHost}</span>
              {r.path && r.path !== "/" && <span className="text-muted">{r.path}</span>}
            </p>
          </div>
          {r.scheme === "http" && <p className="mt-2 text-sm text-amber-ink">{rp.noHttps}</p>}
        </header>

        <div className="grid gap-7 px-5 py-6 sm:px-8 [&>*]:min-w-0">
          {/* ---- the checks */}
          <section aria-labelledby="rep-checks">
            <h3 id="rep-checks" className="text-lg font-bold">{rp.checksTitle}</h3>
            <ul className="mt-3 grid grid-cols-2 gap-2.5">
              {tiles.map((x, i) => (
                <li key={x.label} className={`flex min-w-0 items-center gap-3 rounded-xl px-3 py-3 ring-1 ring-line sm:px-3.5 ${i === tiles.length - 1 && tiles.length % 2 ? "col-span-2" : ""}`}>
                  <span aria-hidden="true" className="hidden size-9 shrink-0 place-items-center rounded-lg bg-canvas text-muted sm:grid">{x.icon}</span>
                  <span className="min-w-0 flex-1">
                    <span className="block text-sm leading-snug text-muted">{x.label}</span>
                    <span className={`mt-1 flex items-baseline gap-1.5 font-semibold leading-snug ${STATUS_STYLE[x.s].text}`}>
                      <span aria-hidden="true" className={`size-2 shrink-0 translate-y-[-1px] rounded-full ${STATUS_STYLE[x.s].dot}`} />
                      <span className="min-w-0">{x.value}</span>
                    </span>
                  </span>
                </li>
              ))}
            </ul>
          </section>

          {/* ---- the page itself */}
          {st.k !== "off" && <PagePreview st={st} host={r.displayHost} onStart={scan.start} onRetry={scan.retry} />}

          {/* ---- what was found */}
          {risks.length > 0 && (
            <section aria-labelledby="rep-found">
              <h3 id="rep-found" className="text-lg font-bold">{l.found}</h3>
              <ul lang="th" className="mt-3 grid gap-2.5">
                {risks.map((e, i) => (
                  <li key={`${e.code}-${i}`} className={`rounded-xl border-l-4 bg-canvas px-4 py-3 ${verdict === "dangerous" ? "border-[#C81E1E]" : "border-amber"}`}>
                    <p className="font-semibold">{e.title}</p>
                    <p className="mt-0.5 text-[0.95rem] text-muted">{e.detail}</p>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {/* ---- facts about the site */}
          <section aria-labelledby="rep-facts">
            <h3 id="rep-facts" className="text-lg font-bold">{rp.factsTitle}</h3>
            <dl className="mt-3 divide-y divide-line overflow-hidden rounded-xl ring-1 ring-line">
              <Row k={l.host} v={<span dir="ltr" className="break-all font-[family-name:var(--font-en)]">{r.displayHost}</span>} />
              {r.asciiHost !== r.displayHost && <Row k={l.ascii} v={<span dir="ltr" className="break-all">{r.asciiHost}</span>} />}
              {r.registrableDomain && <Row k={l.registrable} v={<span dir="ltr" className="break-all">{r.registrableDomain}</span>} />}
              {r.domain?.registered && <Row k={rp.registeredOn} v={`${dateFmt(r.domain.registered)}${r.domain.ageDays != null ? ` (${ageText(r.domain.ageDays, rp)})` : ""}`} />}
              {r.officialOwner && <Row k={rp.owner} v={r.officialOwner} />}
              {st.k === "done" && st.scan.status === "done" && st.scan.finalUrl && <Row k={sc.endedAt} v={<span dir="ltr" className="break-all [overflow-wrap:anywhere]">{st.scan.finalUrl}</span>} />}
              {st.k === "done" && st.scan.title && <Row k={rp.pageTitle} v={st.scan.title} />}
              {freshest && r.checks.feeds !== "unavailable" && <Row k={rp.listsAt} v={<span dir="ltr">{freshest.slice(0, 16).replace("T", " ")} UTC</span>} />}
            </dl>
            {notes.length > 0 && (
              <ul lang="th" className="mt-3 grid gap-1.5 text-[0.95rem] text-muted">
                {notes.map((e, i) => (
                  <li key={`${e.code}-${i}`} className="flex gap-2"><IconInfo className="mt-0.5 size-4 shrink-0" /><span><b className="font-semibold text-ink">{e.title}</b> · {e.detail}</span></li>
                ))}
              </ul>
            )}
          </section>

          {/* ---- what to do */}
          <section aria-labelledby="rep-do">
            <h3 id="rep-do" className="text-lg font-bold">{c.doNow}</h3>
            <ol lang="th" className="mt-3 grid gap-2.5">
              {r.advice.map((a, i) => (
                <li key={a} className="flex gap-3">
                  <span aria-hidden="true" className={`grid size-7 shrink-0 place-items-center rounded-full text-sm font-bold ${head.badge}`}>{i + 1}</span>
                  <span className="pt-0.5">{a}</span>
                </li>
              ))}
            </ol>
          </section>

          <div className="grid gap-3 sm:grid-cols-2">
            <button type="button" onClick={onAgain} className="btn btn-primary !min-h-14 !rounded-xl !shadow-none">
              <IconRestart className="size-5" />
              {l.again}
            </button>
            {risky && (
              <a href="tel:1441" className="btn btn-ghost !min-h-14 !rounded-xl text-ink">
                <IconPhone className="size-5" />
                {c.result.call}
              </a>
            )}
          </div>
          <p className="text-center text-sm text-muted">{rp.footnote}</p>
        </div>
      </article>
    </m.div>
  );
}

function Row({ k, v }: { k: string; v: ReactNode }) {
  return (
    <div className="grid gap-0.5 px-4 py-2.5 sm:grid-cols-[11rem_1fr] sm:gap-4">
      <dt className="text-sm text-muted">{k}</dt>
      <dd className="min-w-0 text-[0.95rem] font-semibold">{v}</dd>
    </div>
  );
}

/** The page as Cloudflare's browser saw it, in a browser-like frame. */
function PagePreview({ st, host, onStart, onRetry }: { st: ScanState; host: string; onStart: () => void; onRetry: () => void }) {
  const { t, lang } = useI18n();
  const sc = t.check.scan;
  const rp = t.check.report;
  const [imgFailed, setImgFailed] = useState(false);
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    if (st.k !== "running") return;
    const i = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(i);
  }, [st.k]);

  const s = st.k === "done" ? st.scan : null;
  const bad = !!s && (s.malicious === true || (s.phishing?.length ?? 0) > 0);
  const img = s?.status === "done" && s.screenshot && !imgFailed ? `${API}${s.screenshot}` : null;
  const when = s?.scannedAt ? new Date(s.scannedAt).toLocaleString(lang === "th" ? "th-TH" : "en-GB", { dateStyle: "medium", timeStyle: "short" }) : "";
  const shownHost = s?.finalUrl ? s.finalUrl.replace(/^https?:\/\//, "") : st.k === "running" && st.sent ? st.sent.replace(/^https?:\/\//, "") : host;

  return (
    <section aria-labelledby="scan-title">
      <h3 id="scan-title" className="text-lg font-bold">{rp.pageTitleH}</h3>
      <div className="mt-3 overflow-hidden rounded-xl ring-1 ring-line">
        {/* browser chrome */}
        <div className="flex items-center gap-2 border-b border-line bg-canvas px-3 py-2">
          <span aria-hidden="true" className="flex gap-1.5"><i className="size-2.5 rounded-full bg-[#ff5f57]" /><i className="size-2.5 rounded-full bg-[#febc2e]" /><i className="size-2.5 rounded-full bg-[#28c840]" /></span>
          <span dir="ltr" className="min-w-0 flex-1 truncate rounded-md bg-white px-2.5 py-1 text-xs text-muted ring-1 ring-line">{shownHost}</span>
        </div>
        <div className="relative bg-white">
          {st.k === "idle" && (
            <div className="grid place-items-center gap-3 px-5 py-8 text-center">
              <IconEye className="size-8 text-muted" />
              <p className="max-w-md text-[0.95rem] text-muted">{sc.what}</p>
              <p className="max-w-md text-sm font-semibold text-amber-ink">{sc.publicWarning}</p>
              <button type="button" onClick={onStart} className="btn btn-primary !rounded-xl !shadow-none">{sc.button}</button>
            </div>
          )}
          {st.k === "running" && (
            <div role="status" className="grid gap-3 p-4">
              <div className="h-40 animate-pulse rounded-lg bg-canvas" />
              <div className="h-3 w-2/3 animate-pulse rounded bg-canvas" />
              <div className="h-3 w-1/2 animate-pulse rounded bg-canvas" />
              <p className="text-[0.95rem]">{sc.waiting} <span className="tabular-nums text-muted">({Math.round((now - st.since) / 1000)} {sc.seconds})</span></p>
              <p className="text-sm text-muted">{rp.autoNote}</p>
            </div>
          )}
          {st.k === "error" && (
            <div className="grid place-items-center gap-3 px-5 py-8 text-center">
              <p className="text-[0.95rem]">{(sc.errors as Record<string, string>)[st.code] ?? sc.errors.scan_failed}</p>
              <button type="button" onClick={onRetry} className="btn btn-ghost !rounded-xl">{sc.retry}</button>
            </div>
          )}
          {s?.status === "failed" && (
            <div className="grid place-items-center gap-2 px-5 py-8 text-center">
              <p className="text-[0.95rem]">{sc.failed}</p>
              {(s.errors?.length ?? 0) > 0 && <p className="text-sm text-muted">{sc.cfError} <span dir="ltr" lang="en" className="[overflow-wrap:anywhere]">{s.errors!.join(" · ")}</span></p>}
            </div>
          )}
          {s?.status === "done" && (
            <>
              {img ? (
                // eslint-disable-next-line @next/next/no-img-element -- a one-off image from the checking server
                <div className="bg-canvas"><img src={img} alt={sc.screenshotAlt} onError={() => setImgFailed(true)} className="mx-auto block max-h-[620px] w-auto max-w-full" /></div>
              ) : (
                <p className="px-5 py-8 text-center text-[0.95rem] text-muted">{rp.noScreenshot}</p>
              )}
            </>
          )}
        </div>
        {s?.status === "done" && (
          <div className="grid gap-2 border-t border-line px-4 py-3">
            <Pill s={bad ? "bad" : s.malicious === false ? "good" : "neutral"}>{bad ? sc.malicious : s.malicious === false ? sc.notMalicious : sc.noVerdict}</Pill>
            {bad && (s.phishing?.length ?? 0) > 0 && <p className="text-sm font-semibold text-[#9B1C1C]">{sc.posesAs} {s.phishing!.join(", ")}</p>}
            {s.reused && <p className="text-sm text-amber-ink">{fmt(sc.reused, { when })}</p>}
            {!s.reused && when && <p className="text-sm text-muted">{fmt(rp.scannedAt, { when })}</p>}
            <p className="text-sm text-muted">{sc.screenshotCaption} {sc.disclaimer}</p>
            {s.reportUrl && <a href={s.reportUrl} target="_blank" rel="noopener noreferrer" className="text-sm font-semibold text-accent-ink underline">{sc.report}</a>}
          </div>
        )}
      </div>
    </section>
  );
}

