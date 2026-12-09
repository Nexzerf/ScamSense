import th from "@/i18n/th.json";
import { RELEASE, sizeLabel } from "@/data/release";
import { SITE_URL } from "@/data/site";
import { ADVISORS, DEVELOPERS } from "@/data/team";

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
      datePublished: RELEASE.date,
      downloadUrl: `${SITE_URL}${RELEASE.file}`,
      ...(sizeLabel ? { fileSize: sizeLabel } : {}),
      inLanguage: "th",
      isAccessibleForFree: true,
      license: "https://www.gnu.org/licenses/gpl-3.0.html",
      offers: { "@type": "Offer", price: "0", priceCurrency: "THB" },
      image: `${SITE_URL}/opengraph-image.png`,
      author: DEVELOPERS.map((p) => ({ "@type": "Person", name: p.th, alternateName: p.en, ...(p.url ? { url: p.url } : {}) })),
      contributor: ADVISORS.map((p) => ({ "@type": "Person", name: p.th, alternateName: p.en, ...(p.url ? { url: p.url } : {}) })),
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
  const json = JSON.stringify({ "@context": "https://schema.org", "@graph": graph }).replace(/</g, "\\u003c");
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: json }} />;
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
      publisher: { "@id": `${SITE_URL}/#app` },
    },
    {
      "@type": "BreadcrumbList",
      "@id": `${url}#breadcrumb`,
      itemListElement: [
        { "@type": "ListItem", position: 1, name: "โอนทำไม?", item: `${SITE_URL}/` },
        { "@type": "ListItem", position: 2, name: th.check.kicker, item: url },
      ],
    },
  ];
  const json = JSON.stringify({ "@context": "https://schema.org", "@graph": graph }).replace(/</g, "\\u003c");
  return <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: json }} />;
}
