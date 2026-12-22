import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";
import type { Schemas, Hospital } from "../../lib/types";
import type { Api } from "../../lib/api";
import { useEffect, useRef, useState } from "react";
import { useCareQuery } from "../../lib/query";
import { careGardenSources, hospitalImageSources } from "../../lib/hospitals";
import { formatNumber } from "../../lib/format";
import ScrollWiden from "../../components/ui/ScrollWiden";
import "../../styles/public.css";

const contactEmail = import.meta.env.VITE_CARELINK_CONTACT_EMAIL?.trim();

function ScrollCount({ value }: { value: number }) {
  const { i18n } = useTranslation();
  const counter = useRef<HTMLSpanElement>(null);
  const [display, setDisplay] = useState(0);

  useEffect(() => {
    if (
      window.matchMedia("(prefers-reduced-motion: reduce)").matches ||
      !("IntersectionObserver" in window)
    ) {
      setDisplay(value);
      return undefined;
    }
    let frame = 0;
    let start: number | undefined;
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting) return;
        observer.disconnect();
        function tick(time: number) {
          start ??= time;
          const progress = Math.min((time - start) / 950, 1);
          setDisplay(Math.floor(value * (1 - (1 - progress) ** 2)));
          if (progress < 1) frame = requestAnimationFrame(tick);
        }
        frame = requestAnimationFrame(tick);
      },
      { threshold: 0.5 },
    );
    if (counter.current) observer.observe(counter.current);
    return () => {
      observer.disconnect();
      cancelAnimationFrame(frame);
    };
  }, [value]);

  const formattedFinal = formatNumber(value, i18n.language);
  const formattedCurrent = formatNumber(display, i18n.language);

  return (
    <span ref={counter} aria-label={formattedFinal} role="img">
      <span aria-hidden="true">{formattedCurrent}</span>
    </span>
  );
}

