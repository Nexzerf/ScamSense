"use client";

import qrcode from "qrcode-generator";
import { useEffect, useState } from "react";
import { RELEASE } from "@/data/release";
import { useI18n } from "@/i18n/I18nProvider";

/** QR of the absolute APK URL, built in the browser so it is right on whatever host serves the site. */
function useQrPath(text: string | null) {
  const [qr, setQr] = useState<{ d: string; n: number } | null>(null);
  useEffect(() => {
    if (!text) return;
    const q = qrcode(0, "M");
    q.addData(text);
    q.make();
    const n = q.getModuleCount();
    let d = "";
    for (let y = 0; y < n; y++) for (let x = 0; x < n; x++) if (q.isDark(y, x)) d += `M${x} ${y}h1v1h-1z`;
    setQr({ d, n });
  }, [text]);
  return qr;
}

export function QrCard() {
  const { t } = useI18n();
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => setUrl(new URL(RELEASE.file, location.href).href), []);
  const qr = useQrPath(url);

  return (
    <div className="flex items-center gap-4 rounded-3xl bg-white p-3 pr-5 shadow-[0_1px_0_#e3e6eb,0_12px_32px_-18px_rgb(29_31_36/0.35)] ring-1 ring-line">
      <div className="grid size-24 shrink-0 place-items-center rounded-2xl bg-white ring-1 ring-line">
        {qr ? (
          <svg viewBox={`-2 -2 ${qr.n + 4} ${qr.n + 4}`} className="size-[5.25rem]" role="img" aria-label={t.hero.qrTitle} shapeRendering="crispEdges">
            <path d={qr.d} fill="#1D1F24" />
          </svg>
        ) : (
          <div className="size-[5.25rem] rounded-lg bg-canvas" />
        )}
      </div>
      <div>
        <p className="font-semibold">{t.hero.qrTitle}</p>
        <p className="text-sm text-muted">{t.hero.qrSub}</p>
      </div>
    </div>
  );
}
