"use client";

import { AnimatePresence, m } from "framer-motion";
import { useEffect, useState, type ReactNode, type SVGProps } from "react";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { Reveal } from "./Reveal";
import { IconCheck, IconMessageSearch, IconPhone, IconRestart, IconShieldPause } from "./Icons";

type Scenario = "call" | "bank" | "sms";
type Outcome = "hung" | "kept" | "cancel" | "call" | "hotline" | "continue" | "blocked" | "ok";

/** Same hold as the app's TransferGuardPolicy.holdSeconds(dangerous = true). */
const HOLD_SECONDS = 10;
/** LiveCallService.HANG_UP_DELAY_MS = 4 s: the alert counts down, then hangs up. */
const HANG_UP_SECONDS = 4;
/** Illustrative scores for the three caption lines (the app scores every utterance). */
const SCORES = [0, 14, 52, 88];
const ease = [0.22, 1, 0.36, 1] as const;
const RED = "#C81E1E"; // ScamAlertActivity AlertRed
const CHIP = ["#30D158", "#FF9F0A", "#FF453A"]; // CaptionOverlay status colours

export function Demo() {
  const { t } = useI18n();
  const d = t.demo;
  const [scenario, setScenario] = useState<Scenario>("call");
  const [step, setStep] = useState(0);
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [line, setLine] = useState(0); // caption lines heard so far
  const [count, setCount] = useState(0); // hang-up countdown or transfer hold
  const [secs, setSecs] = useState(0); // call timer
  const [sent, setSent] = useState(false); // caregiver SMS sent
  const [sheet, setSheet] = useState<"why" | "confirm" | null>(null);

  const reset = (s: Scenario = scenario) => {
    setScenario(s);
    setStep(0);
    setOutcome(null);
    setLine(0);
    setCount(0);
    setSecs(0);
    setSent(false);
    setSheet(null);
  };
  const finish = (o: Outcome) => {
    setSheet(null);
    setOutcome(o);
    setStep(d[scenario].steps.length - 1);
  };

  // Scam call: caption lines arrive one by one, then the full-screen alert.
  useEffect(() => {
    if (scenario !== "call" || step !== 1) return;
    const ids = [700, 2700, 4700].map((ms, i) => setTimeout(() => setLine(i + 1), ms));
    ids.push(
      setTimeout(() => {
        setCount(HANG_UP_SECONDS);
        setStep(2);
      }, 6300),
    );
    return () => ids.forEach(clearTimeout);
  }, [scenario, step]);

  // Call timer while the call is up.
  useEffect(() => {
    if (scenario !== "call" || (step !== 1 && step !== 2) || outcome) return;
    const id = setInterval(() => setSecs((s) => s + 1), 1000);
    return () => clearInterval(id);
  }, [scenario, step, outcome]);

  // Countdowns: hang-up (call alert) and the transfer hold (bank warning).
  const counting = (scenario === "call" && step === 2) || (scenario === "bank" && step === 1);
  useEffect(() => {
    if (!counting || outcome) return;
    const id = setInterval(() => setCount((c) => (c > 0 ? c - 1 : 0)), 1000);
    const sms = scenario === "call" ? setTimeout(() => setSent(true), 1400) : undefined;
    return () => {
      clearInterval(id);
      clearTimeout(sms);
    };
  }, [counting, outcome, scenario]);
  useEffect(() => {
    if (scenario === "call" && step === 2 && !outcome && count === 0) finish("hung");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [scenario, step, outcome, count]);

  // Scam SMS: the app checks it and takes over the screen on its own.
  useEffect(() => {
    if (scenario !== "sms" || step !== 0) return;
    const id = setTimeout(() => setStep(1), 3200);
    return () => clearTimeout(id);
  }, [scenario, step]);

  const s = d[scenario];
  const narr = s.narr[Math.min(step, s.narr.length - 1)];
  const alerting = !outcome && ((scenario === "call" && step === 2) || (scenario === "bank" && step === 1) || (scenario === "sms" && step === 1));
  const tone = outcome ? "safe" : alerting ? "alert" : "calm";
  const score = scenario === "call" ? (step >= 2 ? SCORES[3] : SCORES[line]) : 0;

  let screen: ReactNode;
  if (scenario === "call") {
    if (outcome) screen = <CallDone outcome={outcome} onRestart={() => reset()} />;
    else if (step === 0) screen = <CallRinging onAccept={() => setStep(1)} />;
    else if (step === 1) screen = <CallTalking line={line} secs={secs} />;
    else screen = <CallAlert count={count} sent={sent} onHang={() => finish("hung")} onKeep={() => finish("kept")} />;
  } else if (scenario === "bank") {
    if (outcome) screen = <BankDone outcome={outcome} onRestart={() => reset()} />;
    else if (step === 0)
      screen = (
        <BankHome
          onBank={() => {
            setCount(HOLD_SECONDS);
            setStep(1);
          }}
        />
      );
    else screen = <BankWarn hold={count} onOutcome={finish} />;
  } else {
    if (outcome) screen = <SmsDone outcome={outcome} onRestart={() => reset()} />;
    else if (step === 0) screen = <SmsIncoming onOpen={() => setStep(1)} />;
    else screen = <SmsWarn sheet={sheet} setSheet={setSheet} onOk={() => finish("ok")} onBlocked={() => finish("blocked")} />;
  }

  return (
    <section id="demo" aria-labelledby="demo-title" className="mt-4 scroll-mt-24 px-3 sm:px-6">
      <div className="mx-auto grid max-w-[1200px] grid-cols-[minmax(0,1fr)] gap-x-16 gap-y-10 overflow-hidden rounded-[var(--radius-panel)] bg-white px-5 py-12 ring-1 ring-line sm:px-10 md:py-20 lg:grid-cols-[minmax(0,1fr)_auto] lg:grid-rows-[auto_1fr] lg:px-14">
        {/* Heading + scenario picker */}
        <div>
          <Reveal className="mb-8 max-w-2xl md:mb-12">
            <p className="text-sm font-semibold text-muted">{d.kicker}</p>
            <h2 id="demo-title" className="mt-2 text-[2rem] font-bold sm:text-5xl">
              {d.title}
            </h2>
            <p className="mt-4 text-lg text-muted">{d.sub}</p>
          </Reveal>
          <Reveal>
            <p className="mb-3 text-sm font-semibold text-muted">{d.pick}</p>
            <div role="group" aria-label={d.pick} className="grid grid-cols-3 gap-1.5 rounded-[1.4rem] bg-canvas p-1.5 ring-1 ring-line">
              {(["call", "bank", "sms"] as const).map((k) => {
                const on = k === scenario;
                const Ico = k === "call" ? IconPhone : k === "bank" ? IconBank : IconMessageSearch;
                return (
                  <button
                    key={k}
                    type="button"
                    aria-pressed={on}
                    onClick={() => reset(k)}
                    className={`relative min-h-16 rounded-2xl px-2 py-2.5 text-left transition-colors sm:px-3 ${on ? "text-white" : "text-ink hover:bg-white"}`}
                  >
                    {on && <m.span layoutId="demo-tab" data-motion className="absolute inset-0 rounded-2xl bg-ink shadow-lg" transition={{ type: "spring", stiffness: 400, damping: 34 }} />}
                    <span className="relative flex flex-col items-center gap-1 text-center sm:flex-row sm:items-center sm:gap-3 sm:text-left">
                      <span className={`grid size-9 shrink-0 place-items-center rounded-xl ${on ? "bg-white/15" : "bg-white ring-1 ring-line"}`}>
                        <Ico className="size-5" />
                      </span>
                      <span className="min-w-0">
                        <span className="block text-[0.85rem] font-bold leading-tight sm:text-base">{d.scenarios[k].name}</span>
                        <span className={`hidden text-sm leading-tight sm:block ${on ? "text-white/70" : "text-muted"}`}>{d.scenarios[k].hint}</span>
                      </span>
                    </span>
                  </button>
                );
              })}
            </div>
          </Reveal>
        </div>

        {/* The phone */}
        <Reveal i={1} className="relative mx-auto w-[20.5rem] max-w-full lg:col-start-2 lg:row-span-2 lg:row-start-1 lg:self-center">
          <p className="sr-only" aria-live="polite">
            {fmt(d.stepOf, { n: step + 1, total: s.steps.length })}: {s.steps[step]}
          </p>
          <Glow tone={tone} />
          <div className="relative rounded-[2rem] bg-[#121419] p-[7px] shadow-[0_50px_90px_-40px_rgb(29_31_36/0.7)] ring-2 ring-[#535863]">
            {/* Android volume rocker and power key */}
            <span aria-hidden="true" className="absolute -right-[5px] top-28 h-20 w-[4px] rounded-r bg-[#535863]" />
            <span aria-hidden="true" className="absolute -right-[5px] top-56 h-10 w-[4px] rounded-r bg-[#535863]" />
            <div className="relative h-[40rem] overflow-hidden rounded-t-[1.65rem] bg-canvas">
              <AnimatePresence initial={false}>
                <m.div
                  key={`${scenario}-${step}-${outcome ?? ""}`}
                  data-motion
                  className="absolute inset-0 flex flex-col"
                  initial={{ opacity: 0, scale: 0.96, filter: "blur(4px)" }}
                  animate={{ opacity: 1, scale: 1, filter: "blur(0px)" }}
                  exit={{ opacity: 0, scale: 1.03, filter: "blur(4px)" }}
                  transition={{ duration: 0.45, ease }}
                >
                  {screen}
                </m.div>
              </AnimatePresence>
            </div>
            {/* Decorative Android system navigation stays outside the interactive screen. */}
            <div aria-hidden="true" className="flex h-9 items-center justify-evenly text-white/85">
              <svg viewBox="0 0 16 16" className="size-3.5" fill="currentColor">
                <path d="M2 8 14 1v14Z" stroke="currentColor" strokeLinejoin="round" />
              </svg>
              <span className="size-3.5 rounded-full bg-current" />
              <span className="size-3 rounded-[2px] bg-current" />
            </div>
          </div>
        </Reveal>

        {/* Progress, what happens behind the scenes, extras */}
        <Reveal className="lg:col-start-1 lg:row-start-2">
          <ol className="flex gap-2" aria-label={d.pick}>
            {s.steps.map((name, i) => {
              const done = i < step || (outcome && i === step);
              const now = i === step && !outcome;
              return (
                <li key={name} className="min-w-0 flex-1" aria-current={now ? "step" : undefined}>
                  <span className="block h-1.5 overflow-hidden rounded-full bg-line">
                    <m.span
                      data-motion
                      className={`block h-full rounded-full ${now && alerting ? "bg-amber" : "bg-accent"}`}
                      initial={false}
                      animate={{ width: done || now ? "100%" : "0%" }}
                      transition={{ duration: 0.6, ease }}
                    />
                  </span>
                  <span className={`mt-2 block text-sm leading-snug ${now ? "font-bold text-ink" : done ? "text-ink" : "text-muted"}`}>{name}</span>
                </li>
              );
            })}
          </ol>

          <div className="mt-6 rounded-3xl bg-canvas p-5 ring-1 ring-line sm:p-6">
            <p className="flex items-center gap-2 text-sm font-semibold text-accent-ink">
              <span className="relative flex size-2">
                <span className="anim-ping absolute inset-0 rounded-full bg-accent" />
                <span className="relative size-2 rounded-full bg-accent" />
              </span>
              {d.behind}
            </p>
            <div aria-live="polite" className="mt-2 min-h-[5.5rem]">
              <AnimatePresence mode="wait" initial={false}>
                <m.p
                  key={`${scenario}-${step}-${outcome ?? ""}`}
                  data-motion
                  initial={{ opacity: 0, y: 8 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -6 }}
                  transition={{ duration: 0.3, ease }}
                  className="text-lg leading-relaxed"
                >
                  {narr}
                </m.p>
              </AnimatePresence>
            </div>
            {scenario === "call" && <RiskMeter score={score} />}
            {scenario === "sms" && step >= 1 && <Found />}
          </div>

          <AnimatePresence>
            {((scenario === "call" && step >= 2) || (scenario === "bank" && step >= 1)) && (
              <m.figure
                key={scenario}
                data-motion
                initial={{ opacity: 0, y: 16, scale: 0.97 }}
                animate={{ opacity: 1, y: 0, scale: 1 }}
                exit={{ opacity: 0, y: 8 }}
                transition={{ duration: 0.5, ease, delay: scenario === "call" ? 1.4 : 0.3 }}
                className="mt-4 rounded-3xl bg-white p-5 shadow-[0_20px_40px_-30px_rgb(29_31_36/0.5)] ring-1 ring-line"
              >
                <figcaption className="flex flex-wrap items-center justify-between gap-x-3 text-sm">
                  <span className="flex items-center gap-2 font-semibold">
                    <IconBubble className="size-4 text-accent" />
                    {d.family.title}
                  </span>
                  <span className="text-muted">{d.family.to}</span>
                </figcaption>
                <p className="mt-3 rounded-2xl rounded-tl-md bg-canvas px-4 py-3 text-[0.95rem] leading-relaxed">{scenario === "call" ? d.call.sms : d.bank.sms}</p>
              </m.figure>
            )}
          </AnimatePresence>

          <div className="mt-6 flex flex-wrap items-center gap-4">
            <button type="button" onClick={() => reset()} className="btn btn-ghost">
              <IconRestart className="size-5" />
              {d.restart}
            </button>
            <span className="rounded-full bg-canvas px-4 py-2 text-sm text-muted ring-1 ring-line">{d.label}</span>
          </div>
        </Reveal>
      </div>
    </section>
  );
}

/* ---------------- side panel pieces ---------------- */

function Glow({ tone }: { tone: "calm" | "alert" | "safe" }) {
  const layers = {
    calm: "rgb(47 107 255 / 0.22)",
    alert: "rgb(200 30 30 / 0.28)",
    safe: "rgb(15 122 74 / 0.24)",
  } as const;
  return (
    <div aria-hidden="true" className="pointer-events-none absolute -inset-8 -z-0">
      {(Object.keys(layers) as (keyof typeof layers)[]).map((k) => (
        <span
          key={k}
          className="absolute inset-0 rounded-full blur-2xl transition-opacity duration-700"
          style={{ background: `radial-gradient(closest-side, ${layers[k]}, transparent)`, opacity: tone === k ? 1 : 0 }}
        />
      ))}
    </div>
  );
}

function RiskMeter({ score }: { score: number }) {
  const c = useI18n().t.demo.call;
  const level = score >= 80 ? 2 : score >= 40 ? 1 : 0;
  return (
    <div className="mt-4 border-t border-line pt-4">
      <div className="flex items-baseline justify-between gap-3 text-sm">
        <span className="font-semibold">{c.meter}</span>
        <span className="flex items-baseline gap-2">
          <span className="font-semibold" style={{ color: level === 2 ? RED : level === 1 ? "#a35d00" : "#4b505b" }}>
            {c.chips[level]}
          </span>
          <span className="text-2xl font-bold tabular-nums">{score}</span>
        </span>
      </div>
      <div className="relative mt-2 h-3 rounded-full bg-line">
        <m.div
          data-motion
          className="h-full rounded-full"
          initial={false}
          animate={{ width: `${Math.max(score, 2)}%`, backgroundColor: level === 2 ? RED : level === 1 ? "#F5A524" : "#2F6BFF" }}
          transition={{ duration: 0.8, ease }}
        />
        <span aria-hidden="true" className="absolute inset-y-[-4px] left-[80%] w-0.5 rounded-full bg-ink" />
      </div>
      <p className="mt-1.5 pl-[calc(80%-4rem)] text-right text-xs text-muted sm:text-left">{c.meterMark}</p>
    </div>
  );
}

function Found() {
  const s = useI18n().t.demo.sms;
  return (
    <div className="mt-4 border-t border-line pt-4">
      <p className="text-sm font-semibold">{s.found}</p>
      <ul className="mt-3 flex flex-wrap gap-2">
        {s.reasons.map((r, i) => (
          <m.li
            key={r}
            data-motion
            initial={{ opacity: 0, scale: 0.9 }}
            animate={{ opacity: 1, scale: 1 }}
            transition={{ duration: 0.35, ease, delay: 0.2 + i * 0.12 }}
            className="rounded-full bg-amber-soft px-3 py-1.5 text-sm font-semibold text-amber-ink ring-1 ring-amber/40"
          >
            {r}
          </m.li>
        ))}
      </ul>
    </div>
  );
}

/* ---------------- phone chrome ---------------- */

const tap = "transition-transform duration-150 active:scale-[0.97]";

function StatusBar({ dark }: { dark?: boolean }) {
  return (
    <div aria-hidden="true" className={`relative z-10 flex h-9 shrink-0 items-center justify-between px-5 text-[0.75rem] font-semibold ${dark ? "text-white" : "text-ink"}`}>
      <span>14:05</span>
      <span className="absolute left-1/2 size-3.5 -translate-x-1/2 rounded-full bg-black ring-1 ring-white/15" />
      <span className="flex items-center gap-1">
        <svg viewBox="0 0 44 16" className="h-3.5 w-10" fill="currentColor">
          <path d="M0 5Q8 -1 16 5L8 15Z M18 15H31V2Z" />
          <path d="M37 1h4v2h2v12h-8V3h2Z" opacity=".4" />
          <path d="M35 6h8v9h-8Z" />
        </svg>
      </span>
    </div>
  );
}

/** Text with [risky] words marked the way the app's caption marks them. */
function Risky({ text }: { text: string }) {
  return (
    <>
      {text.split(/\[(.+?)\]/).map((part, i) =>
        i % 2 ? (
          <b key={i} className="font-bold text-[#FFD60A]">
            {part}
          </b>
        ) : (
          <span key={i}>{part}</span>
        ),
      )}
    </>
  );
}

const darkCall = "bg-[linear-gradient(180deg,#2c3242_0%,#16181d_70%)] text-white";

/* ---------------- scenario: scam call ---------------- */

function CallRinging({ onAccept }: { onAccept: () => void }) {
  const c = useI18n().t.demo.call;
  return (
    <div className={`flex flex-1 flex-col ${darkCall}`}>
      <StatusBar dark />
      <m.div
        data-motion
        initial={{ opacity: 0, y: -16 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5, ease, delay: 0.5 }}
        className="mx-3 mt-1 flex items-center gap-3 rounded-2xl bg-white/12 p-3 ring-1 ring-white/10 backdrop-blur"
      >
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img src="/icon.svg" alt="โลโก้แอปโอนทำไม?" aria-hidden="true" className="size-9 rounded-xl" />
        <span className="min-w-0">
          <span className="block text-[0.82rem] font-bold leading-tight">{c.ready}</span>
          <span className="block text-[0.75rem] leading-tight text-white/70">{c.readySub}</span>
        </span>
      </m.div>
      <div className="mt-8 flex flex-col items-center text-center">
        <p className="text-sm text-white/70">{c.incoming}</p>
        <span className="relative mt-5 grid size-24 place-items-center rounded-full bg-white/10 text-4xl font-bold">
          <span className="anim-ring absolute -inset-2 rounded-full ring-2 ring-white/20" />?
        </span>
        <p className="mt-5 text-[1.85rem] font-bold tracking-wide">{c.number}</p>
        <p className="text-white/70">{c.unknown}</p>
      </div>
      <div className="mb-12 mt-auto flex items-start justify-around px-6">
        <div aria-hidden="true" className="flex flex-col items-center gap-2 opacity-45">
          <span className="grid size-16 place-items-center rounded-full bg-[#ff3b30]">
            <IconPhone className="size-7 rotate-[135deg]" />
          </span>
          <span className="text-sm">{c.decline}</span>
        </div>
        <button type="button" onClick={onAccept} className={`${tap} flex flex-col items-center gap-2`}>
          <span className="relative grid size-16 place-items-center rounded-full bg-[#34c759]">
            <span className="anim-ping absolute inset-0 rounded-full bg-[#34c759]/60" />
            <IconPhone className="relative size-7 animate-[wiggle_1.2s_ease-in-out_infinite]" />
          </span>
          <span className="text-sm font-bold">{c.accept}</span>
        </button>
      </div>
    </div>
  );
}

function CallTalking({ line, secs }: { line: number; secs: number }) {
  const c = useI18n().t.demo.call;
  const level = line >= 3 ? 2 : line === 2 ? 1 : 0;
  const time = `${String(Math.floor(secs / 60)).padStart(2, "0")}:${String(secs % 60).padStart(2, "0")}`;
  return (
    <div className={`flex flex-1 flex-col ${darkCall}`}>
      <StatusBar dark />
      <div className="mt-6 text-center">
        <p className="text-2xl font-bold tracking-wide">{c.number}</p>
        <p className="mt-1 tabular-nums text-white/70">{time}</p>
      </div>
      <span className="mx-auto mt-6 grid size-20 place-items-center rounded-full bg-white/10 text-3xl font-bold" aria-hidden="true">
        ?
      </span>

      {/* The caption card the app floats over the call screen */}
      <div className="mx-3 mt-auto rounded-[1.6rem] bg-black/75 p-4 ring-1 ring-white/10 backdrop-blur">
        <div className="flex items-center justify-between">
          <m.span
            key={level}
            data-motion
            initial={{ scale: 0.85, opacity: 0 }}
            animate={{ scale: 1, opacity: 1 }}
            transition={{ type: "spring", stiffness: 420, damping: 22 }}
            className="inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[0.75rem] font-bold"
            style={{ background: `${CHIP[level]}26`, color: CHIP[level] }}
          >
            <span className="size-1.5 rounded-full" style={{ background: CHIP[level] }} />
            {c.chips[level]}
          </m.span>
          <span className="text-[0.7rem] font-semibold text-white/45">OnTumMai</span>
        </div>
        <div className="mt-3 grid min-h-[8.75rem] content-end gap-2">
          {line === 0 && (
            <p className="flex gap-1 text-white/50" aria-hidden="true">
              {[0, 1, 2].map((i) => (
                <span key={i} className="size-1.5 animate-pulse rounded-full bg-white/60" style={{ animationDelay: `${i * 0.2}s` }} />
              ))}
            </p>
          )}
          {c.lines.slice(0, line).map((l, i) => (
            <m.p
              key={l}
              data-motion
              initial={{ opacity: 0, y: 10 }}
              animate={{ opacity: i < line - 1 ? 0.45 : 1, y: 0 }}
              transition={{ duration: 0.4, ease }}
              className="text-[0.95rem] leading-snug"
            >
              <Risky text={l} />
            </m.p>
          ))}
        </div>
        <p className="mt-3 text-[0.68rem] text-white/45">{c.note}</p>
      </div>

      <div className="mb-10 mt-5 flex justify-center gap-7" aria-hidden="true">
        <span className="grid size-14 place-items-center rounded-full bg-white/12">
          <IconMic className="size-6" />
        </span>
        <span className="grid size-14 place-items-center rounded-full bg-white/12">
          <IconSpeaker className="size-6" />
        </span>
        <span className="grid size-14 place-items-center rounded-full bg-[#ff3b30]">
          <IconPhone className="size-6 rotate-[135deg]" />
        </span>
      </div>
    </div>
  );
}

function CallAlert({ count, sent, onHang, onKeep }: { count: number; sent: boolean; onHang: () => void; onKeep: () => void }) {
  const c = useI18n().t.demo.call;
  return (
    <div className="flex flex-1 flex-col bg-[linear-gradient(180deg,#C81E1E_0%,#7F1212_100%)] text-white">
      <StatusBar dark />
      <div className="flex flex-1 flex-col px-5 pb-7">
        <m.span
          data-motion
          initial={{ scale: 0.4, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ type: "spring", stiffness: 300, damping: 15, delay: 0.15 }}
          className="relative mx-auto mt-1 grid size-[4.5rem] place-items-center rounded-full bg-white/16"
          aria-hidden="true"
        >
          <span className="anim-ping absolute inset-0 rounded-full bg-white/25" />
          <span className="text-4xl font-bold">!</span>
        </m.span>
        <p className="mt-3 text-center text-[1.5rem] font-bold leading-tight">{c.alertTitle}</p>
        <p className="mt-2 text-center text-[0.88rem] leading-snug text-white/90">{c.alertBody}</p>
        <div className="mt-4 rounded-2xl bg-white/14 p-3 text-[0.84rem] leading-snug">
          <p className="font-bold">{c.caller}</p>
          <p className="mt-1 text-white/85">{c.heard}</p>
        </div>
        <m.p
          data-motion
          initial={{ opacity: 0, y: 6 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.4, ease, delay: 0.6 }}
          className="mt-2 flex items-start gap-2 rounded-2xl bg-white/14 p-3 text-[0.84rem] italic leading-snug"
        >
          <IconSpeaker className="mt-0.5 size-4 shrink-0 not-italic" />“{c.speak}”
        </m.p>
        <p className="mt-3 flex items-center gap-2 text-[0.84rem] font-semibold">
          {sent ? <IconCheck className="size-4" strokeWidth={2.6} /> : <span className="size-3.5 animate-spin rounded-full border-2 border-white/30 border-t-white" />}
          {sent ? c.sent : c.sending}
        </p>
        <div className="mt-auto grid gap-1 pt-3">
          <button type="button" onClick={onHang} className={`${tap} min-h-14 rounded-2xl bg-white text-lg font-bold`} style={{ color: RED }}>
            {fmt(c.hangNow, { s: count })}
          </button>
          <button type="button" onClick={onKeep} className="min-h-12 rounded-2xl text-[0.9rem] font-semibold text-white/90 underline underline-offset-4">
            {c.keep}
          </button>
        </div>
      </div>
    </div>
  );
}

function CallDone({ outcome, onRestart }: { outcome: Outcome; onRestart: () => void }) {
  const c = useI18n().t.demo.call;
  const hung = outcome === "hung";
  return (
    <ResultScreen
      tone={hung ? "safe" : "dark"}
      icon={hung ? <IconCheck className="size-10" strokeWidth={2.4} /> : <IconPhone className="size-9" />}
      title={hung ? c.hungTitle : c.keptTitle}
      body={hung ? c.hungBody : c.keptBody}
      onRestart={onRestart}
    />
  );
}

/* ---------------- scenario: bank app ---------------- */

function BankHome({ onBank }: { onBank: () => void }) {
  const b = useI18n().t.demo.bank;
  const tiles = [
    { bg: "bg-[#34c759]", icon: <IconPhone className="size-8" /> },
    { bg: "bg-[#0a84ff]", icon: <IconBubble className="size-8" /> },
    { bg: "bg-[#06c755]", icon: <IconChat className="size-8" /> },
    { bg: "bg-accent-btn", icon: <span className="text-[2rem] font-bold leading-none">฿</span> },
  ];
  return (
    <div className="flex flex-1 flex-col bg-[linear-gradient(165deg,#dde7ff_0%,#f6f7f9_50%,#fff3da_100%)]">
      <StatusBar />
      <m.div
        data-motion
        initial={{ opacity: 0, y: -14 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5, ease, delay: 0.3 }}
        className="mx-3 mt-1 flex items-center gap-3 rounded-2xl bg-white/90 p-3 shadow-[0_10px_30px_-18px_rgb(29_31_36/0.5)] ring-1 ring-line backdrop-blur"
      >
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img src="/icon.svg" alt="โลโก้แอปโอนทำไม?" aria-hidden="true" className="size-9 rounded-xl" />
        <span className="min-w-0">
          <span className="block text-[0.82rem] font-bold leading-tight">{b.notif}</span>
          <span className="block text-[0.75rem] leading-tight text-muted">{b.notifSub}</span>
        </span>
      </m.div>
      <div className="grid grid-cols-2 gap-x-5 gap-y-6 px-4 pt-10 sm:px-9">
        {b.apps.map((name, i) => {
          const bank = i === 3;
          const tile = (
            <>
              <span aria-hidden="true" className={`relative grid size-[4.75rem] place-items-center rounded-full text-white shadow-[0_10px_20px_-12px_rgb(29_31_36/0.6)] ${tiles[i].bg}`}>
                {bank && <span className="anim-ring absolute -inset-1.5 rounded-full ring-4 ring-accent/45" />}
                {tiles[i].icon}
              </span>
              <span className={`mt-2 text-sm ${bank ? "font-bold" : "text-muted"}`}>{name}</span>
            </>
          );
          return bank ? (
            <button key={name} type="button" onClick={onBank} className={`${tap} flex flex-col items-center rounded-3xl py-1`}>
              {tile}
            </button>
          ) : (
            <div key={name} aria-hidden="true" className="flex flex-col items-center py-1">
              {tile}
            </div>
          );
        })}
      </div>
      <p className="mb-12 mt-auto flex items-center justify-center gap-2 font-semibold text-accent-ink">
        <IconTap className="size-5 shrink-0 animate-bounce" />
        {b.hint}
      </p>
    </div>
  );
}

function BankWarn({ hold, onOutcome }: { hold: number; onOutcome: (o: Outcome) => void }) {
  const w = useI18n().t.demo.bank.warn;
  return (
    <div className="flex flex-1 flex-col overflow-y-auto">
      <div className="bg-amber px-5 pb-4 text-ink">
        <StatusBar />
        <m.p
          data-motion
          initial={{ scale: 0.5, opacity: 0, rotate: -12 }}
          animate={{ scale: 1, opacity: 1, rotate: 0 }}
          transition={{ type: "spring", stiffness: 320, damping: 14, delay: 0.2 }}
          className="mt-1 grid size-11 place-items-center rounded-full bg-ink text-xl font-bold text-amber"
          aria-hidden="true"
        >
          !
        </m.p>
        <p className="mt-2 text-[1.55rem] font-bold leading-tight">{w.title}</p>
        <p className="mt-2 text-[0.88rem] font-semibold leading-snug">{w.reason}</p>
      </div>
      <div className="px-5 pt-3">
        <p className="text-[0.9rem] font-bold">{w.ifTitle}</p>
        <ul className="mt-1 grid gap-1 text-[0.82rem] leading-snug text-muted">
          {w.bullets.map((b) => (
            <li key={b} className="flex gap-2">
              <span aria-hidden="true">•</span>
              {b}
            </li>
          ))}
        </ul>
      </div>
      <div className="mt-auto grid gap-2 p-4 pb-6">
        <button type="button" onClick={() => onOutcome("cancel")} className={`${tap} min-h-14 rounded-2xl bg-accent-btn px-3 text-lg font-bold leading-tight text-white shadow-[0_10px_20px_-12px_rgb(47_107_255/0.8)]`}>
          {w.cancel}
        </button>
        <div className="grid grid-cols-2 gap-2">
          <button type="button" onClick={() => onOutcome("call")} className={`${tap} min-h-12 rounded-2xl bg-white px-2 text-[0.88rem] font-bold leading-tight ring-2 ring-ink`}>
            {w.call}
          </button>
          <button type="button" onClick={() => onOutcome("hotline")} className={`${tap} min-h-12 rounded-2xl bg-white px-2 text-[0.88rem] font-bold leading-tight ring-2 ring-ink`}>
            {w.hotline}
          </button>
        </div>
        <button
          type="button"
          disabled={hold > 0}
          onClick={() => onOutcome("continue")}
          className="relative min-h-12 overflow-hidden rounded-2xl text-[0.88rem] font-semibold text-muted underline underline-offset-4 disabled:no-underline"
        >
          {hold > 0 && (
            <span
              aria-hidden="true"
              className="absolute inset-y-0 left-0 bg-line/70 transition-[width] duration-1000 ease-linear"
              style={{ width: `${(hold / HOLD_SECONDS) * 100}%` }}
            />
          )}
          <span className="relative">{hold > 0 ? fmt(w.wait, { s: hold }) : w.continue}</span>
        </button>
      </div>
    </div>
  );
}

function BankDone({ outcome, onRestart }: { outcome: Outcome; onRestart: () => void }) {
  const d = useI18n().t.demo.bank.done;
  const calling = outcome === "call" || outcome === "hotline";
  const text = d[outcome as "cancel" | "call" | "hotline" | "continue"];
  return (
    <ResultScreen
      tone={outcome === "continue" ? "light" : calling ? "light" : "safe"}
      ringing={calling}
      icon={calling ? <IconPhone className="size-9" /> : outcome === "cancel" ? <IconShieldPause className="size-10" /> : <IconCheck className="size-10" strokeWidth={2.4} />}
      title={text}
      body={calling ? d.note : undefined}
      onRestart={onRestart}
    />
  );
}

/* ---------------- scenario: scam SMS ---------------- */

function SmsIncoming({ onOpen }: { onOpen: () => void }) {
  const s = useI18n().t.demo.sms;
  const [before, link] = s.text.split(/(ps\.in\.th\/\S+)/);
  return (
    <div className="flex flex-1 flex-col bg-[linear-gradient(170deg,#24345e_0%,#3a3363_55%,#16181d_100%)] text-white">
      <StatusBar dark />
      <div className="mt-6 text-center">
        <p className="text-[3.6rem] font-bold leading-none tracking-tight">14:05</p>
      </div>
      <m.button
        type="button"
        onClick={onOpen}
        data-motion
        initial={{ opacity: 0, y: -24, scale: 0.96 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ type: "spring", stiffness: 260, damping: 22, delay: 0.4 }}
        className="mx-3 mt-8 rounded-[1.3rem] bg-white/90 p-3.5 text-left text-ink shadow-xl backdrop-blur"
      >
        <span className="flex items-center gap-2 text-[0.72rem] text-muted">
          <span className="grid size-5 place-items-center rounded-md bg-[#0a84ff] text-white">
            <IconBubble className="size-3.5" />
          </span>
          {s.app}
          <span className="ml-auto">{s.now}</span>
        </span>
        <span className="mt-1.5 block text-[0.88rem] font-bold">{s.sender}</span>
        <span className="block text-[0.84rem] leading-snug">
          {before}
          <span className="text-[#0a84ff] underline">{link}</span>
        </span>
      </m.button>
      <m.div
        data-motion
        initial={{ opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.4, ease, delay: 1.2 }}
        className="relative mx-3 mt-3 overflow-hidden rounded-2xl bg-white/12 px-3.5 py-3 ring-1 ring-white/10"
      >
        <span className="relative flex items-center gap-2.5 text-[0.82rem] font-semibold">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/icon.svg" alt="โลโก้แอปโอนทำไม?" aria-hidden="true" className="size-7 rounded-lg" />
          {s.checking}
        </span>
        <span aria-hidden="true" className="anim-scan absolute inset-y-0 -left-1/3 w-1/3 bg-gradient-to-r from-transparent via-white/25 to-transparent" />
      </m.div>
    </div>
  );
}

function SmsWarn({
  sheet,
  setSheet,
  onOk,
  onBlocked,
}: {
  sheet: "why" | "confirm" | null;
  setSheet: (s: "why" | "confirm" | null) => void;
  onOk: () => void;
  onBlocked: () => void;
}) {
  const s = useI18n().t.demo.sms;
  return (
    <div className="relative flex flex-1 flex-col bg-[linear-gradient(180deg,#C81E1E_0%,#7F1212_100%)] text-white">
      <StatusBar dark />
      <div className="flex flex-1 flex-col px-5 pb-7">
        <m.span
          data-motion
          initial={{ scale: 0.4, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ type: "spring", stiffness: 300, damping: 15, delay: 0.15 }}
          className="relative grid size-14 place-items-center rounded-full bg-white/16"
          aria-hidden="true"
        >
          <span className="anim-ping absolute inset-0 rounded-full bg-white/25" />
          <span className="text-3xl font-bold">!</span>
        </m.span>
        <p className="mt-3 text-[1.6rem] font-bold leading-tight">{s.title}</p>
        <p className="mt-1 text-[0.88rem] leading-snug text-white/90">{s.from}</p>
        <p className="mt-1 text-[0.8rem] text-white/70">{s.hidden}</p>
        <div className="mt-3 rounded-2xl bg-white/14 p-3">
          <p className="text-[0.86rem] font-bold">{s.adviceTitle}</p>
          <ul className="mt-1 grid gap-1 text-[0.8rem] leading-snug text-white/90">
            {s.advice.map((a) => (
              <li key={a} className="flex gap-2">
                <span aria-hidden="true">•</span>
                {a}
              </li>
            ))}
          </ul>
        </div>
        <div className="mt-auto grid gap-2 pt-3">
          <button type="button" onClick={onOk} className={`${tap} min-h-14 rounded-2xl bg-white text-[1.05rem] font-bold`} style={{ color: RED }}>
            {s.ok}
          </button>
          <button type="button" onClick={() => setSheet("confirm")} className={`${tap} flex min-h-12 items-center justify-center gap-2 rounded-2xl text-[0.92rem] font-bold ring-2 ring-white/60`}>
            <IconBlock className="size-4" />
            {s.block}
          </button>
          <button type="button" onClick={() => setSheet("why")} className="min-h-11 text-[0.86rem] font-semibold text-white/90 underline underline-offset-4">
            {s.why}
          </button>
        </div>
      </div>

      <AnimatePresence>
        {sheet && (
          <m.div
            key="scrim"
            data-motion
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            className="absolute inset-0 z-10 bg-black/45"
            onClick={() => setSheet(null)}
          />
        )}
        {sheet === "why" && (
          <m.div
            key="why"
            data-motion
            role="dialog"
            aria-label={s.whyTitle}
            initial={{ y: "100%" }}
            animate={{ y: 0 }}
            exit={{ y: "100%" }}
            transition={{ duration: 0.4, ease }}
            className="absolute inset-x-0 bottom-0 z-20 rounded-t-[1.8rem] bg-white p-5 pb-8 text-ink"
          >
            <span aria-hidden="true" className="mx-auto mb-4 block h-1 w-10 rounded-full bg-line" />
            <p className="text-lg font-bold">{s.whyTitle}</p>
            <ul className="mt-3 grid gap-2">
              {s.reasons.map((r) => (
                <li key={r} className="flex items-start gap-2.5 rounded-2xl bg-amber-soft px-3 py-2.5 text-[0.88rem] font-semibold text-amber-ink">
                  <span aria-hidden="true" className="mt-1.5 size-2 shrink-0 rounded-full bg-amber" />
                  {r}
                </li>
              ))}
            </ul>
            <button type="button" onClick={() => setSheet(null)} className="btn btn-ghost mt-4 w-full">
              {s.close}
            </button>
          </m.div>
        )}
        {sheet === "confirm" && (
          <m.div
            key="confirm"
            data-motion
            role="alertdialog"
            aria-label={s.confirmTitle}
            initial={{ opacity: 0, scale: 0.92 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.95 }}
            transition={{ duration: 0.25, ease }}
            className="absolute inset-x-4 top-1/2 z-20 -translate-y-1/2 rounded-[1.6rem] bg-white p-5 text-ink shadow-2xl"
          >
            <p className="text-lg font-bold">{s.confirmTitle}</p>
            <p className="mt-2 text-[0.86rem] leading-relaxed text-muted">{s.confirmBody}</p>
            <div className="mt-4 flex justify-end gap-2">
              <button type="button" onClick={() => setSheet(null)} className="min-h-12 rounded-xl px-4 font-semibold text-accent-ink">
                {s.cancel}
              </button>
              <button type="button" onClick={onBlocked} className="min-h-12 rounded-xl px-4 font-bold" style={{ color: RED }}>
                {s.confirm}
              </button>
            </div>
          </m.div>
        )}
      </AnimatePresence>
    </div>
  );
}

function SmsDone({ outcome, onRestart }: { outcome: Outcome; onRestart: () => void }) {
  const s = useI18n().t.demo.sms;
  const blocked = outcome === "blocked";
  return (
    <ResultScreen
      tone="safe"
      icon={blocked ? <IconBlock className="size-10" /> : <IconCheck className="size-10" strokeWidth={2.4} />}
      title={blocked ? s.blockedTitle : s.okTitle}
      body={blocked ? s.blockedBody : s.okBody}
      onRestart={onRestart}
    />
  );
}

/* ---------------- shared result screen ---------------- */

function ResultScreen({
  tone,
  icon,
  title,
  body,
  ringing,
  onRestart,
}: {
  tone: "safe" | "dark" | "light";
  icon: ReactNode;
  title: string;
  body?: string;
  ringing?: boolean;
  onRestart: () => void;
}) {
  const restart = useI18n().t.demo.restart;
  const bg =
    tone === "safe"
      ? "bg-[linear-gradient(180deg,#0F7A4A_0%,#0A4A30_100%)] text-white"
      : tone === "dark"
        ? `${darkCall}`
        : "bg-canvas text-ink";
  const light = tone === "light";
  return (
    <div className={`flex flex-1 flex-col ${bg}`}>
      <StatusBar dark={!light} />
      <div className="flex flex-1 flex-col items-center justify-center gap-4 px-6 pb-10 text-center">
        <m.span
          data-motion
          initial={{ scale: 0.4, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ type: "spring", stiffness: 260, damping: 14, delay: 0.15 }}
          className={`relative grid size-24 place-items-center rounded-full ${light ? (ringing ? "bg-accent-btn text-white" : "bg-accent-soft text-accent-ink") : "bg-white/16"}`}
        >
          {(ringing || !light) && <span className={`anim-ping absolute inset-0 rounded-full ${light ? "bg-accent/40" : "bg-white/20"}`} />}
          <span className="relative">{icon}</span>
        </m.span>
        <m.p
          data-motion
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.45, ease, delay: 0.3 }}
          className="text-[1.45rem] font-bold leading-snug"
        >
          {title}
        </m.p>
        {body && (
          <m.p
            data-motion
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.45, ease, delay: 0.4 }}
            className={`text-[0.92rem] leading-relaxed ${light ? "text-muted" : "text-white/85"}`}
          >
            {body}
          </m.p>
        )}
        <button
          type="button"
          onClick={onRestart}
          className={`btn mt-2 ${light ? "btn-ghost" : "bg-white/15 text-white ring-1 ring-white/30 hover:bg-white/25"}`}
        >
          <IconRestart className="size-5" />
          {restart}
        </button>
      </div>
    </div>
  );
}

