import { Button, SlotPicker, Textarea } from "../../components/ui/Controls";
import { Skeleton, EmptyState } from "../../components/ui/Surfaces";
import { hospitalImage } from "../../lib/hospitals";
import { useState } from "react";
import type { Api } from "../../lib/api";
import { useCareQuery } from "../../lib/query";
import {
  errorMessage,
  type Doctor,
  type Hospital,
  type PublicSlot,
  type Page,
  type FormEvent,
  type Refresh,
} from "../../lib/types";
import { ErrorMessage } from "../../components/ui/Feedback";
import FlipCard from "../../components/ui/FlipCard";
const doctorName = (doctor: Doctor) => doctor.fullName || "CareLink specialist";

export function DoctorList({
  doctors,
  error,
  retry,
  book,
  canBook = true,
  requiresSignIn = false,
}: {
  doctors: Doctor[];
  error: string;
  retry: Refresh;
  book: (doctor: Doctor) => void;
  canBook?: boolean;
  requiresSignIn?: boolean;
}) {
  return (
    <>
      <ErrorMessage message={error} retry={retry} />
      <div className="doctor-grid">
        {doctors.map((d) => (
          <FlipCard
            key={d.id}
            label={`Dr. ${doctorName(d)}`}
            front={
              <>
                <SpecialtyVisual specialty={d.specialization} />
                <div className="doctor-card-copy">
                  <p className="specialty">{d.specialization}</p>
                  <h2>Dr. {doctorName(d)}</h2>
                  {d.demo && <p className="status">Demo doctor</p>}
                  {d.hospitalName && <p>{d.hospitalName}</p>}
                  <p>{d.yearsOfExperience ?? 0} years of experience</p>
                  <p>
                    ₹{Number(d.consultationFee).toLocaleString("en-IN")} per
                    consultation
                  </p>
                </div>
              </>
            }
            back={
              <div className="doctor-card-copy doctor-card-back">
                <p className="specialty">
                  How Dr. {doctorName(d).split(" ")[0]} can help
                </p>
                <h2>{d.specialization} care, with time to listen.</h2>
                <p>
                  Review availability at your selected hospital and choose a
                  time that feels right.
                </p>
                {canBook && (
                  <button className="button" onClick={() => book(d)}>
                    {requiresSignIn ? "Sign in to book" : "See available times"}
                  </button>
                )}
              </div>
            }
          />
        ))}
      </div>
      {!error && !doctors.length && (
        <div className="empty">
          No doctors are available at this hospital yet. Choose another hospital
          or check back soon.
        </div>
      )}
    </>
  );
}

export function SpecialtyVisual({ specialty }: { specialty: string }) {
  if (specialty === "Cardiology")
    return (
      <div
        className="specialty-visual heart-visual"
        aria-label="Cardiology illustration"
      >
        <svg viewBox="0 0 240 130" aria-hidden="true">
          <path d="M119 106S42 65 42 31c0-22 29-31 45-8 16-23 41-14 42 8 1-22 27-31 43-8 16-23 45-14 45 8 0 34-77 75-98 75Z" />
          <path d="M18 67h49l13-26 18 48 21-36 17 14h84" />
        </svg>
        <span>Heart care</span>
      </div>
    );
  if (specialty === "Dermatology")
    return (
      <div
        className="specialty-visual skin-visual"
        aria-label="Dermatology illustration"
      >
        <svg viewBox="0 0 240 130" aria-hidden="true">
          <path d="M53 99c31-51 69-74 126-67-4 47-32 80-76 83-23 2-42-3-50-16Z" />
          <path d="M81 88c9-25 28-43 57-54M103 100c9-21 25-37 49-47M125 104c8-14 19-25 34-33" />
          <circle cx="166" cy="29" r="9" />
        </svg>
        <span>Skin care</span>
      </div>
    );
  return (
    <div
      className="specialty-visual general-visual"
      aria-label="General medicine illustration"
    >
      <svg viewBox="0 0 240 130" aria-hidden="true">
        <path d="M120 25v80M80 65h80" />
        <circle cx="120" cy="65" r="46" />
        <path d="M48 106c22-13 43-12 61 4M131 110c19-17 40-18 61-4" />
      </svg>
      <span>Everyday care</span>
    </div>
  );
}

