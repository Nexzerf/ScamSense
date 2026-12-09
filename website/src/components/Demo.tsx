"use client";

import { AnimatePresence, m } from "framer-motion";
import { useEffect, useState, type ReactNode } from "react";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconCheck, IconPhone, IconRestart, IconShieldPause } from "./Icons";

type Outcome = "cancel" | "call" | "hotline" | "continue";
/** Same hold as the app's TransferGuardPolicy.holdSeconds(dangerous = true). */
const HOLD_SECONDS = 10;
const ease = [0.22, 1, 0.36, 1] as const;

export function Demo() {
  const { t } = useI18n();
  const d = t.demo;
  const [step, setStep] = useState(0);
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [hold, setHold] = useState(HOLD_SECONDS);

  // Like the app: "I've checked, continue" unlocks only after a countdown.
  useEffect(() => {
    if (step !== 2 || outcome) return;
    setHold(HOLD_SECONDS);
    const id = setInterval(() => setHold((s) => (s > 0 ? s - 1 : 0)), 1000);
    return () => clearInterval(id);
  }, [step, outcome]);

  const restart = () => {
    setStep(0);
    setOutcome(null);
  };
  const finish = (o: Outcome) => {
    setOutcome(o);
    setStep(3);
  };

  const screenKey = outcome ? `done-${outcome}` : `s${step}`;
  let screen: ReactNode;
  if (outcome) screen = <DoneScreen outcome={outcome} onRestart={restart} />;
  else if (step === 0) screen = <CallScreen onHangUp={() => setStep(1)} />;
  else if (step === 1) screen = <AppsScreen onBank={() => setStep(2)} />;
  else screen = <WarnScreen hold={hold} onOutcome={finish} />;

  return (
    <section id="demo" aria-labelledby="demo-title" className="px-3 sm:px-6">
      <div className="mx-auto grid max-w-[1200px] grid-cols-[minmax(0,1fr)] items-center gap-10 rounded-[var(--radius-panel)] bg-white px-5 py-16 ring-1 ring-line sm:px-10 md:py-20 lg:grid-cols-[1fr_auto] lg:gap-16 lg:px-14">
        <div>
          <SectionHead id="demo-title" kicker={d.kicker} title={d.title} sub={d.sub} />
          <Reveal>
            <ol className="relative grid gap-2">
              {d.stepNames.map((name, i) => {
                const state = i < step || (i === 3 && outcome) ? "done" : i === step ? "now" : "next";
                return (
                  <li key={name} className="relative flex items-center gap-4" aria-current={state === "now" ? "step" : undefined}>
                    <span className="relative grid size-10 shrink-0 place-items-center">
                      {state === "now" && (
                        <m.span layoutId="demo-step" data-motion className="absolute inset-0 rounded-full bg-ink" transition={{ duration: 0.45, ease }} />
                      )}
                      <span
                        className={`relative grid size-10 place-items-center rounded-full text-base font-bold transition-colors duration-300 ${
                          state === "now" ? "text-white" : state === "done" ? "bg-accent-soft text-accent-ink" : "bg-canvas text-muted ring-1 ring-line"
                        }`}
                      >
                        {state === "done" ? <IconCheck className="size-5" strokeWidth={2.4} /> : i + 1}
                      </span>
                    </span>
                    <span className={`text-lg transition-colors duration-300 ${state === "now" ? "font-bold text-ink" : "text-muted"}`}>{name}</span>
                  </li>
                );
              })}
            </ol>

            {/* What the family receives, the moment the warning appears. */}
            <AnimatePresence>
              {step >= 2 && (
                <m.figure
                  data-motion
                  initial={{ opacity: 0, y: 16, scale: 0.97 }}
                  animate={{ opacity: 1, y: 0, scale: 1 }}
                  exit={{ opacity: 0, y: 8 }}
                  transition={{ duration: 0.5, ease, delay: 0.25 }}
                  className="mt-8 max-w-md rounded-3xl bg-canvas p-5 ring-1 ring-line"
                >
                  <figcaption className="flex flex-wrap items-center justify-between gap-x-3 text-sm">
                    <span className="font-semibold">{d.sms.title}</span>
                    <span className="text-muted">{d.sms.from}</span>
                  </figcaption>
                  <p className="mt-3 rounded-2xl rounded-tl-md bg-white px-4 py-3 text-[0.95rem] leading-relaxed shadow-sm ring-1 ring-line">{d.sms.text}</p>
                </m.figure>
              )}
            </AnimatePresence>

            <div className="mt-8 flex flex-wrap items-center gap-4">
              <button type="button" onClick={restart} className="btn btn-ghost">
                <IconRestart className="size-5" />
                {d.restart}
              </button>
              <span className="rounded-full bg-canvas px-4 py-2 text-sm text-muted ring-1 ring-line">{d.label}</span>
            </div>
          </Reveal>
        </div>

        <Reveal i={1} className="mx-auto w-[20.5rem] max-w-full">
          <p className="sr-only" aria-live="polite">
            {fmt(d.stepOf, { n: step + 1 })}: {d.stepNames[step]}
          </p>
          <div className="relative w-full rounded-[3rem] bg-ink p-3 shadow-[0_40px_80px_-40px_rgb(29_31_36/0.6)]">
            <div className="relative h-[40rem] overflow-hidden rounded-[2.4rem] bg-canvas">
              <AnimatePresence initial={false}>
                <m.div
                  key={screenKey}
                  data-motion
                  className="absolute inset-0 flex flex-col bg-canvas"
                  initial={{ opacity: 0, x: 48 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -48 }}
                  transition={{ duration: 0.42, ease }}
                >
                  {screen}
                </m.div>
              </AnimatePresence>
            </div>
          </div>
        </Reveal>
      </div>
    </section>
  );
}

