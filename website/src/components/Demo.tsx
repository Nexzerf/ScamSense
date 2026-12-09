"use client";

import { AnimatePresence, m } from "framer-motion";
import { useEffect, useState, type ReactNode } from "react";
import { fmt, useI18n } from "@/i18n/I18nProvider";
import { Reveal, SectionHead } from "./Reveal";
import { IconCheck, IconPhone, IconRestart, IconShieldPause } from "./Icons";

type Outcome = "cancel" | "call" | "continue";
const WAIT_SECONDS = 5;
const SAFE_CHOICE = 3; // "family / paying a bill": no countdown before Continue

export function Demo() {
  const { t } = useI18n();
  const d = t.demo;
  const [step, setStep] = useState(0);
  const [choice, setChoice] = useState<number | null>(null);
  const [outcome, setOutcome] = useState<Outcome | null>(null);
  const [wait, setWait] = useState(0);

  const risky = choice !== null && choice !== SAFE_CHOICE;

  // Like the app: "Continue" unlocks only after a short countdown on risky answers.
  useEffect(() => {
    if (step !== 3 || !risky || outcome) return;
    setWait(WAIT_SECONDS);
    const id = setInterval(() => setWait((s) => (s > 0 ? s - 1 : 0)), 1000);
    return () => clearInterval(id);
  }, [step, risky, outcome]);

  const restart = () => {
    setStep(0);
    setChoice(null);
    setOutcome(null);
  };

  const screenKey = outcome ? `done-${outcome}` : `s${step}`;
  let screen: ReactNode;
  if (outcome) screen = <DoneScreen outcome={outcome} onRestart={restart} />;
  else if (step === 0) screen = <HomeScreen onTransfer={() => setStep(1)} />;
  else if (step === 1) screen = <TransferScreen onNext={() => setStep(2)} />;
  else if (step === 2)
    screen = (
      <AskScreen
        onPick={(i) => {
          setChoice(i);
          setStep(3);
        }}
      />
    );
  else screen = <ResultScreen choice={choice ?? 0} wait={risky ? wait : 0} onOutcome={setOutcome} />;

  return (
    <section id="demo" aria-labelledby="demo-title" className="px-3 sm:px-6">
      <div className="mx-auto grid max-w-[1200px] items-center gap-10 rounded-[var(--radius-panel)] bg-white px-5 py-16 ring-1 ring-line sm:px-10 md:py-20 lg:grid-cols-[1fr_auto] lg:gap-16 lg:px-14">
        <div>
          <SectionHead id="demo-title" kicker={d.kicker} title={d.title} sub={d.sub} />
          <Reveal>
            <ol className="grid gap-2">
              {d.stepNames.map((name, i) => {
                const state = i < step || (i === 3 && outcome) ? "done" : i === step ? "now" : "next";
                return (
                  <li key={name} className="flex items-center gap-4" aria-current={state === "now" ? "step" : undefined}>
                    <span
                      className={`grid size-10 shrink-0 place-items-center rounded-full text-base font-bold transition-colors ${
                        state === "now" ? "bg-ink text-white" : state === "done" ? "bg-accent-soft text-accent-ink" : "bg-canvas text-muted ring-1 ring-line"
                      }`}
                    >
                      {state === "done" ? <IconCheck className="size-5" strokeWidth={2.4} /> : i + 1}
                    </span>
                    <span className={`text-lg ${state === "now" ? "font-bold" : "text-muted"}`}>{name}</span>
                  </li>
                );
              })}
            </ol>
            <div className="mt-8 flex flex-wrap items-center gap-4">
              <button type="button" onClick={restart} className="btn btn-ghost">
                <IconRestart className="size-5" />
                {d.restart}
              </button>
              <span className="rounded-full bg-canvas px-4 py-2 text-sm text-muted ring-1 ring-line">{d.label}</span>
            </div>
          </Reveal>
        </div>

        <Reveal i={1} className="mx-auto w-full max-w-[20.5rem]">
          <p className="sr-only" aria-live="polite">
            {fmt(d.stepOf, { n: Math.min(step + 1, 4) })}: {d.stepNames[Math.min(step, 3)]}
          </p>
          <div className="relative w-full rounded-[3rem] bg-ink p-3 shadow-[0_30px_60px_-30px_rgb(29_31_36/0.55)]">
            <div className="relative flex h-[38rem] flex-col sm:h-[40rem] overflow-hidden rounded-[2.4rem] bg-canvas">
              <div className="flex items-center justify-between px-7 pb-1 pt-3 text-xs font-semibold" aria-hidden="true">
                <span>9:41</span>
                <span className="h-5 w-20 rounded-full bg-ink" />
                <span>5G</span>
              </div>
              <AnimatePresence mode="wait" initial={false}>
                <m.div
                  key={screenKey}
                  data-motion
                  className="flex flex-1 flex-col"
                  initial={{ opacity: 0, x: 24 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -24 }}
                  transition={{ duration: 0.22, ease: "easeOut" }}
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

const tap = "transition-transform active:scale-[0.98]";

function HomeScreen({ onTransfer }: { onTransfer: () => void }) {
  const h = useI18n().t.demo.home;
  return (
    <div className="flex flex-1 flex-col gap-4 p-5">
      <p className="text-2xl font-bold leading-snug">{h.hello}</p>
      <p className="flex items-center gap-2 rounded-2xl bg-accent-soft px-4 py-3 font-semibold text-accent-ink">
        <IconShieldPause className="size-6 shrink-0" />
        {h.status}
      </p>
      <div className="rounded-2xl bg-white p-4 ring-1 ring-line">
        <p className="text-sm text-muted">{h.recentCall}</p>
        <p className="font-semibold">{h.recentCallFrom}</p>
      </div>
      <div className="mt-auto grid gap-3">
        <button type="button" onClick={onTransfer} className={`${tap} relative min-h-16 rounded-2xl bg-accent-btn text-xl font-bold text-white ring-4 ring-accent/25`}>
          {h.transfer}
        </button>
        <div aria-hidden="true" className="grid min-h-16 place-items-center rounded-2xl bg-white text-xl font-bold text-muted ring-1 ring-line">
          {h.check}
        </div>
      </div>
    </div>
  );
}

function TransferScreen({ onNext }: { onNext: () => void }) {
  const tr = useI18n().t.demo.transfer;
  const Row = ({ label, value, big }: { label: string; value: string; big?: boolean }) => (
    <div className="rounded-2xl bg-white px-4 py-3 ring-1 ring-line">
      <p className="text-sm text-muted">{label}</p>
      <p className={big ? "text-3xl font-bold" : "font-semibold"}>{value}</p>
    </div>
  );
  return (
    <div className="flex flex-1 flex-col gap-3 p-5">
      <p className="text-2xl font-bold">{tr.title}</p>
      <Row label={tr.to} value={tr.toName} />
      <Row label={tr.amount} value={tr.amountValue} big />
      <Row label={tr.note} value={tr.noteValue} />
      <button type="button" onClick={onNext} className={`${tap} mt-auto min-h-16 rounded-2xl bg-accent-btn text-xl font-bold text-white ring-4 ring-accent/25`}>
        {tr.next}
      </button>
    </div>
  );
}

function AskScreen({ onPick }: { onPick: (i: number) => void }) {
  const a = useI18n().t.demo.ask;
  return (
    <div className="flex flex-1 flex-col">
      <div className="bg-amber px-5 pb-5 pt-4 text-ink">
        <p className="inline-flex items-center gap-2 rounded-full bg-white/70 px-3 py-1 text-sm font-bold">
          <span className="grid size-5 place-items-center rounded-full bg-ink text-xs text-amber">!</span>
          {a.badge}
        </p>
        <p className="mt-3 text-[1.6rem] font-bold leading-tight">{a.title}</p>
        <p className="mt-1">{a.sub}</p>
      </div>
      <div className="grid gap-2.5 p-4">
        {a.options.map((o, i) => (
          <button key={o} type="button" onClick={() => onPick(i)} className={`${tap} min-h-14 rounded-2xl bg-white px-4 py-3 text-left text-[1.05rem] font-semibold ring-1 ring-line hover:ring-2 hover:ring-ink`}>
            {o}
          </button>
        ))}
      </div>
    </div>
  );
}

function ResultScreen({ choice, wait, onOutcome }: { choice: number; wait: number; onOutcome: (o: Outcome) => void }) {
  const d = useI18n().t.demo;
  const r = d.results[choice];
  const risky = choice !== SAFE_CHOICE;
  return (
    <div className="flex flex-1 flex-col p-5">
      <span className={`self-start rounded-full px-3 py-1 text-sm font-bold ${risky ? "bg-amber text-ink" : "bg-accent-soft text-accent-ink"}`}>{r.level}</span>
      <p className="mt-3 text-2xl font-bold leading-snug">{r.title}</p>
      <p className="mt-2 text-muted">{r.body}</p>
      <div className="mt-auto grid gap-2.5">
        <button type="button" onClick={() => onOutcome("cancel")} className={`${tap} min-h-16 rounded-2xl bg-accent-btn text-xl font-bold text-white`}>
          {d.actions.cancel}
        </button>
        <button type="button" onClick={() => onOutcome("call")} className={`${tap} flex min-h-14 items-center justify-center gap-2 rounded-2xl bg-white text-lg font-bold ring-2 ring-ink`}>
          <IconPhone className="size-5" />
          {d.actions.call}
        </button>
        <button
          type="button"
          disabled={wait > 0}
          onClick={() => onOutcome("continue")}
          className="min-h-12 rounded-2xl font-semibold text-muted underline underline-offset-4 disabled:no-underline disabled:opacity-70"
        >
          {wait > 0 ? fmt(d.actions.wait, { s: wait }) : d.actions.continue}
        </button>
      </div>
    </div>
  );
}

function DoneScreen({ outcome, onRestart }: { outcome: Outcome; onRestart: () => void }) {
  const d = useI18n().t.demo;
  return (
    <div className="flex flex-1 flex-col items-center justify-center gap-5 p-6 text-center">
      <span className={`grid size-20 place-items-center rounded-full ${outcome === "call" ? "bg-accent-btn text-white" : "bg-accent-soft text-accent-ink"}`}>
        {outcome === "call" ? <IconPhone className="size-9" /> : <IconCheck className="size-10" strokeWidth={2.4} />}
      </span>
      <p className="text-2xl font-bold leading-snug">{d.done[outcome]}</p>
      <p className="text-sm text-muted">{d.done.note}</p>
      <button type="button" onClick={onRestart} className="btn btn-ghost mt-2">
        <IconRestart className="size-5" />
        {d.restart}
      </button>
    </div>
  );
}