export function HospitalPicker({
  hospitals,
  selected,
  choose,
}: {
  hospitals: Hospital[];
  selected: string;
  choose: (id: string) => void;
}) {
  return (
    <main id="main-content" tabIndex={-1} className="page hospital-page">
      <p className="eyebrow">Your local care, your choice</p>
      <h1>Which hospital feels right today?</h1>
      <p className="intro">
        Your hospital appears beside CareLink and keeps your care team clear as
        you book.
      </p>
      <div className="hospital-grid">
        {hospitals.map((h) => (
          <button
            key={h.id}
            className={`hospital-card ${selected === h.id ? "selected" : ""}`}
            onClick={() => choose(h.id)}
          >
            <img
              className="hospital-card-image"
              src={hospitalImage(h)}
              alt=""
              width={768}
              height={512}
            />
            <strong>{h.name}</strong>
            <small>{h.place}</small>
            <p>{h.focus}</p>
            {Object.entries(h.hours).map(([day, hours]) => (
              <small key={day}>
                {day}: {hours}
              </small>
            ))}
            <span>
              {selected === h.id ? "Selected" : "Choose this hospital"} →
            </span>
          </button>
        ))}
      </div>
      <section className="platform-note">
        <p className="eyebrow">For hospital teams</p>
        <h2>One CareLink platform, independent hospital workspaces.</h2>
        <p>
          A platform administrator can give each hospital its own administrator,
          who manages that hospital’s doctors, schedules and local patient care.
        </p>
      </section>
    </main>
  );
}

export function Booking({
  doctor,
  api,
  done,
}: {
  doctor: Doctor;
  api: Api;
  done: () => void;
}) {
  const [error, setError] = useState(""),
    [busy, setBusy] = useState(false);
  const [selectedSlot, setSelectedSlot] = useState("");
  const params = new URLSearchParams({ size: "100" });
  if (doctor.membershipId) params.set("membershipId", doctor.membershipId);
  const slotQuery = useCareQuery(["slots", doctor.id], (signal) =>
    api<Page<PublicSlot>>(
      `/api/v1/doctors/${doctor.publicId}/slots?${params}`,
      { signal },
    ),
  );
  const slots = slotQuery.data?.content ?? null,
    load = slotQuery.refresh;
  async function submit(e: FormEvent) {
    e.preventDefault();
    const data = Object.fromEntries(new FormData(e.currentTarget));
    setBusy(true);
    try {
      await api("/api/v1/appointments", {
        method: "POST",
        body: JSON.stringify({
          slotId: selectedSlot,
          reason: String(data.reasonForVisit),
          mode: "IN_PERSON",
        }),
      });
      done();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <main id="main-content" tabIndex={-1} className="auth-wrap">
      <section className="auth-card">
        <p className="eyebrow">Your next visit</p>
        <h1>Dr. {doctorName(doctor)}</h1>
        {doctor.demo && <p className="status">Demo appointment</p>}
        <p>
          {doctor.specialization} · ₹{doctor.consultationFee}
        </p>
        <ErrorMessage message={error || slotQuery.error} retry={load} />
        <form onSubmit={submit}>
          {slots === null ? (
            <Skeleton label="Loading appointment times" />
          ) : (
            <SlotPicker
              slots={slots}
              value={selectedSlot}
              onChange={setSelectedSlot}
              required
            />
          )}
          <Textarea
            label="What would you like help with?"
            name="reasonForVisit"
            required
            maxLength={255}
          />
          <Button
            type="submit"
            loading={busy}
            disabled={
              !selectedSlot || !slots?.some((slot) => slot.id === selectedSlot)
            }
          >
            Confirm appointment
          </Button>
        </form>
        {slots?.length === 0 && (
          <EmptyState
            title="No times are available"
            detail="Please choose another doctor or check later."
          />
        )}
      </section>
    </main>
  );
}
