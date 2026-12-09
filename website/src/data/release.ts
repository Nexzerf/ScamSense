import site from "./release.json";
import versions from "./versions.json";
import type { Lang } from "@/i18n/I18nProvider";

export type Version = {
  version: string;
  date: string;
  file: string;
  bytes: number | null;
  sha256: string;
  notes: Record<Lang, string[]>;
};

/** Every published APK, newest first. `npm run release` keeps this in step with the files. */
export const VERSIONS = versions as Version[];

/** The version the site recommends: always the newest. */
export const RELEASE = { ...VERSIONS[0], ...(site as { minAndroid: string; contactEmail: string; sameKeySince: string }) };

/** Compares "1.38.0"-style versions: negative when a is older than b. */
export const compareVersions = (a: string, b: string) => {
  const [x, y] = [a, b].map((v) => v.split(".").map(Number));
  return x[0] - y[0] || x[1] - y[1] || x[2] - y[2];
};

/** "22.7 MB", or null until `npm run release` has recorded the real file. */
export const sizeOf = (bytes: number | null) => (bytes ? `${(bytes / 1e6).toFixed(1)} MB` : null);
export const sizeLabel = sizeOf(RELEASE.bytes);
