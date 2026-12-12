/* eslint-disable @next/next/no-img-element */
export function Logo() {
  return (
    <span className="flex items-center gap-2.5">
      <img src="/icon.svg" alt="โลโก้แอปโอนทำไม?" aria-hidden="true" width={40} height={40} className="size-10 rounded-xl" />
      <span className="flex flex-col leading-tight">
        <span lang="th" className="whitespace-nowrap text-lg font-bold">โอนทำไม?</span>
        <span lang="en" className="text-xs font-semibold tracking-wide text-muted">OnTumMai</span>
      </span>
    </span>
  );
}
