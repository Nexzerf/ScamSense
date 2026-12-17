"use client";

import { useState } from "react";
import { RELEASE, sizeLabel } from "@/data/release";
import { useI18n } from "@/i18n/I18nProvider";
import { IconCopy, IconCheck, IconDownload } from "./Icons";

export function DownloadButton({ className = "", compact = false }: { className?: string; compact?: boolean }) {
  const { t } = useI18n();
  const meta = [`v${RELEASE.version}`, sizeLabel].filter(Boolean).join(" · ");
  return (
    <a href={RELEASE.file} download className={`btn btn-primary flex-wrap !gap-x-2 !gap-y-0 !rounded-xl !shadow-none ${className}`}>
      <span className="inline-flex items-center gap-2 whitespace-nowrap">
        <IconDownload className="btn-icon size-5 shrink-0" />
        {t.download.button}
      </span>
      {!compact && <span className="whitespace-nowrap font-normal">({meta})</span>}
    </a>
  );
}

/** Version, size and checksum — the facts a careful family member checks before installing. */
export function ReleaseFacts() {
  const { t } = useI18n();
  const [copied, setCopied] = useState(false);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(RELEASE.sha256);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {}
  };
  return (
    <dl className="flex flex-wrap gap-x-8 gap-y-4 text-sm">
      <div>
        <dt className="text-muted">{t.download.version}</dt>
        <dd className="text-base font-semibold">v{RELEASE.version}</dd>
      </div>
      <div>
        <dt className="text-muted">{t.download.size}</dt>
        <dd className="text-base font-semibold">{sizeLabel ?? t.download.pending}</dd>
      </div>
      <div>
        <dt className="text-muted">Android</dt>
        <dd className="text-base font-semibold">{RELEASE.minAndroid}+</dd>
      </div>
      {RELEASE.sha256 && (
        <div className="w-full">
          <dt className="mb-1 text-muted">{t.download.checksum}</dt>
          <dd className="flex items-start gap-2">
            <code className="min-w-0 flex-1 break-all rounded-xl bg-white px-3 py-2.5 font-mono text-[0.8rem] leading-relaxed ring-1 ring-line">
              {RELEASE.sha256}
            </code>
            <button type="button" onClick={copy} className="btn btn-ghost !min-h-12 !px-4 text-sm" aria-live="polite">
              {copied ? <IconCheck className="size-5" /> : <IconCopy className="size-5" />}
              <span>{copied ? t.download.copied : t.download.copy}</span>
            </button>
          </dd>
        </div>
      )}
    </dl>
  );
}
