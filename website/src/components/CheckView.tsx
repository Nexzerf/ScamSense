"use client";

import { AnimatePresence, m } from "framer-motion";
import { Fragment, useEffect, useRef, useState, type ReactNode } from "react";
import checkApi from "@/data/check-api.json";
import { ARTICLES } from "@/data/articles";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { DownloadButton } from "./Download";
import { Faq } from "./Faq";
import { Footer } from "./Footer";
import { IconArrow, IconClose, IconCopy, IconInfo, IconLink, IconLock, IconPhone, IconRestart, IconShieldAlert, IconShieldCheck } from "./Icons";
import { Navbar } from "./Navbar";
import { PageMeta } from "./PageMeta";
import { Reveal } from "./Reveal";

/** The message checker (check-api/ in the repository): the app's own engine and AI model on a server. */
const API = checkApi.url.replace(/\/$/, "");
/** The app's input cap (TextNormalizer.MAX_INPUT_CHARS): longer text is cut there too. */
const MAX = 5000;
/** A sleeping server can take this long to start; keep retrying until then. */
const WAKE_MS = 100_000;
const ease = [0.22, 1, 0.36, 1] as const;
/** The engine's thresholds (ScamAnalyzer.SUSPICIOUS_THRESHOLD / DANGEROUS_THRESHOLD), marked on the score bar. */
const SUSPICIOUS_AT = 30;
const DANGEROUS_AT = 60;

type Signal = { category: string; title: string; detail: string; evidence: string | null; weight: number };
type Level = "safe" | "suspicious" | "dangerous";
type Result = {
  type: "message" | "link" | "phone";
  level: Level;
  score: number;
  summary: string;
  signals: Signal[];
  advice: string[];
  ai: { used: boolean; probability: number | null };
};
/** A link's own check (POST /check/url, also inside a message's answer). No score: it is not calibrated. */
type LinkVerdict = "dangerous" | "suspicious" | "no_known_risk" | "unknown";
type Evidence = { source: string; kind: "risk" | "info"; code: string; title: string; detail: string };
type LinkResult = {
  verdict: LinkVerdict;
  displayHost: string;
  asciiHost: string;
  registrableDomain: string | null;
  checks: { structure: string; feeds: string; domainAge?: string; destination: string };
  evidence: Evidence[];
  advice: string[];
  feeds: { name: string; state: string; snapshot: string | null }[];
};
type PhoneCheck = { number: string; level: Level; summary: string; reasons: string[] };
/** POST /check/auto: the server sorts out what was pasted. A message also carries each link and number on its own. */
type Auto =
  | { kind: "link"; link: LinkResult }
  | { kind: "phone" | "message"; result: Result & { links?: LinkResult[]; phoneChecks?: PhoneCheck[] } };
type State =
  | { k: "idle" }
  | { k: "checking"; slow: boolean }
  | { k: "done"; r: Auto; input: string }
  | { k: "error"; msg: "network" | "rate" | "busy" | "empty"; serverMsg?: string };

class Retry extends Error {}

/** One check. Throws Retry while the server is still waking up (no answer, or the host's own 5xx page). */
async function postCheck(text: string, signal: AbortSignal): Promise<{ ok: true; r: Auto } | { ok: false; code: string; message?: string }> {
  let res: Response;
  try {
    // text/plain keeps this a "simple" request: no CORS preflight round trip.
    res = await fetch(`${API}/check/auto`, { method: "POST", headers: { "Content-Type": "text/plain;charset=UTF-8" }, body: JSON.stringify({ text }), signal });
  } catch (e) {
    if (signal.aborted) throw e;
    throw new Retry();
  }
  const body = await res.json().catch(() => null);
  if (!body) throw new Retry(); // not our server answering yet
  if (res.ok) return { ok: true, r: body as Auto };
  return { ok: false, code: String(body.error ?? "network"), message: body.message };
}

/**
 * The parts of the pasted text the engine pointed at. A signal's evidence is either the exact text
 * (a link, a number) or the engine's note `พบคำว่า "…"` naming the words it matched. Only words that
 * occur verbatim in what the visitor pasted are marked: when the engine matched a normalised
 * spelling, nothing is guessed.
 */
function marks(text: string, signals: Signal[]): [number, number][] {
  const lower = text.toLowerCase();
  const terms = new Set<string>();
  for (const s of signals) {
    if (s.weight <= 0 || !s.evidence) continue;
    if (lower.includes(s.evidence.toLowerCase())) terms.add(s.evidence);
    else for (const q of s.evidence.matchAll(/"([^"]+)"/g)) terms.add(q[1]);
  }
  const ranges: [number, number][] = [];
  for (const term of terms) {
    const needle = term.toLowerCase();
    if (needle.length < 2) continue;
    for (let i = lower.indexOf(needle); i !== -1; i = lower.indexOf(needle, i + needle.length)) ranges.push([i, i + needle.length]);
  }
  ranges.sort((a, b) => a[0] - b[0]);
  const merged: [number, number][] = [];
  for (const r of ranges) {
    const last = merged[merged.length - 1];
    if (last && r[0] <= last[1]) last[1] = Math.max(last[1], r[1]);
    else merged.push([...r]);
  }
  return merged;
}

