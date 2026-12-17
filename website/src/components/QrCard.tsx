"use client";

import qrcode from "qrcode-generator";
import { useEffect, useState } from "react";
import { RELEASE } from "@/data/release";
import { SITE_URL } from "@/data/site";
import { useI18n } from "@/i18n/I18nProvider";

/** QR of the APK on the official address (never the host the page happens to be viewed on, e.g. a mirror or proxy). */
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
  const qr = useQrPath(`${SITE_URL}${RELEASE.file}`);

  return (
    <div className="flex items-center gap-4">
      {/* No frame: the code itself, with its quiet zone, is the shape. */}
      <div className="grid size-24 shrink-0 place-items-center">
        {qr ? (
          <svg viewBox={`-1 -1 ${qr.n + 2} ${qr.n + 2}`} className="size-24" role="img" aria-label={t.hero.qrTitle} shapeRendering="crispEdges">
            <path d={qr.d} fill="#1D1F24" />
          </svg>
        ) : (
          <div className="size-24 rounded-lg bg-canvas" />
        )}
      </div>
      <div className="min-w-0 max-w-44 leading-snug">
        {/* spans, not <p>: the global `p { text-wrap: pretty }` would undo whitespace-nowrap */}
        <span className="block whitespace-nowrap text-sm font-semibold">{t.hero.qrTitle}</span>
        <span className="block text-sm text-muted">{t.hero.qrSub}</span>
      </div>
    </div>
  );
}