export default function LandingPage({
  api,
  signIn,
  hospitals,
  hospitalError,
}: {
  api: Api;
  signIn: () => void;
  hospitals: Hospital[];
  hospitalError: string;
}) {
  const { t } = useTranslation();
  const { data, error } = useCareQuery(["directory", "impact"], (signal) =>
    api<{ patientsConsulted: number; completedConsultations: number }>(
      "/api/v1/public/impact",
      { signal },
    ),
  );

  const featured = useCareQuery(["directory", "featured"], (signal) =>
    api<{ content: Schemas["PublicDoctorSummary"][] }>(
      "/api/v1/doctors?size=3&sort=name",
      { signal },
    ),
  );
  return (
    <div className="landing-scene">
      <picture className="landing-garden-wrap">
        <source
          type="image/avif"
          srcSet={careGardenSources.avif}
          sizes="100vw"
        />
        <source
          type="image/webp"
          srcSet={careGardenSources.webp}
          sizes="100vw"
        />
        <img
          className="landing-garden"
          src={careGardenSources.fallback}
          alt=""
          width={1600}
          height={900}
          fetchPriority="high"
        />
      </picture>
      <main id="main-content" tabIndex={-1} className="landing-page">
        <section className="landing-hero" aria-labelledby="landing-title">
          <div className="landing-hero-layout">
            <div className="landing-hero-copy">
              <h1 id="landing-title">
                {t("landing.titleStart")}{" "}
                <em className="landing-handwriting">
                  <span>{t("landing.word1")}</span>{" "}
                  <span>{t("landing.word2")}</span>{" "}
                  <span>{t("landing.word3")}</span>
                </em>
              </h1>
              <p className="intro">{t("landing.intro")}</p>
              <a className="button landing-explore" href="#how-carelink-works">
                {t("landing.howItWorksCta")} <span aria-hidden="true">↓</span>
              </a>
            </div>
            <section
              className="landing-hero-access"
              aria-labelledby="landing-access-title"
            >
              <h2 id="landing-access-title">{t("landing.accessTitle")}</h2>
              <p>{t("landing.accessBody")}</p>
              <button className="button landing-sign-in" onClick={signIn}>
                {t("landing.signInCta")}
              </button>
            </section>
          </div>
        </section>

        <ScrollWiden className="platform-story-wrap">
          <section
            id="how-carelink-works"
            className="platform-story"
            aria-labelledby="landing-story-title"
            tabIndex={-1}
          >
            <div className="landing-story-content">
              <h2 id="landing-story-title">{t("landing.storyTitle")}</h2>
              <div className="story-steps">
                <article>
                  <h3>{t("landing.step1Title")}</h3>
                  <p>{t("landing.step1Body")}</p>
                </article>
                <article>
                  <h3>{t("landing.step2Title")}</h3>
                  <p>{t("landing.step2Body")}</p>
                </article>
                <article>
                  <h3>{t("landing.step3Title")}</h3>
                  <p>{t("landing.step3Body")}</p>
                </article>
              </div>
              <a className="button landing-explore" href="#hospital-network">
                {t("landing.exploreHospitals")}{" "}
                <span aria-hidden="true">↓</span>
              </a>
            </div>
          </section>
        </ScrollWiden>

        <section
          id="hospital-network"
          className="landing-hospitals"
          aria-labelledby="landing-hospitals-title"
          tabIndex={-1}
        >
          <header className="landing-network-heading">
            <div>
              <h2 id="landing-hospitals-title">{t("landing.networkTitle")}</h2>
              <p className="muted">{t("landing.networkSubtitle")}</p>
            </div>
            <dl className="landing-network-count">
              <div>
                <dt>{t("landing.connectedHospitals")}</dt>
                <dd>
                  <ScrollCount value={hospitals.length} />
                </dd>
              </div>
            </dl>
          </header>
          <div className="landing-hospital-grid">
            {hospitalError && <p role="alert">{hospitalError}</p>}
            {hospitals.map((hospital) => {
              const sources = hospitalImageSources(hospital.imageUrl);
              return (
                <article
                  key={hospital.id}
                  className="landing-hospital"
                  data-hospital={hospital.id}
                >
                  <picture>
                    {sources.avif && (
                      <source
                        type="image/avif"
                        srcSet={sources.avif}
                        sizes="(max-width: 540px) 100vw, (max-width: 850px) 50vw, 360px"
                      />
                    )}
                    {sources.webp && (
                      <source
                        type="image/webp"
                        srcSet={sources.webp}
                        sizes="(max-width: 540px) 100vw, (max-width: 850px) 50vw, 360px"
                      />
                    )}
                    <img
                      src={sources.fallback}
                      alt=""
                      loading="lazy"
                      decoding="async"
                      width={768}
                      height={512}
                    />
                  </picture>
                  <div className="landing-hospital-details">
                    <h3>{hospital.name}</h3>
                    <p>{hospital.place}</p>
                    <p>{hospital.focus}</p>
                  </div>
                </article>
              );
            })}
          </div>
          <div className="landing-care-totals" aria-live="polite">
            {data ? (
              <dl>
                <div>
                  <dt>{t("landing.patientsConsulted")}</dt>
                  <dd>
                    <ScrollCount value={data.patientsConsulted} />
                  </dd>
                </div>
                <div>
                  <dt>{t("landing.completedConsultations")}</dt>
                  <dd>
                    <ScrollCount value={data.completedConsultations} />
                  </dd>
                </div>
              </dl>
            ) : (
              <p>
                {error
                  ? t("landing.totalsUnavailable")
                  : t("landing.totalsLoading")}
              </p>
            )}
          </div>
        </section>

        <section
          className="landing-hospitals"
          aria-labelledby="featured-doctors-title"
        >
          <div className="landing-network-heading">
            <div>
              <h2 id="featured-doctors-title">{t("landing.featuredTitle")}</h2>
              <p>{t("landing.featuredSubtitle")}</p>
            </div>
          </div>
          {featured.error ? (
            <p role="alert">{featured.error}</p>
          ) : featured.data?.content.length ? (
            <div className="landing-hospital-grid">
              {featured.data.content.map((doctor) => (
                <article
                  className="landing-hospital"
                  key={doctor.membershipId ?? doctor.id}
                >
                  <div className="landing-hospital-details">
                    <h3>Dr. {doctor.name}</h3>
                    <p>{doctor.specialty}</p>
                    <p>{doctor.hospital ?? t("app.name")}</p>
                    <Link
                      className="button landing-explore"
                      to={`/doctors/${doctor.id}${doctor.membershipId ? `?membershipId=${doctor.membershipId}` : ""}`}
                    >
                      {t("landing.viewProfile")}
                    </Link>
                  </div>
                </article>
              ))}
            </div>
          ) : (
            <p>
              {featured.isLoading
                ? t("landing.loadingDoctors")
                : t("landing.noDoctors")}
            </p>
          )}
          <Link className="button landing-explore" to="/doctors">
            {t("landing.exploreDoctors")}
          </Link>
        </section>
        <aside
          className="landing-verification"
          aria-labelledby="landing-verification-title"
        >
          <div>
            <h2 id="landing-verification-title">{t("landing.privacyTitle")}</h2>
            <p>{t("landing.privacyBody")}</p>
          </div>
          <Link className="button landing-explore" to="/privacy">
            {t("landing.privacyCta")}
          </Link>
        </aside>
        <section
          className="landing-hospitals landing-faq"
          aria-labelledby="faq-title"
        >
          <h2 id="faq-title">{t("landing.faqTitle")}</h2>
          <details>
            <summary>{t("landing.faq1Q")}</summary>
            <p>{t("landing.faq1A")}</p>
          </details>
          <details>
            <summary>{t("landing.faq2Q")}</summary>
            <p>{t("landing.faq2A")}</p>
          </details>
          <details>
            <summary>{t("landing.faq3Q")}</summary>
            <p>{t("landing.faq3A")}</p>
          </details>
          <details>
            <summary>{t("landing.faq4Q")}</summary>
            <p>{t("landing.faq4A")}</p>
          </details>
        </section>
      </main>

      <footer className="landing-footer" id="contact">
        <div className="landing-footer-inner">
          <div>
            <p className="landing-footer-brand">CareLink.com</p>
            <nav aria-label={t("nav.footer")}>
              <a href="#how-carelink-works">{t("landing.howItWorksLink")}</a>
              <Link to="/hospitals">{t("nav.hospitals")}</Link>
              <Link to="/terms">{t("landing.terms")}</Link>
              <Link to="/privacy">{t("landing.privacy")}</Link>
            </nav>
          </div>
          <section aria-labelledby="landing-contact-title">
            <h2 id="landing-contact-title">{t("landing.contactTitle")}</h2>
            <p>{t("landing.contactBody")}</p>
            <button className="text-button" onClick={signIn}>
              {t("landing.contactCta")}
            </button>
            {contactEmail && (
              <p>
                <a href={`mailto:${contactEmail}`}>{contactEmail}</a>
              </p>
            )}
          </section>
        </div>
      </footer>
    </div>
  );
}
