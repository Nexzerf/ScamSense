import th from "@/i18n/th.json";
import { RELEASE, VERSIONS, sizeLabel } from "@/data/release";
import { SITE_URL } from "@/data/site";
import { ARTICLES, type Article } from "@/data/articles";
import { ADVISORS, DEVELOPERS } from "@/data/team";

const CAMT = { "@type": "CollegeOrUniversity", name: th.team.org, url: "https://camt.cmu.ac.th/" };
const person = (p: { th: string; en: string; url?: string }) => ({
  "@type": "Person",
  name: p.th,
  alternateName: p.en,
  ...(p.url ? { url: p.url } : {}),
  affiliation: CAMT,
});
const ld = (graph: object[]) => JSON.stringify({ "@context": "https://schema.org", "@graph": graph }).replace(/</g, "\\u003c");

/**
 * schema.org data for search engines (rendered into the static HTML, read by Google for rich results).
 * Only facts that are true on the page: no ratings, no download counts.
 */
export function StructuredData() {
  const app = `${SITE_URL}/#app`;
  const graph = [
    {
      "@type": "WebSite",
      "@id": `${SITE_URL}/#website`,
      url: `${SITE_URL}/`,
      name: "โอนทำไม? OnTumMai",
      alternateName: ["OnTumMai", "โอนทำไม"],
      inLanguage: ["th", "en"],
    },
    {
      "@type": "SoftwareApplication",
      "@id": app,
      name: "OnTumMai",
      alternateName: "โอนทำไม?",
      description: th.meta.description,
      url: `${SITE_URL}/`,
      operatingSystem: `Android ${RELEASE.minAndroid}+`,
      applicationCategory: "SecurityApplication",
      softwareVersion: RELEASE.version,
      releaseNotes: `${SITE_URL}/versions/`,
      featureList: th.features.items.map((item) => item.title),
      datePublished: RELEASE.date,
      dateModified: RELEASE.date,
      downloadUrl: `${SITE_URL}${RELEASE.file}`,
      ...(sizeLabel ? { fileSize: sizeLabel } : {}),
      inLanguage: "th",
      isAccessibleForFree: true,
      license: "https://www.gnu.org/licenses/gpl-3.0.html",
      offers: { "@type": "Offer", price: "0", priceCurrency: "THB" },
      image: `${SITE_URL}/opengraph-image.png`,
      author: DEVELOPERS.map(person),
      contributor: ADVISORS.map(person),
      sourceOrganization: CAMT,
      sameAs: ["https://github.com/Nexzerf/ScamSense"],
    },
    {
      "@type": "FAQPage",
      "@id": `${SITE_URL}/#faq`,
      inLanguage: "th",
      about: { "@id": app },
      mainEntity: th.faq.items.map((item) => ({
        "@type": "Question",
        name: item.q,
        acceptedAnswer: { "@type": "Answer", text: item.a },
      })),
    },
  ];
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: ld(graph) }} />;
}

/** schema.org data for /check/: the free web checker, and where it sits in the site. */
export function CheckStructuredData() {
  const url = `${SITE_URL}/check/`;
  const graph = [
    {
      "@type": "WebApplication",
      "@id": `${url}#checker`,
      name: "ตรวจข้อความ SMS หลอกลวง — โอนทำไม?",
      alternateName: "OnTumMai message check",
      description: th.check.meta.description,
      url,
      applicationCategory: "SecurityApplication",
      operatingSystem: "Any (web browser)",
      browserRequirements: "Requires JavaScript",
      inLanguage: ["th", "en"],
      isAccessibleForFree: true,
      offers: { "@type": "Offer", price: "0", priceCurrency: "THB" },
      featureList: th.check.how.items,
      image: `${SITE_URL}/og/check.png`,
      isPartOf: { "@id": `${SITE_URL}/#website` },
      isBasedOn: { "@id": `${SITE_URL}/#app` },
      author: DEVELOPERS.map(person),
      sourceOrganization: CAMT,
    },
    {
      "@type": "BreadcrumbList",
      "@id": `${url}#breadcrumb`,
      itemListElement: [
        { "@type": "ListItem", position: 1, name: "โอนทำไม?", item: `${SITE_URL}/` },
        { "@type": "ListItem", position: 2, name: th.check.kicker, item: url },
      ],
    },
    {
      "@type": "FAQPage",
      "@id": `${url}#check-faq`,
      inLanguage: "th",
      about: { "@id": `${url}#checker` },
      mainEntity: th.check.faq.items.map((item) => ({
        "@type": "Question",
        name: item.q,
        acceptedAnswer: { "@type": "Answer", text: item.a },
      })),
    },
  ];
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: ld(graph) }} />;
}

