import { Navbar } from "@/components/Navbar";
import { Hero } from "@/components/Hero";
import { Audience } from "@/components/Audience";
import { Features } from "@/components/Features";
import { Demo } from "@/components/Demo";
import { Connect } from "@/components/Connect";
import { Requirements } from "@/components/Requirements";
import { Privacy } from "@/components/Privacy";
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
        <Hero />
        <Audience />
        <Features />
        <Demo />
        <Connect />
        <Requirements />
        <Privacy />
        <Faq />
        <Team />
      </main>
      <Footer />
    </>
  );
}
