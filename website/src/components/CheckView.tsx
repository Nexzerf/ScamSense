"use client";

import { AnimatePresence, m } from "framer-motion";
import { useEffect, useRef, useState } from "react";
import checkApi from "@/data/check-api.json";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { DownloadButton } from "./Download";
import { Footer } from "./Footer";
import { IconArrow, IconCheck, IconClose, IconCopy, IconInfo, IconLock, IconPhone, IconRestart } from "./Icons";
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
            <p className="enter mt-6 flex items-center gap-3 text-sm font-semibold tracking-wide text-accent-ink" style={{ "--d": "60ms" } as React.CSSProperties}>
              <span aria-hidden="true" className="h-0.5 w-7 rounded-full bg-accent" />
              {c.kicker}
            </p>
            <h1 className="enter mt-3 text-[2rem] font-bold leading-tight sm:text-5xl" style={{ "--d": "120ms" } as React.CSSProperties}>
              {c.title}
            </h1>
            <p className="enter mt-4 max-w-2xl text-lg text-muted" style={{ "--d": "180ms" } as React.CSSProperties}>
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
                <label htmlFor="msg" className="text-lg font-bold">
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
                  className="mt-3 block min-h-44 w-full resize-y rounded-2xl bg-canvas px-4 py-3.5 text-lg leading-relaxed ring-1 ring-line placeholder:text-muted/80 focus:bg-white focus:outline-none focus:ring-2 focus:ring-accent"
                />
                <div id="msg-help" className="mt-2 flex flex-wrap items-center justify-between gap-x-4 gap-y-1 text-sm text-muted">
                  <span>{text.length > MAX ? fmt(c.tooLong, { max: MAX.toLocaleString() }) : text ? fmt(c.count, { n: text.length.toLocaleString(), max: MAX.toLocaleString() }) : ""}</span>
                </div>
                {pasteNote && <p className="mt-2 text-sm font-semibold text-amber-ink">{c.errors.pasteDenied}</p>}

                <div className="mt-5 flex flex-wrap gap-3">
                  <button type="submit" disabled={checking} className="btn btn-primary w-full !min-h-14 text-lg disabled:cursor-wait disabled:opacity-80 sm:w-auto">
                    {checking ? <Spinner /> : <IconCheck className="size-5" strokeWidth={2.4} />}
                    {checking ? c.checking : c.submit}
                  </button>
                  {canPaste && (
                    <button type="button" onClick={paste} className="btn btn-ghost !min-h-14 flex-1 sm:flex-none">
                      <IconCopy className="size-5" />
                      {c.paste}
                    </button>
                  )}
                  {text && !checking && (
                    <button type="button" onClick={reset} className="btn btn-ghost !min-h-14">
                      <IconClose className="size-5" />
                      {c.clear}
                    </button>
                  )}
                </div>
              </form>

              {/* Examples */}
              <div className="mt-6 flex flex-wrap items-center gap-2 text-sm">
                <span className="text-muted">{c.examples}</span>
                {c.exampleItems.map((x) => (
                  <button
                    key={x.label}
                    type="button"
                    onClick={() => {
                      setText(x.text);
                      setState({ k: "idle" });
                      box.current?.focus();
                    }}
                    className="min-h-11 rounded-full bg-canvas px-4 font-semibold text-ink ring-1 ring-line transition-colors hover:bg-accent-soft hover:text-accent-ink"
                  >
                    {x.label}
                  </button>
                ))}
              </div>

              <p className="mt-6 flex gap-3 rounded-2xl bg-canvas p-4 text-sm text-muted">
                <IconLock className="mt-0.5 size-5 shrink-0 text-accent-ink" />
                <span>{c.privacy}</span>
              </p>

              {/* Status: read out by screen readers as it changes */}
              <div aria-live="polite" className="empty:hidden">
                {checking && state.slow && (
                  <p className="mt-5 flex items-start gap-3 rounded-2xl bg-accent-soft p-4 font-semibold text-accent-ink">
                    <Spinner className="mt-1" />
                    {c.waking}
                  </p>
                )}
                {errorText && (
                  <div id="msg-error" role="alert" className="mt-5 rounded-2xl bg-amber-soft p-4 text-amber-ink ring-1 ring-amber/40">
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
                  <h2 id="how-title" className="text-xl font-bold">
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
                  <a href="tel:1441" className="btn btn-ghost mt-6 w-full text-ink sm:w-auto">
                    <IconPhone className="size-5" />
                    {t.footer.hotline}
                  </a>
                </section>
              </Reveal>
              <Reveal i={1}>
                <section aria-labelledby="app-title" className="rounded-[var(--radius-panel)] bg-ink px-5 py-7 text-white sm:px-8">
                  <h2 id="app-title" className="text-xl font-bold">
                    {c.app.title}
                  </h2>
                  <p className="mt-3 text-white/80">{c.app.body}</p>
                  <DownloadButton className="mt-6 w-full sm:w-auto" />
                </section>
              </Reveal>
            </aside>
          </div>
        </div>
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

function ResultCard({ r, headRef, onAgain }: { r: Result; headRef: React.RefObject<HTMLHeadingElement | null>; onAgain: () => void }) {
  const { t, lang } = useI18n();
  const c = t.check.result;
  const tone = TONE[r.level];
  const reasons = r.signals.filter((s) => s.weight > 0);
  const shown = reasons.length ? reasons : r.signals;
  const aiPct = r.ai.used && r.ai.probability != null ? Math.round(r.ai.probability * 100) : null;
  return (
    <m.div
      data-motion
      initial={{ opacity: 0, y: 16 }}
      animate={{ opacity: 1, y: 0 }}
      exit={{ opacity: 0, y: -8 }}
      transition={{ duration: 0.4, ease }}
      className="mt-6 scroll-mt-24"
    >
      <div className={`rounded-3xl p-5 sm:p-7 ${tone.box}`}>
        <div className="flex items-start gap-4">
          <span aria-hidden="true" className={`grid size-14 shrink-0 place-items-center rounded-full text-3xl font-bold ${tone.icon}`}>
            {r.level === "safe" ? <IconCheck className="size-8" strokeWidth={2.4} /> : "!"}
          </span>
          <div className="min-w-0">
            <h2 ref={headRef} tabIndex={-1} className="text-[1.75rem] font-bold leading-tight focus:outline-none sm:text-3xl">
              {c[r.level].title}
            </h2>
            <p className="mt-1 text-lg font-semibold">{c[r.level].lead}</p>
          </div>
        </div>
        <div className="mt-4 flex flex-wrap gap-2 text-sm font-semibold">
          <span className={`rounded-full px-3 py-1 ${tone.badge}`}>{fmt(c.score, { score: r.score })}</span>
          <span className={`rounded-full px-3 py-1 ${tone.badge}`}>{c.as[r.type]}</span>
        </div>
        {r.summary && (
          <p lang="th" className="mt-4 text-[1.05rem] leading-relaxed">
            {r.summary}
          </p>
        )}
      </div>

      {shown.length > 0 && (
        <div className="mt-5">
          <h3 className="font-bold">{c.reasons}</h3>
          <ul lang="th" className="mt-3 grid gap-2.5">
            {shown.map((s, i) => (
              <li key={`${s.title}-${i}`} className={`rounded-2xl px-4 py-3 ${s.weight > 0 && r.level !== "safe" ? "bg-amber-soft text-amber-ink" : "bg-canvas"}`}>
                <p className="flex items-start gap-2.5 font-semibold">
                  <span aria-hidden="true" className={`mt-2 size-2 shrink-0 rounded-full ${s.weight > 0 && r.level !== "safe" ? "bg-amber" : "bg-accent"}`} />
                  {s.title}
                </p>
                {s.detail && <p className="mt-1 pl-[1.125rem] text-[0.95rem] opacity-90">{s.detail}</p>}
                {s.evidence && (
                  <p className="mt-1.5 pl-[1.125rem]">
                    <span className="inline-block max-w-full break-all rounded-md bg-white/80 px-2 py-0.5 font-mono text-sm ring-1 ring-black/5">{s.evidence}</span>
                  </p>
                )}
              </li>
            ))}
          </ul>
        </div>
      )}

      {aiPct != null && r.type === "message" && (
        <p className="mt-4 flex items-center gap-2 text-sm text-muted">
          <IconInfo className="size-5 shrink-0" />
          {fmt(c.ai, { p: aiPct })}
        </p>
      )}

      {r.advice.length > 0 && (
        <div className="mt-5">
          <h3 className="font-bold">{c.advice}</h3>
          <ul lang="th" className="mt-3 grid gap-2">
            {r.advice.map((a) => (
              <li key={a} className="flex gap-3">
                <IconArrow className="mt-1 size-5 shrink-0 text-accent" />
                <span>{a}</span>
              </li>
            ))}
          </ul>
        </div>
      )}

      {lang === "en" && c.engineNote && <p className="mt-4 text-sm text-muted">{c.engineNote}</p>}

      <div className="mt-6 flex flex-wrap gap-3">
        <button type="button" onClick={onAgain} className="btn btn-primary !min-h-12">
          <IconRestart className="size-5" />
          {c.again}
        </button>
        {r.level !== "safe" && (
          <a href="tel:1441" className="btn btn-ghost !min-h-12 text-ink">
            <IconPhone className="size-5" />
            {t.footer.hotline}
          </a>
        )}
      </div>
    </m.div>
  );
}

function Spinner({ className = "" }: { className?: string }) {
  return <span aria-hidden="true" className={`inline-block size-5 shrink-0 animate-spin rounded-full border-[2.5px] border-current border-r-transparent motion-reduce:animate-none ${className}`} />;
}