/** Article markup (**bold**, `code`, [text](href)) as plain text. */
const plain = (s: string) => s.replace(/\*\*([^*]+)\*\*/g, "$1").replace(/`([^`]+)`/g, "$1").replace(/\[([^\]]+)\]\([^)]+\)/g, "$1");

const articlesCrumb = { "@type": "ListItem", position: 2, name: th.articles.kicker, item: `${SITE_URL}/articles/` };

/** schema.org data for /articles/: the list of articles. */
export function ArticlesStructuredData() {
  const url = `${SITE_URL}/articles/`;
  const graph = [
    {
      "@type": "CollectionPage",
      "@id": `${url}#page`,
      name: th.articles.meta.title,
      description: th.articles.meta.description,
      url,
      inLanguage: "th",
      isPartOf: { "@id": `${SITE_URL}/#website` },
      mainEntity: {
        "@type": "ItemList",
        itemListElement: ARTICLES.map((a, i) => ({ "@type": "ListItem", position: i + 1, url: `${url}${a.slug}/`, name: a.title })),
      },
    },
    {
      "@type": "BreadcrumbList",
      "@id": `${url}#breadcrumb`,
      itemListElement: [{ "@type": "ListItem", position: 1, name: "โอนทำไม?", item: `${SITE_URL}/` }, articlesCrumb],
    },
  ];
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: ld(graph) }} />;
}

/** schema.org data for one article: who wrote it, when, and what it cites. */
export function ArticleStructuredData({ a }: { a: Article }) {
  const url = `${SITE_URL}/articles/${a.slug}/`;
  const graph = [
    {
      "@type": "Article",
      "@id": `${url}#article`,
      headline: a.title,
      description: a.description,
      abstract: plain(a.summary),
      url,
      mainEntityOfPage: url,
      image: `${SITE_URL}${a.image}`,
      inLanguage: "th",
      datePublished: a.published,
      dateModified: a.modified,
      keywords: a.keywords.join(", "),
      author: DEVELOPERS.map(person),
      sourceOrganization: CAMT,
      isPartOf: { "@id": `${SITE_URL}/#website` },
      about: { "@id": `${SITE_URL}/#app` },
      citation: a.sources.map((s) => ({ "@type": "CreativeWork", name: s.title, url: s.url, publisher: { "@type": "Organization", name: s.publisher } })),
      isAccessibleForFree: true,
    },
    {
      "@type": "BreadcrumbList",
      "@id": `${url}#breadcrumb`,
      itemListElement: [
        { "@type": "ListItem", position: 1, name: "โอนทำไม?", item: `${SITE_URL}/` },
        articlesCrumb,
        { "@type": "ListItem", position: 3, name: a.short, item: url },
      ],
    },
  ];
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: ld(graph) }} />;
}

export function VersionsStructuredData() {
  const url = `${SITE_URL}/versions/`;
  const graph = [
    {
      "@type": "CollectionPage",
      "@id": url,
      url,
      name: th.versions.meta.title,
      description: th.versions.meta.description,
      inLanguage: "th",
      isPartOf: { "@id": `${SITE_URL}/#website` },
      about: { "@id": `${SITE_URL}/#app` },
      mainEntity: {
        "@type": "ItemList",
        itemListElement: VERSIONS.map((release, index) => ({
          "@type": "ListItem",
          position: index + 1,
          item: {
            "@type": "SoftwareApplication",
            name: `OnTumMai v${release.version}`,
            softwareVersion: release.version,
            datePublished: release.date,
            operatingSystem: "Android",
            downloadUrl: SITE_URL + release.file,
            releaseNotes: release.notes.th.join("\n"),
          },
        })),
      },
    },
    {
      "@type": "BreadcrumbList",
      itemListElement: [
        { "@type": "ListItem", position: 1, name: "โอนทำไม?", item: `${SITE_URL}/` },
        { "@type": "ListItem", position: 2, name: th.versions.kicker, item: url },
      ],
    },
  ];
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: ld(graph) }} />;
}