export function CheckView() {
  const { t, lang } = useI18n();
  const c = t.check;
  const [text, setText] = useState("");
  const [state, setState] = useState<State>({ k: "idle" });
  const [pasteNote, setPasteNote] = useState(false);
  const [canPaste, setCanPaste] = useState(false);
  const box = useRef<HTMLTextAreaElement>(null);
  const resultHead = useRef<HTMLHeadingElement>(null);
  const abort = useRef<AbortController | null>(null);

  useEffect(() => {
    setCanPaste(typeof navigator !== "undefined" && !!navigator.clipboard?.readText);
    // Wake the server while the visitor is still pasting, so the check itself is quick.
    fetch(`${API}/health`, { cache: "no-store" }).catch(() => {});
    return () => abort.current?.abort();
  }, []);

  useEffect(() => {
    if (state.k === "done") resultHead.current?.focus({ preventScroll: true });
    if (state.k === "done") resultHead.current?.scrollIntoView({ block: "start", behavior: "smooth" });
  }, [state.k]);

  async function check(value = text) {
    const input = value.trim();
    if (!input) {
      setState({ k: "error", msg: "empty" });
      box.current?.focus();
      return;
    }
    abort.current?.abort();
    const ctl = new AbortController();
    abort.current = ctl;
    setState({ k: "checking", slow: false });
    const slowTimer = setTimeout(() => setState((s) => (s.k === "checking" ? { k: "checking", slow: true } : s)), 3500);
    const deadline = Date.now() + WAKE_MS;
    const sent = input.slice(0, MAX);
    try {
      for (;;) {
        try {
          const out = await postCheck(sent, ctl.signal);
          if (ctl.signal.aborted) return;
          if (out.ok) setState({ k: "done", r: out.r, input: sent });
          else if (out.code === "rate_limited") setState({ k: "error", msg: "rate" });
          else if (out.code === "busy") setState({ k: "error", msg: "busy" });
          else if (out.code === "invalid") setState({ k: "error", msg: "empty", serverMsg: out.message });
          else setState({ k: "error", msg: "network" });
          return;
        } catch (e) {
          if (!(e instanceof Retry) || Date.now() > deadline) throw e;
          setState({ k: "checking", slow: true });
          await new Promise((r) => setTimeout(r, 4000));
          if (ctl.signal.aborted) return;
        }
      }
    } catch {
      if (!ctl.signal.aborted) setState({ k: "error", msg: "network" });
    } finally {
      clearTimeout(slowTimer);
    }
  }

  async function paste() {
    setPasteNote(false);
    try {
      const s = await navigator.clipboard.readText();
      if (s) {
        setText(s);
        setState({ k: "idle" });
      }
      box.current?.focus();
    } catch {
      setPasteNote(true);
      box.current?.focus();
    }
  }

  function reset() {
    abort.current?.abort();
    setText("");
    setState({ k: "idle" });
    setPasteNote(false);
    window.scrollTo({ top: 0, behavior: "smooth" });
    box.current?.focus({ preventScroll: true });
  }

  const checking = state.k === "checking";
  const errorText =
    state.k === "error" ? (state.msg === "empty" ? (lang === "th" && state.serverMsg) || c.errors.empty : c.errors[state.msg]) : null;

  return (
    <>
      <PageMeta page="check" />
      <Navbar onHome={false} current="/check/" />
      <main id="main" className="bg-white">
        {/* The tool: one centred column, nothing beside it. */}
        <section aria-labelledby="check-title" className="mx-auto max-w-[780px] px-4 pb-16 pt-10 sm:px-6 md:pb-20 md:pt-16">
          {/* The h1 carries the question and the search phrase ("ตรวจ SMS หลอกลวง…") as its second line. */}
          <h1 id="check-title" className="text-center">
            <span className="enter block text-[2rem] font-bold leading-tight sm:text-5xl" style={{ "--d": "0ms" } as React.CSSProperties}>
              {c.title}
            </span>
            <span className="enter mt-3 block text-lg font-normal leading-snug text-muted" style={{ "--d": "80ms" } as React.CSSProperties}>
              {c.heroSub}
            </span>
          </h1>

          <form
            className="enter mt-8 md:mt-10"
            style={{ "--d": "160ms" } as React.CSSProperties}
            onSubmit={(e) => {
              e.preventDefault();
              check();
            }}
          >
            <div className="rounded-2xl bg-white shadow-[0_1px_2px_rgb(29_31_36/0.04),0_10px_30px_-18px_rgb(29_31_36/0.25)] ring-1 ring-line transition-shadow focus-within:ring-2 focus-within:ring-accent">
              <label htmlFor="msg" className="sr-only">
                {c.label}
              </label>
              <textarea
                id="msg"
                ref={box}
                value={text}
                onChange={(e) => {
                  setText(e.target.value);
                  if (state.k === "error") setState({ k: "idle" });
                }}
                onKeyDown={(e) => {
                  if (e.key === "Enter" && (e.ctrlKey || e.metaKey)) {
                    e.preventDefault();
                    check();
                  }
                }}
                rows={6}
                placeholder={c.placeholder}
                aria-describedby="msg-help msg-error"
                aria-invalid={state.k === "error" && state.msg === "empty"}
                className="focus-frame block min-h-44 w-full resize-y rounded-t-2xl bg-transparent px-5 pb-2 pt-5 text-lg leading-relaxed placeholder:text-muted/75 focus:outline-none sm:min-h-52"
              />
              <div className="flex items-center justify-between gap-3 px-3 pb-3">
                <div className="flex items-center gap-1">
                  {canPaste && (
                    <button type="button" onClick={paste} className="inline-flex min-h-11 items-center gap-2 whitespace-nowrap rounded-xl px-3 font-semibold text-accent-ink transition-colors hover:bg-accent-soft">
                      <IconCopy className="size-5" />
                      {c.pasteLong}
                    </button>
                  )}
                  {text && !checking && (
                    <button type="button" onClick={reset} className="inline-flex min-h-11 items-center gap-2 whitespace-nowrap rounded-xl px-3 font-semibold text-muted transition-colors hover:bg-canvas hover:text-ink">
                      <IconClose className="size-5" />
                      {c.clear}
                    </button>
                  )}
                </div>
                {/* On phones the counter only shows near the limit, so the two buttons keep their room. */}
                <span id="msg-help" className={`shrink-0 text-sm tabular-nums ${text.length > MAX ? "font-semibold text-amber-ink" : "text-muted"} ${text.length > MAX * 0.9 ? "" : "hidden sm:inline"}`}>
                  {text.length.toLocaleString()}/{MAX.toLocaleString()}
                </span>
              </div>
            </div>
            {text.length > MAX && <p className="mt-2 text-sm text-muted">{fmt(c.tooLong, { max: MAX.toLocaleString() })}</p>}
            {pasteNote && <p className="mt-2 text-sm font-semibold text-amber-ink">{c.errors.pasteDenied}</p>}

            <button type="submit" disabled={checking} className="btn btn-primary mt-4 w-full !min-h-14 !rounded-xl text-lg !shadow-none disabled:cursor-wait disabled:opacity-80">
              {checking ? <Spinner /> : <IconShieldCheck className="size-6" />}
              {checking ? c.checking : c.submit}
            </button>
            <p className="mt-3 text-center text-sm text-muted">
              <IconLock className="mr-1.5 inline size-4 -translate-y-px align-middle" />
              {c.privacy}
            </p>
          </form>

          {/* Examples: one tap fills the box and checks it. Hidden once there is a result. */}
          {state.k !== "done" && !checking && (
            <div className="enter mt-8 text-center" style={{ "--d": "240ms" } as React.CSSProperties}>
              <p className="text-sm font-semibold text-muted">{c.examples}</p>
              <ul className="mt-1 flex flex-wrap justify-center">
                {c.exampleItems.map((x, i) => (
                  <li key={x.label} className="flex items-center">
                    {i > 0 && <span aria-hidden="true" className="px-1 text-line">·</span>}
                    <button
                      type="button"
                      onClick={() => {
                        setText(x.text);
                        check(x.text);
                      }}
                      className="min-h-11 rounded-lg px-2 font-semibold text-accent-ink underline decoration-accent/30 decoration-2 underline-offset-4 transition-colors hover:decoration-accent"
                    >
                      {x.label}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          )}

          {/* Status: read out by screen readers as it changes */}
          <div aria-live="polite" className="empty:hidden">
            {checking && <Checking slow={state.slow} />}
            {errorText && (
              <div id="msg-error" role="alert" className="mt-6 rounded-2xl bg-amber-soft p-5 text-amber-ink ring-1 ring-amber/40">
                <p className="font-semibold">{errorText}</p>
                {state.k === "error" && state.msg !== "empty" && (
                  <button type="button" onClick={() => check()} className="btn btn-ghost mt-3 !min-h-12 !rounded-xl">
                    <IconRestart className="size-5" />
                    {c.errors.retry}
                  </button>
                )}
              </div>
            )}
          </div>

          <AnimatePresence mode="wait">
            {state.k === "done" && state.r.kind === "link" && <LinkResultCard key={"l" + state.input} r={state.r.link} url={state.input.trim()} headRef={resultHead} onAgain={reset} />}
            {state.k === "done" && state.r.kind !== "link" && <ResultCard key={state.input + state.r.result.score} r={state.r.result} input={state.input} headRef={resultHead} onAgain={reset} />}
          </AnimatePresence>
        </section>

        {/* Below the tool: how it works, its limits, questions and further reading (kept for search). */}
        <div className="border-t border-line bg-canvas">
          <div className="mx-auto grid max-w-[780px] gap-14 px-4 py-16 sm:px-6 md:py-20">
            <Reveal>
              <section aria-labelledby="how-title">
                <h2 id="how-title" className="text-2xl font-bold sm:text-3xl">
                  {c.how.title}
                </h2>
                <ol className="mt-6 grid gap-5">
                  {c.how.items.map((x, i) => (
                    <li key={x} className="grid grid-cols-[2rem_1fr] gap-x-3">
                      <span aria-hidden="true" className="font-[family-name:var(--font-en)] text-xl font-bold leading-snug text-accent-ink">
                        {i + 1}
                      </span>
                      <span className="text-lg">{x}</span>
                    </li>
                  ))}
                </ol>
              </section>
            </Reveal>
            <Reveal>
              <section aria-labelledby="limits-title">
                <h2 id="limits-title" className="text-2xl font-bold sm:text-3xl">
                  {c.limits.title}
                </h2>
                <ul className="mt-6 grid gap-3">
                  {c.limits.items.map((x) => (
                    <li key={x} className="flex gap-3">
                      <span aria-hidden="true" className="mt-[0.8em] h-0.5 w-4 shrink-0 rounded-full bg-muted/50" />
                      <span>{x}</span>
                    </li>
                  ))}
                </ul>
              </section>
            </Reveal>
            <Faq id="check-faq" kicker={c.faq.kicker} title={c.faq.title} items={c.faq.items} className="" stacked />
            <Reveal>
              <section aria-labelledby="related-title">
                <h2 id="related-title" className="text-sm font-semibold text-muted">
                  {c.related}
                </h2>
                <ul className="mt-3 divide-y divide-line border-y border-line">
                  {ARTICLES.map((a) => (
                    <li key={a.slug}>
                      <a href={`/articles/${a.slug}/`} lang="th" className="group flex min-h-14 items-center justify-between gap-4 py-3 font-semibold hover:text-accent-ink">
                        {a.title}
                        <IconArrow className="size-5 shrink-0 text-accent transition-transform group-hover:translate-x-0.5" />
                      </a>
                    </li>
                  ))}
                </ul>
              </section>
            </Reveal>
          </div>
        </div>
      </main>
      <Footer install={false} />
    </>
  );
}

/** What is really happening: the message is with the checker; if that takes long, say so plainly. */
function Checking({ slow }: { slow: boolean }) {
  const { t } = useI18n();
  return (
    <div className="mt-6 overflow-hidden rounded-2xl bg-accent-soft">
      <p className="flex items-center gap-3 px-5 py-4 font-semibold text-accent-ink">
        <Spinner />
        {t.check.loading}
      </p>
      {slow && <p className="-mt-1 px-5 pb-4 pl-[3.25rem] text-accent-ink/80">{t.check.waking}</p>}
      <span aria-hidden="true" className="block h-1 overflow-hidden bg-accent/15">
        <span className="anim-scan block h-full w-1/4 bg-accent motion-reduce:hidden" />
      </span>
    </div>
  );
}

const TONE: Record<Level, { head: string; ink: string; icon: string; bar: string }> = {
  // The app's alert colours (AlertRed, amber, the demo's "safe" green), as tints so the text stays readable.
  dangerous: { head: "bg-[#FDEDED]", ink: "text-[#9B1C1C]", icon: "bg-[#C81E1E] text-white", bar: "bg-[#C81E1E]" },
  suspicious: { head: "bg-amber-soft", ink: "text-amber-ink", icon: "bg-amber text-ink", bar: "bg-amber" },
  safe: { head: "bg-[#E8F5EE]", ink: "text-[#0A5636]", icon: "bg-[#0F7A4A] text-white", bar: "bg-[#0F7A4A]" },
};

/** Reasons and advice shown before "show all". */
const TOP = 3;

function ResultCard({ r, input, headRef, onAgain }: { r: Result & { links?: LinkResult[]; phoneChecks?: PhoneCheck[]; listedLink?: boolean }; input: string; headRef: React.RefObject<HTMLHeadingElement | null>; onAgain: () => void }) {
  const { t, lang } = useI18n();
  const c = t.check;
  const [all, setAll] = useState(false);
  const tone = TONE[r.level];
  const risky = r.level !== "safe";
  // Strongest first. A safe result lists the engine's notes instead (e.g. "looks like an OTP message").
  const found = r.signals.filter((s) => s.weight > 0).sort((a, b) => b.weight - a.weight);
  // A link on a dangerous-links list raises the verdict without changing the score (see check-api):
  // say so first, so the reasons and the score bar do not seem to contradict the verdict.
  const listed: Signal[] = r.listedLink ? [{ category: "link", title: c.listed.reason, detail: c.listed.detail, evidence: null, weight: 100 }] : [];
  const reasons = [...listed, ...(found.length ? found : r.signals)];
  const shown = all ? reasons : reasons.slice(0, TOP);
  const advice = all ? r.advice : r.advice.slice(0, TOP);
  const hasMore = reasons.length > TOP || r.advice.length > TOP || reasons.some((s) => s.detail);
  const ranges = r.type === "phone" ? [] : marks(input, found);
  const score = Math.max(0, Math.min(100, r.score));
  return (
    <m.div data-motion initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -8 }} transition={{ duration: 0.45, ease }} className="mt-8 scroll-mt-28">
      <article className="overflow-hidden rounded-2xl bg-white shadow-[0_1px_2px_rgb(29_31_36/0.04),0_16px_40px_-24px_rgb(29_31_36/0.35)] ring-1 ring-line">
        {/* Verdict */}
        <div className={`px-6 pb-7 pt-8 text-center sm:px-10 ${tone.head}`}>
          <m.span
            data-motion
            aria-hidden="true"
            initial={{ scale: 0.6, opacity: 0 }}
            animate={{ scale: 1, opacity: 1 }}
            transition={{ type: "spring", stiffness: 320, damping: 20, delay: 0.05 }}
            className={`mx-auto grid size-16 place-items-center rounded-full ${tone.icon}`}
          >
            {risky ? <IconShieldAlert className="size-9" /> : <IconShieldCheck className="size-9" />}
          </m.span>
          <h2 ref={headRef} tabIndex={-1} className={`mt-4 scroll-mt-44 text-3xl font-bold focus:outline-none sm:text-4xl ${tone.ink}`}>
            {c.result[r.level].title}
          </h2>
          <p className={`mt-2 text-lg font-semibold ${tone.ink}`}>{c.verdict[r.level]}</p>

          <div className="mx-auto mt-6 max-w-md text-left">
            <p className={`flex items-baseline justify-between font-semibold ${tone.ink}`}>
              <span>{c.scoreLabel}</span>
              <span className="font-[family-name:var(--font-en)] text-2xl font-bold tabular-nums">
                {score}
                <span className="text-base font-semibold opacity-70">/100</span>
              </span>
            </p>
            <div
              role="meter"
              aria-label={c.scoreLabel}
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={score}
              className="relative mt-2 h-2.5 rounded-full bg-ink/10"
            >
              <m.span
                data-motion
                className={`absolute inset-y-0 left-0 rounded-full ${tone.bar}`}
                initial={{ width: 0 }}
                animate={{ width: `${score}%` }}
                transition={{ duration: 0.9, ease, delay: 0.15 }}
              />
              {[SUSPICIOUS_AT, DANGEROUS_AT].map((at) => (
                <span key={at} aria-hidden="true" className="absolute -inset-y-1 w-0.5 rounded-full bg-white" style={{ left: `${at}%` }} />
              ))}
            </div>
            <p className={`mt-2 text-sm ${tone.ink} opacity-80`}>{r.listedLink ? c.listed.scoreNote : c.scoreNote}</p>
          </div>
        </div>

        <div className="grid gap-7 px-6 py-7 sm:px-10 [&>*]:min-w-0">
          {/* Why */}
          {shown.length > 0 && (
            <section aria-labelledby="why-title">
              <h3 id="why-title" className="text-lg font-bold">
                {c.why}
              </h3>
              <ul lang="th" className="mt-3 grid gap-3">
                {shown.map((s, i) => (
                  <li key={`${s.title}-${i}`} className="flex gap-3">
                    <span aria-hidden="true" className={`mt-[0.6em] size-2 shrink-0 rounded-full ${risky && s.weight > 0 ? tone.bar : "bg-accent"}`} />
                    <span>
                      <span className="font-semibold">{s.title}</span>
                      {all && s.detail && <span className="mt-0.5 block text-[0.95rem] text-muted">{s.detail}</span>}
                    </span>
                  </li>
                ))}
              </ul>
            </section>
          )}

          {/* Where, in the visitor's own text */}
          {risky && ranges.length > 0 && (
            <section aria-labelledby="marked-title">
              <h3 id="marked-title" className="text-lg font-bold">
                {c.marked}
              </h3>
              <p lang="th" className="mt-3 whitespace-pre-wrap break-words [overflow-wrap:anywhere] rounded-xl bg-canvas p-4 leading-relaxed">
                <Marked text={input} ranges={ranges} />
              </p>
              <p className="mt-2 text-sm text-muted">{c.markedNote}</p>
            </section>
          )}

          {/* Each link and number in the message, checked on its own */}
          {r.type === "message" && ((r.links?.length ?? 0) > 0 || (r.phoneChecks?.length ?? 0) > 0) && <Parts links={r.links ?? []} phones={r.phoneChecks ?? []} />}

          {/* What to do */}
          <section aria-labelledby="do-title" className={risky ? "" : "text-muted"}>
            <h3 id="do-title" className="text-lg font-bold text-ink">
              {c.doNow}
            </h3>
            <p className={`mt-2 text-lg font-semibold ${risky ? tone.ink : ""}`}>{c.result[r.level].lead}</p>
            {risky && advice.length > 0 && (
              <ul lang="th" className="mt-3 grid gap-2">
                {advice.map((a) => (
                  <li key={a} className="flex gap-3">
                    <IconArrow className="mt-1 size-5 shrink-0 text-accent" />
                    <span>{a}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>

          {hasMore && (
            <button
              type="button"
              onClick={() => setAll((v) => !v)}
              aria-expanded={all}
              className="-mt-3 inline-flex min-h-12 w-fit items-center gap-2 font-semibold text-accent-ink underline decoration-2 underline-offset-4"
            >
              {all ? c.result.showLess : fmt(c.result.showAll, { n: reasons.length })}
              <IconArrow className={`size-4 transition-transform ${all ? "-rotate-90" : "rotate-90"}`} />
            </button>
          )}

          {lang === "en" && c.result.engineNote && <p className="-mt-3 text-sm text-muted">{c.result.engineNote}</p>}

          <div className="grid gap-3 sm:grid-cols-2">
            <button type="button" onClick={onAgain} className="btn btn-primary !min-h-14 !rounded-xl !shadow-none">
              <IconRestart className="size-5" />
              {c.result.again}
            </button>
            {risky ? (
              <a href="tel:1441" className="btn btn-ghost !min-h-14 !rounded-xl text-ink">
                <IconPhone className="size-5" />
                {c.result.call}
              </a>
            ) : null}
          </div>
        </div>
      </article>

      {/* The app, after the answer: never in the way of the check itself. */}
      <aside aria-labelledby="app-after" className="mt-6 flex flex-col gap-4 rounded-2xl px-1 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h2 id="app-after" className="font-bold">
            {c.appTitle}
          </h2>
          <p className="mt-1 text-muted">{c.appBody}</p>
        </div>
        <DownloadButton compact className="shrink-0 !min-h-12 !bg-white !text-accent-ink ring-1 ring-line hover:!bg-accent-soft" />
      </aside>
    </m.div>
  );
}

const LINK_TONE: Record<LinkVerdict, { head: string; ink: string; icon: string; bar: string }> = {
  dangerous: TONE.dangerous,
  suspicious: TONE.suspicious,
  // Never green: "no risk found in what was checked" is not "safe", and "unknown" is not either.
  no_known_risk: { head: "bg-accent-soft", ink: "text-accent-ink", icon: "bg-accent text-white", bar: "bg-accent" },
  unknown: { head: "bg-canvas", ink: "text-ink", icon: "bg-muted text-white", bar: "bg-muted" },
};

/** A link's answer: where it really goes, what was found, and which checks were (not) done. */
function LinkResultCard({ r, url, headRef, onAgain }: { r: LinkResult; url: string; headRef: React.RefObject<HTMLHeadingElement | null>; onAgain: () => void }) {
  const { t } = useI18n();
  const c = t.check;
  const l = c.link;
  const tone = LINK_TONE[r.verdict];
  const risky = r.verdict === "dangerous" || r.verdict === "suspicious";
  const found = r.evidence.filter((e) => e.kind === "risk");
  const notes = r.evidence.filter((e) => e.kind === "info");
  const checkText = (k: "structure" | "feeds" | "domainAge" | "destination") => (l.checks[k] as Record<string, string>)[r.checks[k] ?? ""] ?? r.checks[k];
  // Older servers send no domainAge; "not_requested" means the server does not ask registries.
  const shown = (["structure", "feeds", "domainAge", "destination"] as const).filter((k) => r.checks[k] && r.checks[k] !== "not_requested" || k === "destination");
  const freshest = r.feeds.map((f) => f.snapshot).filter(Boolean).sort().pop();
  return (
    <m.div data-motion initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -8 }} transition={{ duration: 0.45, ease }} className="mt-8 scroll-mt-28">
      <article className="overflow-hidden rounded-2xl bg-white shadow-[0_1px_2px_rgb(29_31_36/0.04),0_16px_40px_-24px_rgb(29_31_36/0.35)] ring-1 ring-line">
        <div className={`px-6 pb-7 pt-8 text-center sm:px-10 ${tone.head}`}>
          <span aria-hidden="true" className={`mx-auto grid size-16 place-items-center rounded-full ${tone.icon}`}>
            {risky ? <IconShieldAlert className="size-9" /> : r.verdict === "no_known_risk" ? <IconShieldCheck className="size-9" /> : <IconInfo className="size-9" />}
          </span>
          <h2 ref={headRef} tabIndex={-1} className={`mt-4 scroll-mt-44 text-2xl font-bold focus:outline-none sm:text-3xl ${tone.ink}`}>
            {l.verdict[r.verdict]}
          </h2>
          <p className={`mt-2 text-lg font-semibold ${tone.ink}`}>{l.verdictSub[r.verdict]}</p>
          {/* The real site, as text: never a link to open. */}
          <div className="mx-auto mt-6 max-w-md rounded-xl bg-white/80 p-4 text-left ring-1 ring-line">
            <p className="text-sm font-semibold text-muted">{l.host}</p>
            <p dir="ltr" className="mt-1 break-all font-[family-name:var(--font-en)] text-xl font-bold text-ink">{r.displayHost}</p>
            {r.asciiHost !== r.displayHost && (
              <p className="mt-1 text-sm text-muted">
                {l.ascii}: <span dir="ltr" className="break-all">{r.asciiHost}</span>
              </p>
            )}
            {r.registrableDomain && r.registrableDomain !== r.displayHost && (
              <p className="mt-1 text-sm text-muted">
                {l.registrable}: <span dir="ltr" className="break-all">{r.registrableDomain}</span>
              </p>
            )}
          </div>
        </div>

        <div className="grid gap-7 px-6 py-7 sm:px-10 [&>*]:min-w-0">
          {found.length > 0 && (
            <section aria-labelledby="link-found">
              <h3 id="link-found" className="text-lg font-bold">{l.found}</h3>
              <ul lang="th" className="mt-3 grid gap-3">
                {found.map((e, i) => (
                  <li key={`${e.code}-${i}`} className="flex gap-3">
                    <span aria-hidden="true" className={`mt-[0.6em] size-2 shrink-0 rounded-full ${tone.bar}`} />
                    <span>
                      <span className="font-semibold">{e.title}</span>
                      <span className="mt-0.5 block text-[0.95rem] text-muted">{e.detail}</span>
                    </span>
                  </li>
                ))}
              </ul>
            </section>
          )}
          {notes.length > 0 && (
            <section aria-labelledby="link-notes">
              <h3 id="link-notes" className="text-lg font-bold">{l.notes}</h3>
              <ul lang="th" className="mt-3 grid gap-3">
                {notes.map((e, i) => (
                  <li key={`${e.code}-${i}`} className="flex gap-3">
                    <IconInfo className="mt-0.5 size-5 shrink-0 text-accent" />
                    <span>
                      <span className="font-semibold">{e.title}</span>
                      <span className="mt-0.5 block text-[0.95rem] text-muted">{e.detail}</span>
                    </span>
                  </li>
                ))}
              </ul>
            </section>
          )}
          <section aria-labelledby="link-cov">
            <h3 id="link-cov" className="text-lg font-bold">{l.coverage}</h3>
            <ul className="mt-3 grid gap-2">
              {shown.map((k) => {
                const done = r.checks[k] === "completed";
                return (
                  <li key={k} className="flex gap-3">
                    {done ? <IconShieldCheck className="mt-0.5 size-5 shrink-0 text-accent" /> : <IconInfo className="mt-0.5 size-5 shrink-0 text-muted" />}
                    <span>
                      {checkText(k)}
                      {k === "feeds" && freshest && r.checks.feeds !== "unavailable" && <span className="block text-sm text-muted" dir="ltr">{freshest}</span>}
                    </span>
                  </li>
                );
              })}
            </ul>
          </section>
          {r.checks.destination === "available" && <ScanPanel url={url} />}
          <section aria-labelledby="link-do">
            <h3 id="link-do" className="text-lg font-bold">{c.doNow}</h3>
            <ul lang="th" className="mt-3 grid gap-2">
              {r.advice.map((a) => (
                <li key={a} className="flex gap-3">
                  <IconArrow className="mt-1 size-5 shrink-0 text-accent" />
                  <span>{a}</span>
                </li>
              ))}
            </ul>
          </section>
          <div className="grid gap-3 sm:grid-cols-2">
            <button type="button" onClick={onAgain} className="btn btn-primary !min-h-14 !rounded-xl !shadow-none">
              <IconRestart className="size-5" />
              {l.again}
            </button>
            {risky ? (
              <a href="tel:1441" className="btn btn-ghost !min-h-14 !rounded-xl text-ink">
                <IconPhone className="size-5" />
                {c.result.call}
              </a>
            ) : null}
          </div>
        </div>
      </article>
    </m.div>
  );
}

/** What the checker found inside a message: every link and every number, each with its own verdict. */
function Parts({ links, phones }: { links: LinkResult[]; phones: PhoneCheck[] }) {
  const { t } = useI18n();
  const c = t.check;
  const chip = (tone: { head: string; ink: string }, label: string) => (
    <span className={`inline-flex shrink-0 items-center rounded-full px-2.5 py-0.5 text-sm font-semibold ${tone.head} ${tone.ink}`}>{label}</span>
  );
  return (
    <section aria-labelledby="parts-title">
      <h3 id="parts-title" className="text-lg font-bold">{c.parts.title}</h3>
      <p className="mt-1 text-sm text-muted">{fmt(c.parts.found, { links: links.length, phones: phones.length })}</p>
      <ul className="mt-3 grid gap-2">
        {links.map((l, i) => {
          const top = l.evidence.find((e) => e.kind === "risk") ?? l.evidence[0];
          return (
            <li key={`l${i}`} className="rounded-xl bg-canvas p-3 ring-1 ring-line">
              <div className="flex flex-wrap items-center gap-2">
                <IconLink className="size-5 shrink-0 text-muted" />
                <span dir="ltr" className="min-w-0 break-all font-semibold">{l.displayHost}</span>
                {chip(LINK_TONE[l.verdict], c.link.verdictShort[l.verdict])}
              </div>
              {top && <p lang="th" className="mt-1 pl-7 text-[0.95rem] text-muted">{top.title}</p>}
              {l.checks.feeds !== "completed" && <p className="mt-0.5 pl-7 text-sm text-muted">{c.link.checks.feeds[l.checks.feeds as keyof typeof c.link.checks.feeds] ?? ""}</p>}
            </li>
          );
        })}
        {phones.map((p, i) => (
          <li key={`p${i}`} className="rounded-xl bg-canvas p-3 ring-1 ring-line">
            <div className="flex flex-wrap items-center gap-2">
              <IconPhone className="size-5 shrink-0 text-muted" />
              <span dir="ltr" className="font-semibold tabular-nums">{p.number}</span>
              {/* A number that is on no list is not shown as safe: the message around it may still be a scam. */}
              {p.level === "safe" ? chip({ head: "bg-white ring-1 ring-line", ink: "text-muted" }, c.parts.phoneNotListed) : chip(TONE[p.level], c.result[p.level].title)}
            </div>
            {p.level !== "safe" && p.reasons[0] && <p lang="th" className="mt-1 pl-7 text-[0.95rem] text-muted">{p.reasons[0]}</p>}
          </li>
        ))}
      </ul>
    </section>
  );
}

function Marked({ text, ranges }: { text: string; ranges: [number, number][] }) {
  const out: ReactNode[] = [];
  let at = 0;
  ranges.forEach(([a, b], i) => {
    if (a > at) out.push(<Fragment key={`t${i}`}>{text.slice(at, a)}</Fragment>);
    out.push(
      <mark key={`m${i}`} className="rounded bg-amber-soft px-0.5 font-semibold text-amber-ink underline decoration-amber decoration-2 underline-offset-4">
        {text.slice(a, b)}
      </mark>,
    );
    at = b;
  });
  if (at < text.length) out.push(<Fragment key="end">{text.slice(at)}</Fragment>);
  return <>{out}</>;
}

function Spinner({ className = "" }: { className?: string }) {
  return <span aria-hidden="true" className={`inline-block size-5 shrink-0 animate-spin rounded-full border-[2.5px] border-current border-r-transparent motion-reduce:animate-none ${className}`} />;
}

/** Cloudflare's answer about one scan, as check-api passes it on. */
type Scan = {
  status: "pending" | "done" | "failed";
  finalUrl?: string | null;
  finalDomain?: string | null;
  title?: string | null;
  malicious?: boolean | null;
  categories?: string[];
  phishing?: string[];
  scannedAt?: string | null;
  screenshot?: string | null;
  reportUrl?: string;
  errors?: string[];
  /** Cloudflare would not rescan the site, so this is its newest earlier scan. */
  reused?: boolean;
  submittedUrl?: string | null;
};

/**
 * "Open the page for me": only when the visitor asks. Cloudflare's URL Scanner opens the page in its own
 * browser; on the free plan the scan is public, which the button says before anything is sent.
 */
function ScanPanel({ url }: { url: string }) {
  const { t } = useI18n();
  const s = t.check.scan;
  type St = { k: "idle" } | { k: "sending" } | { k: "waiting"; id: string; sent: string; since: number } | { k: "done"; scan: Scan; sent: string; img: string | null } | { k: "error"; code: string; wait?: number };
  const [st, setSt] = useState<St>({ k: "idle" });

  useEffect(() => {
    if (st.k !== "waiting") return;
    let stop = false;
    const tick = async () => {
      if (stop) return;
      try {
        const res = await fetch(`${API}/check/url/scan/${st.id}`);
        if (res.ok) {
          const scan = (await res.json()) as Scan;
          if (scan.status !== "pending") {
            // Loaded straight from the checking server (allowed by the page's img-src).
            if (!stop) setSt({ k: "done", scan, sent: st.sent, img: scan.screenshot ? `${API}${scan.screenshot}` : null });
            return;
          }
        }
      } catch { /* try again below */ }
      if (Date.now() - st.since > 150_000) { if (!stop) setSt({ k: "error", code: "timeout" }); return; }
      setTimeout(tick, 8000);
    };
    const first = setTimeout(tick, 12000);
    return () => { stop = true; clearTimeout(first); };
  }, [st]);

  const start = async () => {
    setSt({ k: "sending" });
    try {
      const res = await fetch(`${API}/check/url/scan`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ url }) });
      const o = await res.json();
      if (res.ok && o.scan) setSt({ k: "waiting", id: o.scan, sent: o.sentUrl, since: Date.now() });
      else setSt({ k: "error", code: String(o.error ?? "scan_failed"), wait: o.retryAfter });
    } catch {
      setSt({ k: "error", code: "network" });
    }
  };

  return (
    <section aria-labelledby="scan-title" className="rounded-xl bg-canvas p-4 ring-1 ring-line">
      <h3 id="scan-title" className="text-lg font-bold">{s.title}</h3>
      {st.k === "idle" && (
        <>
          <p className="mt-1 text-[0.95rem] text-muted">{s.what}</p>
          <p className="mt-2 text-sm font-semibold text-amber-ink">{s.publicWarning}</p>
          <button type="button" onClick={start} className="btn btn-primary mt-3 w-full !rounded-xl">{s.button}</button>
        </>
      )}
      {(st.k === "sending" || st.k === "waiting") && (
        <p role="status" className="mt-2 text-[0.95rem]">{s.waiting}{st.k === "waiting" && <span dir="ltr" className="mt-1 block break-all text-sm text-muted">{st.sent}</span>}</p>
      )}
      {st.k === "error" && (
        <div className="mt-2">
          <p role="alert" className="text-[0.95rem]">{(s.errors as Record<string, string>)[st.code] ?? s.errors.scan_failed}{st.wait ? ` (${st.wait} ${s.seconds})` : ""}</p>
          <button type="button" onClick={() => setSt({ k: "idle" })} className="btn mt-2 w-full !rounded-xl">{s.retry}</button>
        </div>
      )}
      {st.k === "done" && <ScanResult scan={st.scan} sent={st.sent} img={st.img} />}
    </section>
  );
}

function ScanResult({ scan, sent, img }: { scan: Scan; sent: string; img: string | null }) {
  const { t, lang } = useI18n();
  // No screenshot at all (neither phone nor desktop size): show nothing rather than a broken image.
  const [imgFailed, setImgFailed] = useState(false);
  const s = t.check.scan;
  if (scan.status === "failed")
    return (
      <div className="mt-2">
        <p className="text-[0.95rem]">{s.failed}</p>
        {(scan.errors?.length ?? 0) > 0 && (
          <p className="mt-1 text-sm text-muted">
            {s.cfError} <span dir="ltr" lang="en" className="break-words [overflow-wrap:anywhere]">{scan.errors!.join(" · ")}</span>
          </p>
        )}
      </div>
    );
  const bad = scan.malicious === true || (scan.phishing?.length ?? 0) > 0;
  const moved = scan.finalUrl && scan.finalUrl.replace(/\/$/, "") !== (scan.reused ? scan.submittedUrl ?? sent : sent).replace(/\/$/, "");
  const when = scan.scannedAt ? new Date(scan.scannedAt).toLocaleString(lang === "th" ? "th-TH" : "en-GB", { dateStyle: "medium", timeStyle: "short" }) : "";
  return (
    <div className="mt-3 grid gap-3 [&>*]:min-w-0">
      {scan.reused && (
        <p className="rounded-lg bg-amber-soft px-3 py-2 text-sm text-amber-ink">
          {fmt(s.reused, { when })}
          {scan.submittedUrl && scan.submittedUrl.replace(/\/$/, "") !== sent.replace(/\/$/, "") && (
            <span className="block">{s.reusedOf} <span dir="ltr" className="break-all [overflow-wrap:anywhere]">{scan.submittedUrl}</span></span>
          )}
        </p>
      )}
      <p className={`rounded-lg px-3 py-2 font-semibold ${bad ? "bg-[#FDEDED] text-[#9B1C1C]" : "bg-white text-ink ring-1 ring-line"}`}>
        {bad ? s.malicious : scan.malicious === false ? s.notMalicious : s.noVerdict}
        {bad && (scan.phishing?.length ?? 0) > 0 && <span className="block text-sm font-normal">{s.posesAs} {scan.phishing!.join(", ")}</span>}
      </p>
      {moved && (
        <p className="text-[0.95rem]">{s.endedAt} <span dir="ltr" className="break-all font-semibold [overflow-wrap:anywhere]">{scan.finalUrl}</span></p>
      )}
      {scan.title && <p className="text-[0.95rem] text-muted">{s.pageTitle} “{scan.title}”</p>}
      {img && !imgFailed && (
        <figure>
          {/* eslint-disable-next-line @next/next/no-img-element -- a one-off image from the checking server */}
          <img src={img} alt={s.screenshotAlt} onError={() => setImgFailed(true)} className="mx-auto max-h-[640px] w-auto max-w-full rounded-lg ring-1 ring-line" />
          <figcaption className="mt-1 text-center text-sm text-muted">{s.screenshotCaption}</figcaption>
        </figure>
      )}
      <p className="text-sm text-muted">{s.disclaimer}{scan.reportUrl && <> · <a href={scan.reportUrl} target="_blank" rel="noopener noreferrer" className="underline">{s.report}</a></>}</p>
    </div>
  );
}