/* ---------------- screens ---------------- */

const tap = "transition-transform duration-150 active:scale-[0.97]";

function StatusBar({ dark }: { dark?: boolean }) {
  return (
    <div className={`flex items-center justify-between px-7 pb-1 pt-3 text-xs font-semibold ${dark ? "text-white" : ""}`} aria-hidden="true">
      <span>14:05</span>
      <span className={`h-5 w-20 rounded-full ${dark ? "bg-black" : "bg-ink"}`} />
      <span>5G</span>
    </div>
  );
}

function CallScreen({ onHangUp }: { onHangUp: () => void }) {
  const c = useI18n().t.demo.call;
  return (
    <div className="flex flex-1 flex-col bg-ink text-white">
      <StatusBar dark />
      <div className="flex flex-1 flex-col items-center px-6 pt-8 text-center">
        <p className="text-sm text-white/80">{c.incoming}</p>
        <p className="mt-2 text-3xl font-bold tracking-wide">{c.number}</p>
        <p className="mt-1 text-white/80">{c.unknown}</p>

        <m.div
          data-motion
          initial={{ opacity: 0, y: 20 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.5, ease, delay: 0.5 }}
          className="mt-8 w-full rounded-3xl bg-amber p-4 text-left text-ink"
        >
          <p className="flex items-center gap-2 text-sm font-bold">
            <span className="relative flex size-2.5">
              <span className="anim-ping absolute inset-0 rounded-full bg-ink" />
              <span className="relative size-2.5 rounded-full bg-ink" />
            </span>
            {c.listening}
          </p>
          <p className="mt-2 font-semibold leading-snug">{c.heard}</p>
          <p className="mt-3 inline-block rounded-full bg-white/80 px-3 py-1 text-sm font-bold">{c.verdict}</p>
        </m.div>

        <button type="button" onClick={onHangUp} className={`${tap} mb-10 mt-auto flex min-h-16 w-full items-center justify-center gap-3 rounded-full bg-white text-xl font-bold text-ink`}>
          <IconPhone className="size-6 rotate-[135deg]" />
          {c.hangup}
        </button>
      </div>
    </div>
  );
}

