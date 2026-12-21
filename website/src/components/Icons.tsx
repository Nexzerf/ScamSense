import type { SVGProps } from "react";

// Line icons, 24px grid, 1.8 stroke, round caps — drawn to sit next to the pen-style hero.
function Icon({ children, ...p }: SVGProps<SVGSVGElement>) {
  return (
    <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" strokeWidth="1.8"
      strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" {...p}>
      {children}
    </svg>
  );
}

export const IconDownload = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M12 4v11m0 0 4.5-4.5M12 15l-4.5-4.5M5 19.5h14" /></Icon>
);
export const IconCheck = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="m5 12.5 4.2 4L19 7" /></Icon>
);
export const IconArrow = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M5 12h14m-5-5 5 5-5 5" /></Icon>
);
export const IconShieldPause = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M12 3.5 5 6v5.5c0 4.3 3 7.7 7 9 4-1.3 7-4.7 7-9V6l-7-2.5Z" /><path d="M10 9.5v5M14 9.5v5" /></Icon>
);
export const IconMessageSearch = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M20 11.5V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h1.5v3.5L11 16" /><circle cx="16.5" cy="16.5" r="3" /><path d="m18.7 18.7 2 2" /></Icon>
);
export const IconPhone = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M6.6 3.8 9 4.3l1.2 3.6-1.8 1.4a11 11 0 0 0 6.3 6.3l1.4-1.8 3.6 1.2.5 2.4c-.2 1.4-1.4 2.4-2.8 2.4C10.2 19.8 4.2 13.8 4.2 6.6c0-1.4 1-2.6 2.4-2.8Z" /></Icon>
);
export const IconFamily = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><circle cx="8" cy="7.5" r="2.8" /><circle cx="17" cy="9" r="2.2" /><path d="M3 19.5c.4-3.3 2.4-5.3 5-5.3s4.6 2 5 5.3M13.6 15c.9-1 2-1.6 3.4-1.6 2.2 0 3.7 1.6 4 4.6" /></Icon>
);
export const IconText = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M3 18.5 8 5.5l5 13M4.8 14h6.4M15 18.5l3-8 3 8M15.9 16h4.2" /></Icon>
);
export const IconVoice = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M4 9.5v5h3.5L12 18.5v-13L7.5 9.5H4Z" /><path d="M15.5 9a4.2 4.2 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11" /></Icon>
);
export const IconGlasses = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><circle cx="6.5" cy="14" r="3.5" /><circle cx="17.5" cy="14" r="3.5" /><path d="M10 13.5c1.2-1 2.8-1 4 0M3 14 4.5 7.5M21 14l-1.5-6.5" /></Icon>
);
export const IconLock = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><rect x="5" y="10.5" width="14" height="10" rx="2.5" /><path d="M8.5 10.5V7.5a3.5 3.5 0 0 1 7 0v3M12 14.5v2.5" /></Icon>
);
export const IconInfo = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><circle cx="12" cy="12" r="8.5" /><path d="M12 11v5.5M12 7.8v.1" /></Icon>
);
export const IconPlus = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M12 5v14M5 12h14" /></Icon>
);
export const IconMenu = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M4 7h16M4 12h16M4 17h16" /></Icon>
);
export const IconClose = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="m6 6 12 12M18 6 6 18" /></Icon>
);
export const IconCopy = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><rect x="8.5" y="8.5" width="11" height="11" rx="2.2" /><path d="M15.5 5.5a2 2 0 0 0-2-2h-8a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2" /></Icon>
);
export const IconRestart = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M4.5 12a7.5 7.5 0 1 0 2.2-5.3L4.5 9" /><path d="M4.5 4.5V9H9" /></Icon>
);
export const IconGlobe = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><circle cx="12" cy="12" r="8.5" /><path d="M3.5 12h17M12 3.5c2.3 2.4 3.5 5.2 3.5 8.5s-1.2 6.1-3.5 8.5c-2.3-2.4-3.5-5.2-3.5-8.5s1.2-6.1 3.5-8.5Z" /></Icon>
);
export const IconChevron = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="m6.5 9.5 5.5 5.5 5.5-5.5" /></Icon>
);
export const IconShieldAlert = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M12 3.2 5 6v5.6c0 4.3 2.9 7.8 7 9.2 4.1-1.4 7-4.9 7-9.2V6l-7-2.8Z" /><path d="M12 8.2v4.6M12 16.1v.1" /></Icon>
);
export const IconShieldCheck = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M12 3.2 5 6v5.6c0 4.3 2.9 7.8 7 9.2 4.1-1.4 7-4.9 7-9.2V6l-7-2.8Z" /><path d="m8.8 12.2 2.2 2.2 4.3-4.6" /></Icon>
);
export const IconLink = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M10.2 13.8a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1.3 1.3" /><path d="M13.8 10.2a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1.3-1.3" /></Icon>
);
export const IconCalendar = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><rect x="4" y="5.5" width="16" height="14" rx="2" /><path d="M8 3.5v4M16 3.5v4M4 10h16" /></Icon>
);
export const IconList = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M9 6.5h11M9 12h11M9 17.5h11" /><circle cx="4.8" cy="6.5" r=".9" /><circle cx="4.8" cy="12" r=".9" /><circle cx="4.8" cy="17.5" r=".9" /></Icon>
);
export const IconBuilding = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M4 20h16M5.5 20V9.5L12 5l6.5 4.5V20" /><path d="M9 20v-5h6v5M9 11.5h.01M12 11.5h.01M15 11.5h.01" /></Icon>
);
export const IconEye = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z" /><circle cx="12" cy="12" r="3" /></Icon>
);
export const IconAlert = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M12 4 2.8 19.5h18.4L12 4Z" /><path d="M12 10v4.5M12 17.2h.01" /></Icon>
);
export const IconStructure = (p: SVGProps<SVGSVGElement>) => (
  <Icon {...p}><path d="M9.5 14.5 14.5 9.5" /><path d="M11 7.5 12.8 5.7a3.5 3.5 0 0 1 5 5L16 12.5M13 16.5l-1.8 1.8a3.5 3.5 0 0 1-5-5L8 11.5" /></Icon>
);
