import en from "@/i18n/en.json";
import th from "@/i18n/th.json";
import { ARTICLES } from "@/data/articles";
import { RELEASE, sizeLabel } from "@/data/release";
import { SITE_URL } from "@/data/site";
import { ADVISORS, DEVELOPERS } from "@/data/team";

export const dynamic = "force-static";

/**
 * /llms.txt (https://llmstxt.org): a plain summary of the site for AI assistants.
 * Built from the same text and release data as the pages, so it never drifts from them.
 */
export function GET() {
  const fill = (s: string) => s.replace("{android}", RELEASE.minAndroid).replace("{size}", sizeLabel ?? "");
  const list = (items: string[]) => items.map((x) => `- ${x}`).join("\n");
  // Answers written for the check page point at "the box above"; here they name the page instead.
  const here = (a: string) => a.replace("in the box above", `at ${SITE_URL}/check/`).replace("ในช่องด้านบน", `ที่ ${SITE_URL}/check/ `);
  const qa = (items: { q: string; a: string }[]) => items.map((x) => `### ${x.q}\n\n${here(x.a)}`).join("\n\n");
  const people = (ps: typeof DEVELOPERS) => ps.map((p) => `${p.en} (${p.th})`).join(", ");

  const body = `# OnTumMai (โอนทำไม?)

> ${en.meta.description}

OnTumMai ("why transfer?" in Thai) is a free, open-source (GNU GPL v3) Android app for older adults in Thailand. The site also has a free web page that checks a suspicious SMS, link or phone number with the same rules and Thai AI model as the app, with nothing to install.

- Latest version: ${RELEASE.version}, released ${RELEASE.date}${sizeLabel ? `, ${sizeLabel}` : ""}
- Platform: Android ${RELEASE.minAndroid}+ (family members only receive SMS, so any phone works, including iPhone)
- Distribution: APK from this site only; not on Google Play yet
- Price: free, no ads, no sign-up
- Language: Thai (this site is in Thai and English)
- Developed by ${people(DEVELOPERS)}, ${en.team.org}
- Advisors: ${people(ADVISORS)}

## Pages

- [Home](${SITE_URL}/): what the app does, who it is for, how to install, privacy and FAQ
- [Check a message](${SITE_URL}/check/): paste a suspicious SMS, link or phone number and get a risk result in the browser (ตรวจ SMS หลอกลวง ลิงก์ และเบอร์มิจฉาชีพ)
- [Articles](${SITE_URL}/articles/): Thai-language articles with sources (บทความ)
- [Versions](${SITE_URL}/versions/): every release, with SHA-256 checksums and what changed
- [Download APK](${SITE_URL}${RELEASE.file}): version ${RELEASE.version}, SHA-256 ${RELEASE.sha256}
- [Source code](https://github.com/Nexzerf/ScamSense)

## Articles (in Thai)

${ARTICLES.map((a) => [
  `### [${a.title}](${SITE_URL}/articles/${a.slug}/)`,
  `ปรับปรุงเมื่อ ${a.modified}`,
  a.description,
  "แหล่งอ้างอิง",
  list(a.sources.map((source) => `[${source.title}](${source.url}) — ${source.publisher}`)),
].join("\n\n")).join("\n\n")}

## Features

${en.features.items.map((f) => `- **${f.title}**: ${f.body}`).join("\n")}

## Who it is for

- ${en.audience.elder.title}: ${en.audience.elder.who}
- ${en.audience.family.title}: ${en.audience.family.who}

## Requirements

${en.req.specs.map((s) => `- ${s.label}: ${fill(s.value)}`).join("\n")}

## Honest limitations

${list(en.req.limits)}

## Privacy (the app)

${list(en.privacy.data)}

The web check is different: the pasted text is sent to the check server, checked and answered at once, and not stored.

## FAQ

${qa(en.faq.items)}

## Scam SMS questions

${qa(en.check.faq.items)}

## สรุปภาษาไทย

${th.meta.description}

[วิธีติดตั้ง](${SITE_URL}/#install) · [ข้อจำกัด](${SITE_URL}/#requirements) · [ตรวจข้อความ](${SITE_URL}/check/)

${list(th.req.limits)}

## คำถามเกี่ยวกับแอป

${qa(th.faq.items)}

## คำถามเกี่ยวกับการตรวจข้อความ

${qa(th.check.faq.items)}
`;

  return new Response(body, { headers: { "Content-Type": "text/plain; charset=utf-8" } });
}
