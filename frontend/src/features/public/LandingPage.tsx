import { Link } from "react-router-dom";
import type { Schemas } from "../../lib/types";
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

  const featured = useCareQuery(["directory", "featured"], (signal) =>
    api<{ content: Schemas["PublicDoctorSummary"][] }>(
      "/api/v1/doctors?size=3&sort=name",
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

        <section
          className="landing-hospitals"
          aria-labelledby="featured-doctors-title"
        >
          <div className="landing-network-heading">
            <div>
              <h2 id="featured-doctors-title">Meet the care team</h2>
              <p>Explore doctors available through CareLink.</p>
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
                    <p>{doctor.hospital ?? "CareLink"}</p>
                    <Link
                      className="button landing-explore"
                      to={`/doctors/${doctor.id}${doctor.membershipId ? `?membershipId=${doctor.membershipId}` : ""}`}
                    >
                      View profile
                    </Link>
                  </div>
                </article>
              ))}
            </div>
          ) : (
            <p>
              {featured.isLoading
                ? "Loading doctors..."
                : "No doctors currently listed."}
            </p>
          )}
          <Link className="button landing-explore" to="/doctors">
            Explore all doctors
          </Link>
        </section>
        <aside
          className="landing-verification"
          aria-labelledby="landing-verification-title"
        >
          <div>
            <h2 id="landing-verification-title">Care and privacy</h2>
            <p>
              Doctor applications are reviewed by their hospital's
              administrator. Patient records and appointment details are
              protected by account permissions.
            </p>
          </div>
          <Link className="button landing-explore" to="/privacy">
            Privacy information
          </Link>
        </aside>
        <section
          className="landing-hospitals landing-faq"
          aria-labelledby="faq-title"
        >
          <h2 id="faq-title">Frequently asked questions</h2>
          <details>
            <summary>How do I book an appointment?</summary>
            <p>
              Create or sign in to your patient account, find a doctor and
              choose an available time.
            </p>
          </details>
          <details>
            <summary>Can I book for a family member?</summary>
            <p>
              Add a dependent to your patient account and select them during
              booking.
            </p>
          </details>
          <details>
            <summary>Can I reschedule a visit?</summary>
            <p>
              Open your appointment to review the cancellation policy and
              eligible alternative times.
            </p>
          </details>
          <details>
            <summary>Where are my prescriptions and invoices?</summary>
            <p>
              They are available in your account after your consultation is
              completed.
            </p>
          </details>
        </section>
      </main>

      <footer className="landing-footer" id="contact">
        <div className="landing-footer-inner">
          <div>
            <p className="landing-footer-brand">CareLink.com</p>
            <nav aria-label="Footer navigation">
              <a href="#how-carelink-works">How it works</a>
              <Link to="/hospitals">Hospitals</Link>
              <Link to="/terms">Terms</Link>
              <Link to="/privacy">Privacy</Link>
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
