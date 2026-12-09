/** Keeps each space-separated chunk unbroken, so Thai phrases and names wrap only at spaces. */
export function Words({ text }: { text: string }) {
  const parts = text.split(" ");
  return (
    <>
      {parts.map((w, i) => (
        <span key={i} className="inline-block">
          {w}
          {i < parts.length - 1 ? "\u00a0" : ""}
        </span>
      ))}
    </>
  );
}
