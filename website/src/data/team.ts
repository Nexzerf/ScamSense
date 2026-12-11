/** `url` opens in a new tab; `kind` says what it leads to (for screen readers). */
export type Person = { th: string; en: string; url?: string; kind?: "profile" | "portfolio" };

/** The developers' major, shown under "Developed by". */
export const MAJOR = {
  th: "สาขาวิชาการจัดการสมัยใหม่ และเทคโนโลยีสารสนเทศ",
  en: "Modern Management and Information Technology",
};

export const DEVELOPERS: Person[] = [
  { th: "ภานิชา ศรีกระจ่าง", en: "Panicha Srikrachang", url: "https://pncs.space/", kind: "portfolio" },
  { th: "ชัญญา สายวุฒิกุล", en: "Chanya Saiwoottikun" },
  { th: "ฉันชนก ก้างออน", en: "Chanchanok Kang-on" },
];

export const ADVISORS: Person[] = [
  {
    th: "รองศาสตราจารย์ ดร.ภาสิทธิ์ เจริญขวัญ",
    en: "Assoc.Prof.Phasit Charoenkwan, Ph.D.",
    url: encodeURI("https://camt.cmu.ac.th/personals/รศ-ดร-ภาสิทธิ์-เจริญขวัญ/"),
  },
  {
    th: "ผู้ช่วยศาสตราจารย์ ดร.กฤตวยาน์ ทองคู่",
    en: "Asst.Prof.Krittawaya Thongkoo, Ph.D.",
    url: encodeURI("https://camt.cmu.ac.th/personals/อ-ดร-กฤตวยาน์-ทองคู่/"),
  },
];
