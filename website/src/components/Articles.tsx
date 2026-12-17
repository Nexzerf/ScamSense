"use client";

import { Fragment, type CSSProperties, type ReactNode } from "react";
import { ARTICLES, pageTitle, type Article, type Block } from "@/data/articles";
import { DEVELOPERS } from "@/data/team";
import { fmt, useI18n, type Lang } from "@/i18n/I18nProvider";
import { Footer } from "./Footer";
import { IconArrow } from "./Icons";
import { Navbar } from "./Navbar";
import { PageMeta } from "./PageMeta";

/** "11 ธันวาคม 2569" / "11 December 2026", read as a calendar date (no time zone shift). */
const dateLabel = (iso: string, lang: Lang) =>
  new Intl.DateTimeFormat(lang === "th" ? "th-TH" : "en-GB", { day: "numeric", month: "long", year: "numeric", timeZone: "UTC" }).format(
    new Date(`${iso}T00:00:00Z`),
  );

const delay = (ms: number) => ({ "--d": `${ms}ms` }) as CSSProperties;

/** Inline markup used in the article data: **bold**, `code` and [text](href). */
function Rich({ text }: { text: string }) {
  const parts = text.split(/(\*\*[^*]+\*\*|`[^`]+`|\[[^\]]+\]\([^)]+\))/g);
  return (
    <>
      {parts.map((p, i) => {
        if (p.startsWith("**") && p.endsWith("**")) return <strong key={i} className="font-bold">{p.slice(2, -2)}</strong>;
        if (p.startsWith("`") && p.endsWith("`"))
          return (
            <strong key={i} className="whitespace-nowrap rounded-md bg-accent-soft px-1.5 font-bold text-ink">
              {p.slice(1, -1)}
            </strong>
          );
        const link = p.match(/^\[([^\]]+)\]\(([^)]+)\)$/);
        if (link) {
          const external = link[2].startsWith("http");
          return (
            <a
              key={i}
              href={link[2]}
              {...(external ? { target: "_blank", rel: "noopener noreferrer" } : {})}
              className="font-semibold text-accent-ink underline underline-offset-4"
            >
              {link[1]}
            </a>
          );
        }
        return <Fragment key={i}>{p}</Fragment>;
      })}
    </>
  );
}

function ThaiOnly({ text }: { text: string }) {
  const { lang } = useI18n();
  if (lang === "th") return null;
  return (
    <p lang="en" className="mt-4 inline-flex rounded-full bg-accent-soft px-4 py-1.5 text-sm font-semibold text-accent-ink">
      {text}
    </p>
  );
}

/** Back link, kicker, h1 and sub: the same heading as the other inner pages. */
function PageHead({ back, href, kicker, title, children }: { back: string; href: string; kicker: string; title: string; children?: ReactNode }) {
  return (
    <header id="top" className="px-2 pb-10 pt-8 md:pb-14 md:pt-14">
      <a href={href} className="enter group inline-flex min-h-12 items-center gap-2 font-semibold text-accent-ink" style={delay(0)}>
        <IconArrow className="size-4 rotate-180 transition-transform group-hover:-translate-x-0.5" />
        {back}
      </a>
      <p className="enter mt-6 flex items-center gap-3 text-sm font-semibold tracking-wide text-accent-ink" style={delay(60)}>
        <span aria-hidden="true" className="h-0.5 w-7 rounded-full bg-accent" />
        {kicker}
      </p>
      <h1 lang="th" className="enter mt-3 max-w-4xl text-[2rem] font-bold leading-tight sm:text-5xl" style={delay(120)}>
        {title}
      </h1>
      <div className="enter" style={delay(180)}>
        {children}
      </div>
    </header>
  );
}

function ArticleCard({ a, i }: { a: Article; i: number }) {
  const { t, lang } = useI18n();
  const x = t.articles;
  return (
    <li className="enter" style={delay(240 + i * 60)}>
      <a
        href={`/articles/${a.slug}/`}
        className="group grid h-full gap-5 rounded-[var(--radius-panel)] bg-white p-3 ring-1 ring-line transition-shadow hover:shadow-[0_12px_32px_-12px_rgba(29,31,36,0.18)]"
      >
        {/* Same image as the share preview. Hidden from screen readers (the title below says the same); alt is for search engines. */}
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img src={a.image} alt={a.imageAlt} aria-hidden="true" width={1200} height={630} className="aspect-[1200/630] w-full rounded-[1.5rem] object-cover" />
        <div className="grid content-start gap-3 px-3 pb-4 sm:px-4">
          <p className="text-sm text-muted">
            {dateLabel(a.published, lang)} · {fmt(x.minutes, { n: String(a.minutes) })}
          </p>
          <h2 lang="th" className="text-2xl font-bold">
            {a.title}
          </h2>
          <p lang="th" className="text-muted">
            {a.description}
          </p>
          <span className="mt-1 inline-flex items-center gap-2 font-semibold text-accent-ink">
            {x.read}
            <IconArrow className="size-4 transition-transform group-hover:translate-x-0.5" />
          </span>
        </div>
      </a>
    </li>
  );
}

export function ArticlesIndexView() {
  const { t } = useI18n();
  const x = t.articles;
  return (
    <>
      <PageMeta page="articles" />
      <Navbar onHome={false} current="/articles/" />
      <main id="main" className="px-3 sm:px-6">
        <div className="mx-auto max-w-[1200px] pb-20 md:pb-28">
          <PageHead back={x.back} href="/" kicker={x.kicker} title={x.title}>
            <p className="mt-4 max-w-2xl text-lg text-muted">{x.sub}</p>
            <ThaiOnly text={x.thaiOnlyList} />
          </PageHead>
          <ul className="grid gap-6 md:grid-cols-2">
            {ARTICLES.map((a, i) => (
              <ArticleCard key={a.slug} a={a} i={i} />
            ))}
          </ul>
        </div>
      </main>
      <Footer install={false} />
    </>
  );
}

function Cta({ to }: { to: "check" | "download" }) {
  const { t, lang } = useI18n();
  const c = to === "check" ? t.articles.ctaCheck : t.articles.ctaDownload;
  const href = to === "check" ? "/check/" : "/#install";
  return (
    <aside lang={lang} className="my-10 flex flex-col gap-5 rounded-[1.5rem] bg-ink p-6 text-white sm:flex-row sm:items-center sm:justify-between sm:p-8">
      <div>
        <p className="text-xl font-bold">{c.title}</p>
        <p className="mt-1 text-white/80">{c.body}</p>
      </div>
      <a href={href} className="btn btn-primary w-full shrink-0 sm:w-auto">
        {c.button}
        <IconArrow className="size-4" />
      </a>
    </aside>
  );
}

function BlockView({ b }: { b: Block }) {
  switch (b.t) {
    case "h2":
      return (
        <h2 id={b.id} className="mt-14 scroll-mt-24 text-[1.625rem] font-bold sm:text-3xl">
          {b.text}
        </h2>
      );
    case "p":
      return (
        <p className="mt-5">
          <Rich text={b.text} />
        </p>
      );
    case "ul":
      return (
        <ul className="mt-5 grid gap-3">
          {b.items.map((it) => (
            <li key={it} className="flex gap-3">
              <span aria-hidden="true" className="mt-[0.7em] size-2 shrink-0 rounded-full bg-accent" />
              <span>
                <Rich text={it} />
              </span>
            </li>
          ))}
        </ul>
      );
    case "ol":
      return (
        <ol className="mt-5 grid gap-3">
          {b.items.map((it, i) => (
            <li key={it} className="flex gap-3">
              <span aria-hidden="true" className="grid size-8 shrink-0 place-items-center rounded-full bg-accent-soft text-sm font-bold text-accent-ink">
                {i + 1}
              </span>
              <span className="pt-0.5">
                <Rich text={it} />
              </span>
            </li>
          ))}
        </ol>
      );
    case "note": {
      // Amber is kept for scam warnings; general notes use the accent.
      const warn = b.tone === "warn";
      return (
        <div className={`mt-6 rounded-2xl p-5 sm:p-6 ${warn ? "bg-amber-soft text-amber-ink" : "bg-accent-soft text-ink"}`}>
          <p className="flex items-center gap-2 font-bold">
            <span aria-hidden="true" className={`size-2.5 shrink-0 rounded-full ${warn ? "bg-amber" : "bg-accent"}`} />
            {b.title}
          </p>
          <p className="mt-2">
            <Rich text={b.text} />
          </p>
        </div>
      );
    }
    case "table":
      // Phones: each row becomes a small card, every value labelled with its column head,
      // so the numbers never hide behind a sideways scroll.
      return (
        <figure className="mt-6">
          <div className="rounded-2xl ring-1 ring-line sm:overflow-x-auto" tabIndex={-1}>
            <table className="w-full border-collapse text-left max-sm:block">
              <caption className="block bg-canvas px-4 py-3 text-left text-sm font-semibold text-muted sm:table-caption sm:rounded-t-2xl">
                {b.caption}
              </caption>
              <thead className="max-sm:sr-only">
                <tr className="border-y border-line bg-canvas">
                  {b.head.map((h) => (
                    <th key={h} scope="col" className="px-4 py-3 text-sm font-bold">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody className="max-sm:block">
                {b.rows.map((r, i) => (
                  <tr key={i} className="border-b border-line last:border-b-0 max-sm:block max-sm:px-4 max-sm:py-3">
                    {r.map((c, j) =>
                      j === 0 ? (
                        <th key={j} scope="row" className="px-4 py-3 font-semibold max-sm:block max-sm:p-0">
                          {c}
                        </th>
                      ) : (
                        <td
                          key={j}
                          data-label={b.head[j]}
                          className="px-4 py-3 tabular-nums sm:whitespace-nowrap max-sm:flex max-sm:justify-between max-sm:gap-4 max-sm:p-0 max-sm:pt-1 max-sm:text-right max-sm:before:shrink-0 max-sm:before:text-left max-sm:before:text-muted max-sm:before:content-[attr(data-label)]"
                        >
                          {c}
                        </td>
                      ),
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {b.foot && <figcaption className="mt-3 text-sm text-muted">{b.foot}</figcaption>}
        </figure>
      );
    case "cta":
      return <Cta to={b.to} />;
  }
}

export function ArticleView({ a }: { a: Article }) {
  const { t, lang } = useI18n();
  const x = t.articles;
  const sections = a.blocks.filter((b): b is Extract<Block, { t: "h2" }> => b.t === "h2");
  const others = ARTICLES.filter((o) => o.slug !== a.slug);
  const authors = DEVELOPERS.map((d) => (lang === "th" ? d.th : d.en)).join(", ");
  return (
    <>
      <PageMeta page="articles" fixed={{ title: pageTitle(a), description: a.description }} />
      <Navbar onHome={false} current="/articles/" />
      <main id="main" className="px-3 sm:px-6">
        <div className="mx-auto max-w-[1200px] pb-20 md:pb-28">
          <PageHead back={x.backList} href="/articles/" kicker={x.kicker} title={a.title}>
            <p className="mt-5 flex flex-wrap gap-x-4 gap-y-1 text-muted">
              <span>{fmt(x.published, { date: dateLabel(a.published, lang) })}</span>
              {a.modified !== a.published && <span>{fmt(x.updated, { date: dateLabel(a.modified, lang) })}</span>}
              <span>{fmt(x.minutes, { n: String(a.minutes) })}</span>
            </p>
            <p className="mt-1 text-muted">
              {x.by} {authors}
            </p>
            <ThaiOnly text={x.thaiOnly} />
          </PageHead>

          <article lang="th" className="rounded-[var(--radius-panel)] bg-white px-5 py-10 ring-1 ring-line sm:px-10 md:py-14 lg:px-14">
            <div className="mx-auto max-w-[44rem]">
              {/* Answer first */}
              <section aria-labelledby="summary-title" className="rounded-2xl bg-canvas p-5 sm:p-6">
                <h2 id="summary-title" lang={lang} className="text-sm font-bold tracking-wide text-accent-ink">
                  {t.articles.summary}
                </h2>
                <p className="mt-2 text-lg">
                  <Rich text={a.summary} />
                </p>
              </section>

              <nav aria-labelledby="toc-title" className="mt-8">
                <h2 id="toc-title" lang={lang} className="text-sm font-bold text-muted">
                  {x.contents}
                </h2>
                <ol className="mt-2 grid gap-1">
                  {sections.map((s) => (
                    <li key={s.id}>
                      <a href={`#${s.id}`} className="inline-flex min-h-12 items-center font-semibold text-accent-ink underline-offset-4 hover:underline">
                        {s.text}
                      </a>
                    </li>
                  ))}
                </ol>
              </nav>

              {a.blocks.map((b, i) => (
                <BlockView key={i} b={b} />
              ))}

              <section aria-labelledby="sources-title" className="mt-14 border-t border-line pt-8">
                <h2 id="sources-title" lang={lang} className="text-xl font-bold">
                  {x.sources}
                </h2>
                <ol className="mt-4 grid list-decimal gap-3 pl-6 text-[0.95rem]">
                  {a.sources.map((s) => (
                    <li key={s.url}>
                      <a href={s.url} target="_blank" rel="noopener noreferrer" className="break-words font-semibold text-accent-ink underline underline-offset-4">
                        {s.title}
                      </a>
                      <span className="text-muted"> · {s.publisher}</span>
                    </li>
                  ))}
                </ol>
                <p lang={lang} className="mt-6 text-sm text-muted">{x.reviewNote}</p>
              </section>
            </div>
          </article>

          {others.length > 0 && (
            <section aria-labelledby="more-title" className="pt-16 md:pt-20">
              <h2 id="more-title" className="px-2 text-[1.75rem] font-bold sm:text-4xl">
                {x.more}
              </h2>
              <ul className="mt-8 grid gap-6 md:grid-cols-2">
                {others.map((o, i) => (
                  <ArticleCard key={o.slug} a={o} i={i} />
                ))}
              </ul>
            </section>
          )}
        </div>
      </main>
      <Footer />
    </>
  );
}
