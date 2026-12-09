import type React from "react";

/**
 * Keeps each space-separated chunk unbroken, so Thai phrases and names wrap only at spaces.
 * With `enter`, the chunks rise in one after another (CSS only, from that delay in ms).
 */
export function Words({ text, enter }: { text: string; enter?: number }) {
  const parts = text.split(" ");
  return (
    <>
      {parts.map((w, i) => (
        <span
          key={i}
          className={enter === undefined ? "inline-block" : "enter inline-block"}
          style={enter === undefined ? undefined : ({ "--d": `${enter + i * 110}ms` } as React.CSSProperties)}
        >
          {w}
          {i < parts.length - 1 ? "\u00a0" : ""}
        </span>
      ))}
    </>
  );
}
