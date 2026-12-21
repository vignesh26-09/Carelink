import type { Api } from "../../lib/api";
import type { Hospital } from "../../lib/types";
import { useEffect, useRef, useState } from "react";
import { useCareQuery } from "../../lib/query";
import { hospitalImage } from "../../lib/hospitals";
import ScrollWiden from "../../components/ui/ScrollWiden";
import careGarden from "../../assets/care-garden.jpg";
import "../../styles/public.css";

const formatCount = new Intl.NumberFormat("en-IN");
const contactEmail = import.meta.env.VITE_CARELINK_CONTACT_EMAIL?.trim();

function ScrollCount({ value }: { value: number }) {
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

  return (
    <span ref={counter} aria-label={formatCount.format(value)} role="img">
      <span aria-hidden="true">{formatCount.format(display)}</span>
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
  const { data, error } = useCareQuery(["directory", "impact"], (signal) =>
    api<{ patientsConsulted: number; completedConsultations: number }>(
      "/api/v1/public/impact",
      { signal },
    ),
  );

  return (
    <div className="landing-scene">
      <img
        className="landing-garden"
        src={careGarden}
        alt=""
        width={1600}
        height={900}
        fetchPriority="high"
      />
      <main id="main-content" tabIndex={-1} className="landing-page">
        <section className="landing-hero" aria-labelledby="landing-title">
          <div className="landing-hero-layout">
            <div className="landing-hero-copy">
              <h1 id="landing-title">
                Care that meets you{" "}
                <em className="landing-handwriting">
                  <span>where</span> <span>you</span> <span>are.</span>
                </em>
              </h1>
              <p className="intro">
                Find your care team and keep appointments and follow-up in one
                place.
              </p>
              <a className="button landing-explore" href="#how-carelink-works">
                See how it works <span aria-hidden="true">↓</span>
              </a>
            </div>
            <section
              className="landing-hero-access"
              aria-labelledby="landing-access-title"
            >
              <h2 id="landing-access-title">Book a consultation</h2>
              <p>Sign in to see available times or manage your visits.</p>
              <button className="button landing-sign-in" onClick={signIn}>
                Sign in to CareLink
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
              <h2 id="landing-story-title">How CareLink works</h2>
              <div className="story-steps">
                <article>
                  <h3>Choose your care team</h3>
                  <p>
                    Sign in to explore doctors and see their available
                    appointment times.
                  </p>
                </article>
                <article>
                  <h3>Book a consultation</h3>
                  <p>
                    Pick an available time and check your booking status from
                    your dashboard.
                  </p>
                </article>
                <article>
                  <h3>Follow your care</h3>
                  <p>
                    After your visit, find your consultation notes and any care
                    plan in your account.
                  </p>
                </article>
              </div>
              <a className="button landing-explore" href="#hospital-network">
                Explore hospitals <span aria-hidden="true">↓</span>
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
              <h2 id="landing-hospitals-title">Explore the hospital network</h2>
              <p className="muted">
                Explore the hospitals currently listed in CareLink.
              </p>
            </div>
            <dl className="landing-network-count">
              <div>
                <dt>Connected hospitals</dt>
                <dd>
                  <ScrollCount value={hospitals.length} />
                </dd>
              </div>
            </dl>
          </header>
          <div className="landing-hospital-grid">
            {hospitalError && <p role="alert">{hospitalError}</p>}
            {hospitals.map((hospital) => (
              <article
                key={hospital.id}
                className="landing-hospital"
                data-hospital={hospital.id}
              >
                <img
                  src={hospitalImage(hospital)}
                  alt=""
                  loading="lazy"
                  decoding="async"
                  width={768}
                  height={512}
                />
                <div className="landing-hospital-details">
                  <h3>{hospital.name}</h3>
                  <p>{hospital.place}</p>
                  <p>{hospital.focus}</p>
                </div>
              </article>
            ))}
          </div>
          <div className="landing-care-totals" aria-live="polite">
            {data ? (
              <dl>
                <div>
                  <dt>Patients consulted</dt>
                  <dd>
                    <ScrollCount value={data.patientsConsulted} />
                  </dd>
                </div>
                <div>
                  <dt>Completed consultations</dt>
                  <dd>
                    <ScrollCount value={data.completedConsultations} />
                  </dd>
                </div>
              </dl>
            ) : (
              <p>
                {error
                  ? "Care figures are temporarily unavailable."
                  : "Loading care figures…"}
              </p>
            )}
          </div>
        </section>

        <aside
          className="landing-verification"
          aria-labelledby="landing-verification-title"
        >
          <div>
            <h2 id="landing-verification-title">Clinic verification preview</h2>
            <p>See how a doctor’s profile can show who reviewed it.</p>
          </div>
          <p className="landing-verification-badge">
            <span aria-hidden="true">✓</span> Sample · Reviewed by a clinic
            administrator
          </p>
        </aside>
      </main>

      <footer className="landing-footer" id="contact">
        <div className="landing-footer-inner">
          <div>
            <p className="landing-footer-brand">CareLink.com</p>
            <nav aria-label="Footer navigation">
              <a href="#how-carelink-works">How it works</a>
              <a href="#hospital-network">Hospitals</a>
            </nav>
          </div>
          <section aria-labelledby="landing-contact-title">
            <h2 id="landing-contact-title">Contact</h2>
            <p>
              For appointment or care questions, contact your clinic directly.
            </p>
            <button className="text-button" onClick={signIn}>
              Sign in to see your bookings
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
