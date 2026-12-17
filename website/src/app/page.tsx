import { Navbar } from "@/components/Navbar";
import { Hero } from "@/components/Hero";
import { Demo } from "@/components/Demo";
import { Situations } from "@/components/Situations";
import { Connect } from "@/components/Connect";
import { Results } from "@/components/Results";
import { Faq } from "@/components/Faq";
import { Team } from "@/components/Team";
import { Footer } from "@/components/Footer";
import { PageMeta } from "@/components/PageMeta";
import { StructuredData } from "@/components/StructuredData";

export default function Page() {
  return (
    <>
      <PageMeta page="home" />
      <StructuredData />
      <Navbar />
      <main id="main">
        {/* The best proof first: the demo right after the hero, then the situations it covers. */}
        <Hero />
        <Demo />
        <Situations />
        <Connect />
        <Results />
        <Team />
        <Faq className="mx-auto max-w-[1200px] px-4 sm:px-6" />
      </main>
      <Footer />
    </>
  );
}