/* ---------------- small icons used only in the phone ---------------- */

function Svg({ children, ...p }: SVGProps<SVGSVGElement>) {
  return (
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" {...p}>
      {children}
    </svg>
  );
}
const IconTap = (p: SVGProps<SVGSVGElement>) => (
  <Svg {...p}>
    <path d="M5 8a5 5 0 0 1 10 0" />
    <path d="M8.5 15V8a1.5 1.5 0 0 1 3 0v4l5.8 1.3a3 3 0 0 1 2.3 3.4L19 21H9l-5-6a1.6 1.6 0 0 1 2.3-2.2Z" />
  </Svg>
);
const IconBank = (p: SVGProps<SVGSVGElement>) => (
  <Svg {...p}>
    <path d="M3 10 12 4l9 6M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18" />
  </Svg>
);
const IconBubble = (p: SVGProps<SVGSVGElement>) => (
  <Svg {...p}>
    <path d="M20 12a8 8 0 0 1-11.6 7.1L4 20l1-4.1A8 8 0 1 1 20 12Z" />
  </Svg>
);
const IconChat = (p: SVGProps<SVGSVGElement>) => (
  <Svg {...p}>
    <path d="M12 4c4.97 0 9 3.13 9 7s-4.03 7-9 7c-.7 0-1.37-.06-2-.18L6 20v-3.3C4.16 15.4 3 13.32 3 11c0-3.87 4.03-7 9-7Z" />
  </Svg>
);
const IconMic = (p: SVGProps<SVGSVGElement>) => (
  <Svg {...p}>
    <rect x="9" y="3" width="6" height="11" rx="3" />
    <path d="M5 11a7 7 0 0 0 14 0M12 18v3" />
  </Svg>
);
const IconSpeaker = (p: SVGProps<SVGSVGElement>) => (
  <Svg {...p}>
    <path d="M4 10v4h4l5 4V6L8 10H4ZM16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12" />
  </Svg>
);
const IconBlock = (p: SVGProps<SVGSVGElement>) => (
  <Svg {...p}>
    <circle cx="12" cy="12" r="8.5" />
    <path d="m6 6 12 12" />
  </Svg>
);