function AppsScreen({ onBank }: { onBank: () => void }) {
  const p = useI18n().t.demo.phone;
  const glyphs = ["☏", "✉", "L", "฿"];
  return (
    <div className="flex flex-1 flex-col">
      <StatusBar />
      <div className="grid grid-cols-2 gap-5 px-8 pt-14">
        {p.apps.map((name, i) => {
          const bank = i === 3;
          const tile = (
            <>
              <span
                className={`relative grid size-20 place-items-center rounded-[1.4rem] text-3xl font-bold ${
                  bank ? "bg-accent-btn text-white" : "bg-white text-muted ring-1 ring-line"
                }`}
              >
                {bank && <span className="anim-ring absolute -inset-1.5 rounded-[1.7rem] ring-4 ring-accent/40" />}
                {glyphs[i]}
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
      <p className="mb-10 mt-auto text-center font-semibold text-accent-ink">{p.hint}</p>
    </div>
  );
}

function WarnScreen({ hold, onOutcome }: { hold: number; onOutcome: (o: Outcome) => void }) {
  const w = useI18n().t.demo.warn;
  return (
    <div className="flex flex-1 flex-col overflow-y-auto">
      <div className="bg-amber px-5 pb-4 text-ink">
        <StatusBar />
        <m.p
          data-motion
          initial={{ scale: 0.6, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ type: "spring", stiffness: 320, damping: 18, delay: 0.2 }}
          className="mt-2 grid size-11 place-items-center rounded-full bg-ink text-xl font-bold text-amber"
          aria-hidden="true"
        >
          !
        </m.p>
        <p className="mt-2 text-[1.6rem] font-bold leading-tight">{w.title}</p>
        <p className="mt-2 text-[0.92rem] font-semibold leading-snug">{w.reason}</p>
      </div>
      <div className="px-5 pt-3">
        <p className="text-[0.92rem] font-bold">{w.ifTitle}</p>
        <ul className="mt-1 grid gap-1 text-[0.85rem] leading-snug text-muted">
          {w.bullets.map((b) => (
            <li key={b} className="flex gap-2">
              <span aria-hidden="true">•</span>
              {b}
            </li>
          ))}
        </ul>
      </div>
      <div className="mt-auto grid gap-2 p-4">
        <button type="button" onClick={() => onOutcome("cancel")} className={`${tap} min-h-14 rounded-2xl bg-accent-btn px-3 text-lg font-bold leading-tight text-white`}>
          {w.cancel}
        </button>
        <div className="grid grid-cols-2 gap-2">
          <button type="button" onClick={() => onOutcome("call")} className={`${tap} min-h-12 rounded-2xl bg-white px-2 text-[0.9rem] font-bold leading-tight ring-2 ring-ink`}>
            {w.call}
          </button>
          <button type="button" onClick={() => onOutcome("hotline")} className={`${tap} min-h-12 rounded-2xl bg-white px-2 text-[0.9rem] font-bold leading-tight ring-2 ring-ink`}>
            {w.hotline}
          </button>
        </div>
        <button
          type="button"
          disabled={hold > 0}
          onClick={() => onOutcome("continue")}
          className="relative min-h-12 overflow-hidden rounded-2xl text-[0.9rem] font-semibold text-muted underline underline-offset-4 disabled:no-underline"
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

function DoneScreen({ outcome, onRestart }: { outcome: Outcome; onRestart: () => void }) {
  const d = useI18n().t.demo;
  const calling = outcome === "call" || outcome === "hotline";
  return (
    <div className="flex flex-1 flex-col">
      <StatusBar />
      <div className="flex flex-1 flex-col items-center justify-center gap-5 p-6 text-center">
        <m.span
          data-motion
          initial={{ scale: 0.5, opacity: 0 }}
          animate={{ scale: 1, opacity: 1 }}
          transition={{ type: "spring", stiffness: 260, damping: 16, delay: 0.15 }}
          className={`relative grid size-20 place-items-center rounded-full ${calling ? "bg-accent-btn text-white" : "bg-accent-soft text-accent-ink"}`}
        >
          {calling && <span className="anim-ping absolute inset-0 rounded-full bg-accent/40" />}
          {calling ? <IconPhone className="relative size-9" /> : outcome === "cancel" ? <IconShieldPause className="size-10" /> : <IconCheck className="size-10" strokeWidth={2.4} />}
        </m.span>
        <p className="text-2xl font-bold leading-snug">{d.done[outcome]}</p>
        <p className="text-sm text-muted">{d.done.note}</p>
        <button type="button" onClick={onRestart} className="btn btn-ghost mt-2">
          <IconRestart className="size-5" />
          {d.restart}
        </button>
      </div>
    </div>
  );
}
