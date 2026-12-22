import { useEffect } from "react";
import { Select, Checkbox, FileUpload } from "../../components/ui/Controls";
import {
  Card,
  Stepper,
  StatusPill,
  ErrorState,
  Pagination,
} from "../../components/ui/Surfaces";
import {
  useResourcePage,
  ResourcePage,
  saveBlob,
} from "../../components/ui/ResourceScreen";
import { money, date } from "../../components/ui/WorkspaceDetails";
import { toDoctor } from "../../lib/doctors";
import type { Schemas } from "../../lib/types";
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

export function BookingById({
  id,
  membershipId,
  api,
  done,
}: {
  id: string;
  membershipId?: string;
  api: Api;
  done: (id: string) => void;
}) {
  const query = useCareQuery(
    ["directory", "doctor", id, membershipId],
    (signal) =>
      api<Schemas["PublicDoctorSummary"]>(
        `/api/v1/doctors/${id}${membershipId ? `?membershipId=${membershipId}` : ""}`,
        { signal },
      ),
  );
  const doctor = query.data ? toDoctor(query.data) : null;
  if (query.isLoading)
    return (
      <main className="page" id="main-content">
        <Skeleton label="Loading doctor" />
      </main>
    );
  if (query.error || !doctor)
    return (
      <main className="page" id="main-content">
        <ErrorState
          message={query.error || "Doctor unavailable."}
          retry={query.refresh}
        />
      </main>
    );
  return <Booking doctor={doctor} api={api} done={done} />;
}
export function Booking({
  doctor,
  api,
  done,
}: {
  doctor: Doctor;
  api: Api;
  done: (id: string) => void;
}) {
  const [error, setError] = useState(""),
    [busy, setBusy] = useState(false),
    [selectedSlot, setSelectedSlot] = useState(""),
    [stage, setStage] = useState(0),
    [reason, setReason] = useState(""),
    [dependentId, setDependentId] = useState(""),
    [mode, setMode] = useState(doctor.modes?.[0] ?? "IN_PERSON"),
    [attachments, setAttachments] = useState<string[]>([]),
    [reviewSlot, setReviewSlot] = useState<PublicSlot | null>(null),
    [expiry, setExpiry] = useState(""),
    [appointment, setAppointment] = useState(""),
    [key, setKey] = useState("");
  const [now, setNow] = useState(Date.now());
  useEffect(() => {
    if (stage !== 1) return;
    const interval = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(interval);
  }, [stage]);
  const params: Record<string, string> = {};
  if (doctor.membershipId) params.membershipId = doctor.membershipId;
  const slots = useResourcePage<PublicSlot>(
    api,
    `/api/v1/doctors/${doctor.publicId}/slots`,
    ["slots", doctor.id],
    params,
    stage === 0,
    24,
  );
  const dependents = useResourcePage<Schemas["Dependent"]>(
    api,
    "/api/v1/patient/dependents",
    ["dependents", "booking"],
    {},
    stage === 0,
    20,
  );
  const docs = useResourcePage<Schemas["Document"]>(
    api,
    "/api/v1/patient/documents",
    ["records", "booking"],
    {},
    stage === 0,
    10,
  );
  const policy = useCareQuery(["appointments", "policy"], (signal) =>
    api<Schemas["Policy"]>("/api/v1/appointments/cancellation-policy", {
      signal,
    }),
  );
  async function review(event: FormEvent) {
    event.preventDefault();
    const selected = slots.items.find((row) => row.id === selectedSlot);
    if (!selected) return;
    setBusy(true);
    setError("");
    try {
      const hold = await api<Schemas["Hold"]>(
        `/api/v1/slots/${selected.id}/hold`,
        { method: "POST" },
      );
      setReviewSlot(selected);
      setExpiry(hold.expiresAt ?? "");
      setNow(Date.now());
      setKey(
        Array.from(crypto.getRandomValues(new Uint8Array(16)), (value) =>
          value.toString(16).padStart(2, "0"),
        ).join(""),
      );
      setStage(1);
    } catch (e) {
      setError(errorMessage(e));
      await slots.refresh();
    } finally {
      setBusy(false);
    }
  }
  async function back() {
    setBusy(true);
    setError("");
    try {
      if (reviewSlot)
        await api(`/api/v1/slots/${reviewSlot.id}/hold`, { method: "DELETE" });
      setStage(0);
      setSelectedSlot("");
      await slots.refresh();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function confirm() {
    if (!reviewSlot) return;
    setBusy(true);
    setError("");
    try {
      const result = await api<Schemas["Mutation"]>("/api/v1/appointments", {
        method: "POST",
        headers: { "Idempotency-Key": key },
        body: JSON.stringify({
          slotId: reviewSlot.id,
          reason,
          dependentId: dependentId || null,
          mode,
          documentIds: attachments,
        }),
      });
      if (!result.id) throw new Error("Appointment confirmation unavailable.");
      setAppointment(result.id);
      setStage(2);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  const remaining = Math.max(
    0,
    Math.ceil((new Date(expiry).getTime() - now) / 1000),
  );
  return (
    <main id="main-content" tabIndex={-1} className="page booking-flow">
      <Card>
        <Stepper
          steps={["Details", "Review", "Confirmation"]}
          current={stage}
        />
        <h1>
          {stage === 2
            ? "Appointment requested"
            : `Book with Dr. ${doctorName(doctor)}`}
        </h1>
        <p>
          {doctor.specialization} · {doctor.hospitalName} ·{" "}
          {money(doctor.consultationFee)}
        </p>
        {error && <ErrorState message={error} />}
        {stage === 0 && (
          <form className="resource-form" onSubmit={review}>
            <ResourcePage query={slots} empty="No available times.">
              {(rows) => (
                <SlotPicker
                  slots={rows}
                  value={selectedSlot}
                  onChange={setSelectedSlot}
                  required
                />
              )}
            </ResourcePage>
            <Select
              label="Visit for"
              value={dependentId}
              onChange={(event) => setDependentId(event.target.value)}
            >
              <option value="">Myself</option>
              {dependents.items.map((row) => (
                <option key={row.id} value={row.id}>
                  {row.fullName}
                </option>
              ))}
            </Select>
            {dependents.error && (
              <ErrorState
                message={dependents.error}
                retry={dependents.refresh}
              />
            )}
            {dependents.pages > 1 && (
              <Pagination
                page={dependents.page}
                pages={dependents.pages}
                onChange={dependents.setPage}
              />
            )}
            <Select
              label="Visit mode"
              value={mode}
              onChange={(event) => setMode(event.target.value)}
            >
              {(doctor.modes ?? ["IN_PERSON"]).map((value) => (
                <option key={value} value={value}>
                  {value === "VIDEO" ? "Video" : "In person"}
                </option>
              ))}
            </Select>
            <Textarea
              label="What would you like help with?"
              value={reason}
              onChange={(event) => setReason(event.target.value)}
              required
              maxLength={255}
            />
            <fieldset>
              <legend>Attachments (optional, up to five)</legend>
              <ResourcePage query={docs} empty="No saved documents.">
                {(rows) =>
                  rows
                    .filter((row) => row.id)
                    .map((row) => (
                      <Checkbox
                        key={row.id}
                        label={`${row.kind?.replaceAll("_", " ")} (${Math.ceil((row.size ?? 0) / 1024)} KB)`}
                        checked={attachments.includes(row.id!)}
                        disabled={
                          attachments.length >= 5 &&
                          !attachments.includes(row.id!)
                        }
                        onChange={(event) =>
                          setAttachments((current) =>
                            event.target.checked
                              ? [...current, row.id!]
                              : current.filter((id) => id !== row.id),
                          )
                        }
                      />
                    ))
                }
              </ResourcePage>
              <FileUpload
                label="Upload an attachment"
                accept=".pdf,.png,.jpg,.jpeg"
                onUpload={async (file, progress) => {
                  const form = new FormData();
                  form.append("kind", "ATTACHMENT");
                  form.append("file", file);
                  const doc = await api<Schemas["Document"]>(
                    "/api/v1/patient/documents",
                    { method: "POST", body: form },
                  );
                  if (doc.id)
                    setAttachments((current) =>
                      current.length < 5 ? [...current, doc.id!] : current,
                    );
                  progress(100);
                  await docs.refresh();
                }}
              />
            </fieldset>
            <Button
              type="submit"
              loading={busy}
              disabled={
                !selectedSlot ||
                !slots.items.some((row) => row.id === selectedSlot)
              }
            >
              Review appointment
            </Button>
          </form>
        )}
        {stage === 1 && reviewSlot && (
          <>
            <h2>Review your appointment</h2>
            <dl className="booking-summary">
              <div>
                <dt>Date and time</dt>
                <dd>{date(reviewSlot.startsAt)}</dd>
              </div>
              <div>
                <dt>Visit mode</dt>
                <dd>{mode.replaceAll("_", " ")}</dd>
              </div>
              <div>
                <dt>Consultation fee</dt>
                <dd>{money(doctor.consultationFee)}</dd>
              </div>
              <div>
                <dt>Reason</dt>
                <dd>{reason}</dd>
              </div>
              <div>
                <dt>Attachments</dt>
                <dd>{attachments.length}</dd>
              </div>
            </dl>
            {policy.data && (
              <p>
                Free cancellation until {policy.data.freeCancellationHours}{" "}
                hours before the visit. Late cancellation fee:{" "}
                {money(policy.data.lateCancellationFee)}.
              </p>
            )}
            <StatusPill status={remaining > 0 ? "HELD" : "EXPIRED"}>
              {remaining > 0
                ? `Time held for ${Math.floor(remaining / 60)}:${String(remaining % 60).padStart(2, "0")}`
                : "Time hold expired"}
            </StatusPill>
            <div className="actions">
              <Button variant="secondary" loading={busy} onClick={back}>
                Change details
              </Button>
              <Button
                loading={busy}
                disabled={remaining <= 0}
                onClick={confirm}
              >
                Confirm appointment
              </Button>
            </div>
          </>
        )}
        {stage === 2 && reviewSlot && (
          <>
            <StatusPill status="REQUESTED" />
            <p>
              Your doctor will confirm the visit. We have recorded your request
              for {date(reviewSlot.startsAt)}.
            </p>
            <div className="actions">
              <Button onClick={() => done(appointment)}>
                View appointment
              </Button>
              <Button
                variant="secondary"
                onClick={() => {
                  const stamp = (value: string) =>
                    new Date(value)
                      .toISOString()
                      .replace(/[-:]/g, "")
                      .split(".")[0] + "Z";
                  saveBlob(
                    new Blob(
                      [
                        [
                          "BEGIN:VCALENDAR",
                          "VERSION:2.0",
                          "PRODID:-//CareLink//Booking//EN",
                          "BEGIN:VEVENT",
                          `UID:${appointment}@carelink.local`,
                          `DTSTAMP:${stamp(new Date().toISOString())}`,
                          `DTSTART:${stamp(reviewSlot.startsAt)}`,
                          `DTEND:${stamp(reviewSlot.endsAt)}`,
                          "SUMMARY:CareLink appointment",
                          "END:VEVENT",
                          "END:VCALENDAR",
                        ].join("\r\n"),
                      ],
                      { type: "text/calendar" },
                    ),
                    "carelink-appointment.ics",
                  );
                }}
              >
                Add to calendar
              </Button>
            </div>
          </>
        )}
      </Card>
    </main>
  );
}
