import release from "./release.json";

export const RELEASE = release as {
  version: string;
  date: string;
  file: string;
  bytes: number | null;
  sha256: string;
  minAndroid: string;
  contactEmail: string;
};

/** "22.7 MB", or null until `npm run release` has recorded the real file. */
export const sizeLabel = RELEASE.bytes ? `${(RELEASE.bytes / 1e6).toFixed(1)} MB` : null;
