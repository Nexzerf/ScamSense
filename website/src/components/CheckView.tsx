"use client";

import { AnimatePresence, m } from "framer-motion";
import { useEffect, useRef, useState } from "react";
import checkApi from "@/data/check-api.json";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { DownloadButton } from "./Download";
import { Faq } from "./Faq";
import { Footer } from "./Footer";
import { IconArrow, IconCheck, IconClose, IconCopy, IconLock, IconPhone, IconRestart } from "./Icons";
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
type State =
  | { k: "idle" }
  | { k: "checking"; slow: boolean }
  | { k: "done"; r: Result }
  | { k: "error"; msg: "network" | "rate" | "busy" | "empty"; serverMsg?: string };

class Retry extends Error {}

/** One check. Throws Retry while the server is still waking up (no answer, or the host's own 5xx page). */
async function postCheck(text: string, signal: AbortSignal): Promise<{ ok: true; r: Result } | { ok: false; code: string; message?: string }> {
  let res: Response;
  try {
    // text/plain keeps this a "simple" request: no CORS preflight round trip.
    res = await fetch(`${API}/check`, { method: "POST", headers: { "Content-Type": "text/plain;charset=UTF-8" }, body: JSON.stringify({ text }), signal });
  } catch (e) {
    if (signal.aborted) throw e;
    throw new Retry();
  }
  const body = await res.json().catch(() => null);
  if (!body) throw new Retry(); // not our server answering yet
  if (res.ok) return { ok: true, r: body as Result };
  return { ok: false, code: String(body.error ?? "network"), message: body.message };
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
    if (state.k === "done") resultHead.current?.focus({ preventScroll: false });
  }, [state.k]);

  async function check() {
    const input = text.trim();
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
    try {
      for (;;) {
        try {
          const out = await postCheck(input.slice(0, MAX), ctl.signal);
          if (out.ok) setState({ k: "done", r: out.r });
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
    box.current?.focus();
    box.current?.scrollIntoView({ block: "center", behavior: "smooth" });
  }

  const checking = state.k === "checking";
  const errorText =
    state.k === "error" ? (state.msg === "empty" ? (lang === "th" && state.serverMsg) || c.errors.empty : c.errors[state.msg]) : null;

  return (
    <>
      <PageMeta page="check" />
      <Navbar onHome={false} current="/check/" />
      <main id="main" className="px-3 sm:px-6">
        <div className="mx-auto max-w-[1200px]">
          <header id="top" className="px-2 pb-8 pt-8 md:pb-12 md:pt-14">
            <a href="/" className="enter group inline-flex min-h-12 items-center gap-2 font-semibold text-accent-ink" style={{ "--d": "0ms" } as React.CSSProperties}>
              <IconArrow className="size-4 rotate-180 transition-transform group-hover:-translate-x-0.5" />
              {c.back}
            </a>
            {/* The kicker line is part of the h1, so the heading carries the search phrase as well as the question. */}
            <h1 className="mt-6 text-[1.6rem] font-bold leading-tight sm:text-4xl">
              <span className="enter flex items-center gap-3 text-sm font-semibold leading-normal tracking-wide text-accent-ink" style={{ "--d": "60ms" } as React.CSSProperties}>
                <span aria-hidden="true" className="h-0.5 w-7 shrink-0 rounded-full bg-accent" />
                {c.titleLead}
              </span>{" "}
              <span className="enter mt-3 block" style={{ "--d": "120ms" } as React.CSSProperties}>
                {c.title}
              </span>
            </h1>
            <p className="enter mt-3 max-w-2xl text-muted" style={{ "--d": "180ms" } as React.CSSProperties}>
              {c.sub}
            </p>
          </header>

          <div className="grid items-start gap-6 lg:grid-cols-[1.45fr_1fr]">
            {/* The checker */}
            <section aria-label={c.kicker} className="enter rounded-[var(--radius-panel)] bg-white px-5 py-7 ring-1 ring-line sm:px-8 sm:py-9" style={{ "--d": "240ms" } as React.CSSProperties}>
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  check();
                }}
              >
                <div className="flex items-end justify-between gap-3">
                  <label htmlFor="msg" className="font-bold">
                    {c.label}
                  </label>
                  {canPaste && !text && (
                    <button type="button" onClick={paste} className="inline-flex min-h-12 items-center gap-2 rounded-full px-3 font-semibold text-accent-ink hover:bg-accent-soft">
                      <IconCopy className="size-5" />
                      {c.paste}
                    </button>
                  )}
                </div>
                <div className="relative mt-2">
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
                    rows={5}
                    placeholder={c.placeholder}
                    aria-describedby="msg-help msg-error"
                    aria-invalid={state.k === "error" && state.msg === "empty"}
                    className="block min-h-36 w-full resize-y rounded-xl bg-canvas py-3 pl-4 pr-14 leading-relaxed ring-1 ring-line placeholder:text-muted/80 focus:bg-white focus:outline-none focus:ring-2 focus:ring-accent"
                  />
                  {text && !checking && (
                    <button
                      type="button"
                      onClick={reset}
                      aria-label={c.clear}
                      title={c.clear}
                      className="absolute right-1.5 top-1.5 grid size-12 place-items-center rounded-full text-muted hover:bg-line/60 hover:text-ink"
                    >
                      <IconClose className="size-5" />
                    </button>
                  )}
                </div>
                {text.length > MAX && (
                  <p id="msg-help" className="mt-2 text-sm text-muted">
                    {fmt(c.tooLong, { max: MAX.toLocaleString() })}
                  </p>
                )}
                {pasteNote && <p className="mt-2 text-sm font-semibold text-amber-ink">{c.errors.pasteDenied}</p>}

                <button type="submit" disabled={checking} className="btn btn-primary mt-4 w-full !min-h-[3.25rem] disabled:cursor-wait disabled:opacity-80">
                  {checking ? <Spinner /> : <IconCheck className="size-5" strokeWidth={2.4} />}
                  {checking ? c.checking : c.submit}
                </button>
                <p className="mt-3 flex items-start gap-2 text-sm text-muted">
                  <IconLock className="mt-0.5 size-4 shrink-0" />
                  {c.privacy}
                </p>
              </form>

              {/* Examples: only before there is a result, so the result sits right under the button */}
              {state.k !== "done" && (
                <div className="mt-6 border-t border-line pt-5">
                  <p className="text-sm text-muted">{c.examples}</p>
                  <div className="mt-2 flex flex-wrap gap-2">
                    {c.exampleItems.map((x) => (
                      <button
                        key={x.label}
                        type="button"
                        onClick={() => {
                          setText(x.text);
                          setState({ k: "idle" });
                          box.current?.focus();
                        }}
                        className="min-h-11 rounded-full bg-canvas px-4 text-sm font-semibold text-ink ring-1 ring-line transition-colors hover:bg-accent-soft hover:text-accent-ink"
                      >
                        {x.label}
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {/* Status: read out by screen readers as it changes */}
              <div aria-live="polite" className="empty:hidden">
                {checking && state.slow && (
                  <p className="mt-5 flex items-start gap-3 rounded-xl bg-accent-soft p-4 font-semibold text-accent-ink">
                    <Spinner className="mt-1" />
                    {c.waking}
                  </p>
                )}
                {errorText && (
                  <div id="msg-error" role="alert" className="mt-5 rounded-xl bg-amber-soft p-4 text-amber-ink ring-1 ring-amber/40">
                    <p className="font-semibold">{errorText}</p>
                    {state.k === "error" && state.msg !== "empty" && (
                      <button type="button" onClick={check} className="btn btn-ghost mt-3 !min-h-12">
                        <IconRestart className="size-5" />
                        {c.errors.retry}
                      </button>
                    )}
                  </div>
                )}
              </div>

              <AnimatePresence mode="wait">
                {state.k === "done" && <ResultCard key={JSON.stringify(state.r).length + state.r.score} r={state.r} headRef={resultHead} onAgain={reset} />}
              </AnimatePresence>
            </section>

            {/* How it works + the app */}
            <aside className="grid gap-6">
              <Reveal>
                <section aria-labelledby="how-title" className="rounded-[var(--radius-panel)] bg-white px-5 py-7 ring-1 ring-line sm:px-8">
                  <h2 id="how-title" className="text-lg font-bold">
                    {c.how.title}
                  </h2>
                  <ul className="mt-4 grid gap-3.5">
                    {c.how.items.map((x) => (
                      <li key={x} className="flex gap-3">
                        <IconCheck className="mt-1 size-5 shrink-0 text-accent" />
                        <span>{x}</span>
                      </li>
                    ))}
                  </ul>
                </section>
              </Reveal>
              <Reveal i={1}>
                <section aria-labelledby="app-title" className="rounded-[var(--radius-panel)] bg-ink px-5 py-7 text-white sm:px-8">
                  <h2 id="app-title" className="text-lg font-bold">
                    {c.app.title}
                  </h2>
                  <p className="mt-3 text-white/80">{c.app.body}</p>
                  <DownloadButton className="mt-6 w-full sm:w-auto" />
                </section>
              </Reveal>
            </aside>
          </div>
        </div>
        <Faq id="check-faq" kicker={c.faq.kicker} title={c.faq.title} items={c.faq.items} className="mx-auto max-w-[1200px] px-1 pb-20 pt-16 sm:px-0 md:pb-28 md:pt-24" />
      </main>
      <Footer install={false} />
    </>
  );
}

const TONE: Record<Level, { box: string; badge: string; icon: string }> = {
  // The app's alert colours: AlertRed gradient, amber, and the "safe" green of the demo.
  dangerous: { box: "bg-[linear-gradient(180deg,#C81E1E_0%,#8E1616_100%)] text-white", badge: "bg-white/16", icon: "bg-white/16" },
  suspicious: { box: "bg-amber-soft text-amber-ink ring-1 ring-amber/50", badge: "bg-white/70", icon: "bg-amber text-ink" },
  safe: { box: "bg-[linear-gradient(180deg,#0F7A4A_0%,#0A5636_100%)] text-white", badge: "bg-white/16", icon: "bg-white/16" },
};

/** Reasons shown before "show all": the strongest few, one line each. */
const TOP_REASONS = 3;
const TOP_ADVICE = 3;

function ResultCard({ r, headRef, onAgain }: { r: Result; headRef: React.RefObject<HTMLHeadingElement | null>; onAgain: () => void }) {
  const { t, lang } = useI18n();
  const c = t.check.result;
  const [all, setAll] = useState(false);
  const tone = TONE[r.level];
  const risky = r.level !== "safe";
  // Strongest first. A safe result lists the engine's notes instead (e.g. "looks like an OTP message").
  const found = r.signals.filter((s) => s.weight > 0).sort((a, b) => b.weight - a.weight);
  const reasons = found.length ? found : r.signals;
  const shown = all ? reasons : reasons.slice(0, TOP_REASONS);
  const hasMore = reasons.length > TOP_REASONS || (risky && reasons.some((s) => s.detail || s.evidence));
  const advice = all ? r.advice : r.advice.slice(0, TOP_ADVICE);
  const aiPct = r.type === "message" && r.ai.used && r.ai.probability != null ? Math.round(r.ai.probability * 100) : null;
  return (
    <m.div
      data-motion
      initial={{ opacity: 0, y: 16 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0, y: -8 }}
      transition={{ duration: 0.4, ease }}
      className="mt-6 scroll-mt-24"
    >
      {/* Verdict */}
      <div className={`rounded-xl p-5 sm:p-6 ${tone.box}`}>
        <div className="flex items-center gap-4">
          <span aria-hidden="true" className={`grid size-11 shrink-0 place-items-center rounded-full text-xl font-bold sm:size-12 sm:text-2xl ${tone.icon}`}>
            {risky ? "!" : <IconCheck className="size-6" strokeWidth={2.4} />}
          </span>
          <h2 ref={headRef} tabIndex={-1} className="text-xl font-bold leading-tight focus:outline-none sm:text-2xl">
            {c[r.level].title}
          </h2>
        </div>
        <p className="mt-3 font-semibold leading-snug">{c[r.level].lead}</p>
        <p className="mt-4 flex flex-wrap gap-2 text-sm font-semibold">
          <span className={`rounded-full px-3 py-1 ${tone.badge}`}>{fmt(c.score, { score: r.score })}</span>
          {aiPct != null && <span className={`rounded-full px-3 py-1 ${tone.badge}`}>{fmt(c.aiBadge, { p: aiPct })}</span>}
        </p>
      </div>

      {/* What was found: one line each until "show all" */}
      {shown.length > 0 && (
        <section className="mt-6" aria-labelledby="reasons-title">
          <h3 id="reasons-title" className="font-bold">
            {c.reasons}
          </h3>
          <ul lang="th" className="mt-2 divide-y divide-line">
            {shown.map((s, i) => (
              <li key={`${s.title}-${i}`} className="py-2.5">
                <p className="flex items-start gap-3 font-semibold">
                  <span aria-hidden="true" className={`mt-2.5 size-2 shrink-0 rounded-full ${risky && s.weight > 0 ? "bg-amber" : "bg-accent"}`} />
                  {s.title}
                </p>
                {all && s.detail && <p className="mt-1 pl-5 text-[0.95rem] text-muted">{s.detail}</p>}
                {all && s.evidence && (
                  <p className="mt-1.5 pl-5">
                    <span className="inline-block max-w-full break-all rounded-md bg-canvas px-2 py-0.5 font-mono text-sm ring-1 ring-line">{s.evidence}</span>
                  </p>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}

      {/* What to do */}
      {risky && advice.length > 0 && (
        <section className="mt-5 rounded-xl bg-canvas p-4" aria-labelledby="advice-title">
          <h3 id="advice-title" className="font-bold">
            {c.advice}
          </h3>
          <ul lang="th" className="mt-2 grid gap-2">
            {advice.map((a) => (
              <li key={a} className="flex gap-3">
                <IconArrow className="mt-1 size-5 shrink-0 text-accent" />
                <span>{a}</span>
              </li>
            ))}
          </ul>
        </section>
      )}

      {(hasMore || r.advice.length > TOP_ADVICE) && (
        <button
          type="button"
          onClick={() => setAll((v) => !v)}
          aria-expanded={all}
          className="mt-3 inline-flex min-h-12 items-center gap-2 font-semibold text-accent-ink underline decoration-2 underline-offset-4"
        >
          {all ? c.showLess : fmt(c.showAll, { n: reasons.length })}
          <IconArrow className={`size-4 transition-transform ${all ? "-rotate-90" : "rotate-90"}`} />
        </button>
      )}

      {lang === "en" && c.engineNote && <p className="mt-2 text-sm text-muted">{c.engineNote}</p>}

      <div className="mt-5 flex flex-wrap gap-3">
        <button type="button" onClick={onAgain} className="btn btn-primary !min-h-12">
          <IconRestart className="size-5" />
          {c.again}
        </button>
        {risky && (
          <a href="tel:1441" className="btn btn-ghost !min-h-12 text-ink">
            <IconPhone className="size-5" />
            {c.call}
          </a>
        )}
      </div>
    </m.div>
  );
}

function Spinner({ className = "" }: { className?: string }) {
  return <span aria-hidden="true" className={`inline-block size-5 shrink-0 animate-spin rounded-full border-[2.5px] border-current border-r-transparent motion-reduce:animate-none ${className}`} />;
}
