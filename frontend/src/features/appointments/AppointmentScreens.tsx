import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import type { Api } from "../../lib/api";
import type { Profile, Schemas, PublicSlot } from "../../lib/types";
import { errorMessage } from "../../lib/types";
import { useCareQuery } from "../../lib/query";
import { Button, SlotPicker, Textarea } from "../../components/ui/Controls";
import {
  Card,
  ConfirmDialog,
  ErrorState,
  StatusPill,
  EmptyState,
  Stepper,
  DataTable,
  Dialog,
  Skeleton,
} from "../../components/ui/Surfaces";
import {
  ActionFeedback,
  ResourcePage,
  ScreenHeading,
  ScreenState,
  download,
  useAction,
  useResourcePage,
} from "../../components/ui/ResourceScreen";
import { CarePlan } from "./Visits";
import { money, date } from "../../components/ui/WorkspaceDetails";
type Visit = Schemas["VersionedAppointment"];
const active = new Set([
  "REQUESTED",
  "PENDING",
  "CONFIRMED",
  "CHECKED_IN",
  "IN_PROGRESS",
]);
export function AppointmentScreens({
  api,
  profile,
  initialFilter = "ALL",
  demo = false,
}: {
  api: Api;
  profile: Profile;
  initialFilter?: string;
  demo?: boolean;
}) {
  const { itemId } = useParams();
  const navigate = useNavigate();
  const [filter, setFilter] = useState(
    initialFilter === "PENDING" ? "REQUESTED" : initialFilter,
  );
  const query = useResourcePage<Visit>(
    api,
    "/api/v1/appointments",
    ["appointments"],
    {},
    !itemId,
  );
  if (itemId)
    return (
      <AppointmentDetail api={api} profile={profile} id={itemId} demo={demo} />
    );
  return (
    <>
      <ScreenHeading
        title={profile.role === "PATIENT" ? "My appointments" : "Appointments"}
        description="Review upcoming visits and previous appointments."
      />
      <div className="filter-tabs">
        {[
          ["ALL", "All"],
          ["UPCOMING", "Upcoming"],
          ["PAST", "Past"],
          ["REQUESTED", "Pending"],
        ].map(([id, label]) => (
          <Button
            key={id}
            variant={filter === id ? "primary" : "secondary"}
            aria-pressed={filter === id}
            onClick={() => setFilter(id)}
          >
            {label}
          </Button>
        ))}
      </div>
      <ResourcePage query={query} empty="No appointments yet.">
        {(rows) => {
          const visible = rows.filter(
            (row) =>
              filter === "ALL" ||
              (filter === "UPCOMING" && active.has(row.status ?? "")) ||
              (filter === "PAST" && !active.has(row.status ?? "")) ||
              row.status === filter,
          );
          return visible.length ? (
            <div className="resource-list">
              {visible.map((row) => (
                <Card key={row.id}>
                  <div className="section-head">
                    <div>
                      <h3>
                        {profile.role === "PATIENT"
                          ? `Dr. ${row.doctorName}`
                          : row.patientName}
                      </h3>
                      <p>
                        {date(row.startsAt)}{" "}
                        {row.dependentName && ` ? ${row.dependentName}`}
                      </p>
                    </div>
                    <StatusPill status={row.status ?? "REQUESTED"} />
                  </div>
                  <p>{row.mode?.replaceAll("_", " ")}</p>
                  <Button
                    variant="secondary"
                    onClick={() => navigate(`/workspace/bookings/${row.id}`)}
                  >
                    View appointment
                  </Button>
                </Card>
              ))}
            </div>
          ) : (
            <EmptyState title="No matching visits on this page" />
          );
        }}
      </ResourcePage>
    </>
  );
}
function AppointmentDetail({
  api,
  profile,
  id,
  demo,
}: {
  api: Api;
  profile: Profile;
  id: string;
  demo: boolean;
}) {
  const navigate = useNavigate();
  const query = useCareQuery(["appointments", id], (signal) =>
    api<Visit>(`/api/v1/appointments/${id}`, { signal }),
  );
  const action = useAction(api, query.refresh);
  const [cancel, setCancel] = useState(false),
    [reschedule, setReschedule] = useState(false),
    [reason, setReason] = useState(""),
    [slot, setSlot] = useState("");
  const patient = profile.role === "PATIENT",
    doctor = profile.role === "DOCTOR",
    staff = profile.role === "STAFF";
  const row = query.data;
  const policy = useCareQuery(
    ["appointments", "policy"],
    (signal) =>
      api<Schemas["Policy"]>("/api/v1/appointments/cancellation-policy", {
        signal,
      }),
    patient || doctor,
  );
  const replacements = useResourcePage<PublicSlot>(
    api,
    `/api/v1/appointments/${id}/reschedule-slots`,
    ["slots", id],
    {},
    reschedule,
    24,
  );
  const endpoint = `/api/v1/appointments/${id}`;
  async function mutate(name: string, body?: unknown) {
    try {
      const result = await action.run<Schemas["Mutation"]>(
        `${endpoint}/${name}`,
        "POST",
        body,
      );
      setCancel(false);
      setReschedule(false);
      if (name === "reschedule" && result.id)
        navigate(`/workspace/bookings/${result.id}`, { replace: true });
    } catch {
      /* feedback */
    }
  }
  return (
    <>
      <ScreenHeading
        title="Appointment details"
        action={
          <Link className="text-button" to="/workspace/bookings">
            All appointments
          </Link>
        }
      />
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {row && (
          <Card>
            <div className="section-head">
              <div>
                <h2>{patient ? `Dr. ${row.doctorName}` : row.patientName}</h2>
                <p>
                  {date(row.startsAt)} ? {row.mode?.replaceAll("_", " ")}
                </p>
                {row.dependentName && <p>Visit for {row.dependentName}</p>}
              </div>
              <StatusPill status={row.status ?? "REQUESTED"} />
            </div>
            <p>{row.reason}</p>
            {row.fee && <p>Consultation fee {money(row.fee)}</p>}
            <ActionFeedback {...action} />
            {active.has(row.status ?? "") && (
              <Stepper
                steps={[
                  "Requested",
                  "Confirmed",
                  "Checked in",
                  "Consultation",
                  "Complete",
                ]}
                current={Math.max(
                  0,
                  [
                    "REQUESTED",
                    "CONFIRMED",
                    "CHECKED_IN",
                    "IN_PROGRESS",
                    "COMPLETED",
                  ].indexOf(row.status ?? "REQUESTED"),
                )}
              />
            )}
            <div className="actions">
              {doctor &&
                ["REQUESTED", "PENDING"].includes(row.status ?? "") && (
                  <Button
                    loading={action.busy}
                    onClick={() => mutate("confirm")}
                  >
                    Confirm appointment
                  </Button>
                )}
              {(patient || staff) && row.status === "CONFIRMED" && (
                <Button
                  loading={action.busy}
                  onClick={() => mutate("check-in")}
                >
                  Check in
                </Button>
              )}
              {doctor &&
                ["CONFIRMED", "CHECKED_IN"].includes(row.status ?? "") && (
                  <Button loading={action.busy} onClick={() => mutate("start")}>
                    Start consultation
                  </Button>
                )}
              {(patient || doctor) &&
                ["REQUESTED", "PENDING", "CONFIRMED", "CHECKED_IN"].includes(
                  row.status ?? "",
                ) && (
                  <Button
                    variant="danger"
                    onClick={() => {
                      setCancel(true);
                      setReason("");
                    }}
                  >
                    Cancel appointment
                  </Button>
                )}
              {patient &&
                ["REQUESTED", "PENDING", "CONFIRMED"].includes(
                  row.status ?? "",
                ) && (
                  <Button
                    variant="secondary"
                    onClick={() => {
                      setReschedule(true);
                      setReason("");
                      setSlot("");
                    }}
                  >
                    Reschedule
                  </Button>
                )}
              {patient &&
                active.has(row.status ?? "") &&
                row.startsAt &&
                row.endsAt && (
                  <Button variant="ghost" onClick={() => calendar(row)}>
                    Add to calendar
                  </Button>
                )}
            </div>
            {(patient || doctor) && <AttachmentPanel api={api} id={id} />}
            {doctor && row.status === "IN_PROGRESS" && (
              <CarePlan
                fee={Number(row.fee ?? 0)}
                busy={action.busy}
                submit={(body) => void mutate("complete", body)}
              />
            )}
            {row.status === "COMPLETED" && (patient || doctor) && (
              <>
                <ConsultationDetails api={api} id={id} />
                <LedgerInvoice
                  api={api}
                  appointmentId={id}
                  patient={patient}
                  demo={demo}
                />
              </>
            )}
          </Card>
        )}
      </ScreenState>
      <Dialog
        open={cancel}
        onOpenChange={setCancel}
        title="Cancel appointment"
        description={
          policy.data
            ? `Free cancellation until ${policy.data.freeCancellationHours} hours before the visit. Current late cancellation fee: ${money(policy.data.lateCancellationFee)}.`
            : "Review the cancellation policy before confirming."
        }
      >
        <ActionFeedback {...action} />
        <Textarea
          label="Reason for cancellation"
          value={reason}
          onChange={(event) => setReason(event.target.value)}
          maxLength={255}
        />
        <Button
          variant="danger"
          loading={action.busy}
          onClick={() => mutate("cancel", { reason })}
        >
          Confirm cancellation
        </Button>
      </Dialog>
      <Dialog
        open={reschedule}
        onOpenChange={setReschedule}
        title="Reschedule appointment"
        description="Choose another available time with the original care team."
      >
        <ActionFeedback {...action} />
        <ResourcePage
          query={replacements}
          empty="No replacement times available."
        >
          {(rows) => (
            <SlotPicker slots={rows} value={slot} onChange={setSlot} />
          )}
        </ResourcePage>
        <Textarea
          label="Reason (optional)"
          value={reason}
          maxLength={255}
          onChange={(event) => setReason(event.target.value)}
        />
        <Button
          disabled={!slot}
          loading={action.busy}
          onClick={() => mutate("reschedule", { slotId: slot, reason })}
        >
          Confirm new time
        </Button>
      </Dialog>
    </>
  );
}
function calendar(row: Visit) {
  const stamp = (value: string) =>
    new Date(value).toISOString().replaceAll(/[-:]/g, "").split(".")[0] + "Z";
  const text = [
    "BEGIN:VCALENDAR",
    "VERSION:2.0",
    "PRODID:-//CareLink//Appointment//EN",
    "BEGIN:VEVENT",
    `UID:${row.id}@carelink.local`,
    `DTSTAMP:${stamp(new Date().toISOString())}`,
    `DTSTART:${stamp(row.startsAt!)}`,
    `DTEND:${stamp(row.endsAt!)}`,
    "SUMMARY:CareLink appointment",
    "END:VEVENT",
    "END:VCALENDAR",
  ].join("\r\n");
  const url = URL.createObjectURL(new Blob([text], { type: "text/calendar" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = "carelink-appointment.ics";
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
function AttachmentPanel({ api, id }: { api: Api; id: string }) {
  const query = useCareQuery(["appointments", id, "attachments"], (signal) =>
    api<Schemas["Document"][]>(`/api/v1/appointments/${id}/attachments`, {
      signal,
    }),
  );
  const [error, setError] = useState("");
  return (
    <section className="resource-subsection">
      <h3>Visit attachments</h3>
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {query.data?.length ? (
          query.data.map((doc) => (
            <div className="resource-row" key={doc.id}>
              <span>
                {doc.kind?.replaceAll("_", " ")} ?{" "}
                {Math.ceil((doc.size ?? 0) / 1024)} KB
              </span>
              <Button
                variant="secondary"
                onClick={async () => {
                  try {
                    await download(
                      api,
                      `/api/v1/appointments/${id}/attachments/${doc.id}`,
                      `CareLink-attachment.${doc.contentType === "application/pdf" ? "pdf" : doc.contentType === "image/png" ? "png" : "jpg"}`,
                    );
                    setError("");
                  } catch (e) {
                    setError(errorMessage(e));
                  }
                }}
              >
                Download
              </Button>
            </div>
          ))
        ) : (
          <p className="muted">No attachments added.</p>
        )}
      </ScreenState>
      {error && <ErrorState message={error} />}
    </section>
  );
}
export function ConsultationDetails({ api, id }: { api: Api; id: string }) {
  const query = useCareQuery(["appointments", id, "consultation"], (signal) =>
    api<Schemas["ConsultationView"] & { icd10Code?: string }>(
      `/api/v1/appointments/${id}/consultation`,
      { signal },
    ),
  );
  const [error, setError] = useState("");
  return (
    <section className="resource-subsection">
      <h2>Consultation and prescription</h2>
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {query.data && (
          <>
            <h3>Diagnosis</h3>
            <p>{query.data.diagnosis}</p>
            {query.data.icd10Code && <p>ICD-10: {query.data.icd10Code}</p>}
            {query.data.notes && <p>{query.data.notes}</p>}
            {query.data.followUpDate && (
              <p>Follow-up: {query.data.followUpDate}</p>
            )}
            <DataTable
              caption="Prescription items"
              rows={query.data.prescription ?? []}
              columns={[
                {
                  key: "medicine",
                  label: "Medicine",
                  value: (row) => row.medicine ?? "",
                },
                { key: "dose", label: "Dose", value: (row) => row.dose ?? "" },
                {
                  key: "frequency",
                  label: "Frequency",
                  value: (row) => row.frequency ?? "",
                },
                {
                  key: "instructions",
                  label: "Instructions",
                  value: (row) => row.instructions ?? "",
                },
              ]}
              rowKey={(row) =>
                `${row.medicine}-${row.dose}-${row.instructions}`
              }
            />
            <Button
              variant="secondary"
              onClick={async () => {
                try {
                  await download(
                    api,
                    `/api/v1/appointments/${id}/prescription.pdf`,
                    "CareLink-prescription.pdf",
                  );
                } catch (e) {
                  setError(errorMessage(e));
                }
              }}
            >
              Download prescription PDF
            </Button>
            {error && <ErrorState message={error} />}
          </>
        )}
      </ScreenState>
    </section>
  );
}
export function Invoices({
  api,
  profile,
  demo,
}: {
  api: Api;
  profile: Profile;
  demo: boolean;
}) {
  const { itemId } = useParams();
  const query = useResourcePage<Schemas["LedgerInvoiceSummary"]>(
    api,
    "/api/v1/patient/invoices",
    ["billing"],
    {},
    !itemId && profile.role === "PATIENT",
  );
  return (
    <>
      <ScreenHeading title="Invoices and receipts" />
      {itemId ? (
        <>
          <Link className="text-button" to="/workspace/invoices">
            All invoices
          </Link>
          <LedgerInvoice api={api} appointmentId={itemId} patient demo={demo} />
        </>
      ) : (
        <ResourcePage query={query} empty="No invoices issued.">
          {(rows) => (
            <div className="resource-list">
              {rows.map((row) => (
                <Card key={row.id}>
                  <div className="section-head">
                    <h3>{row.number}</h3>
                    <StatusPill status={row.status ?? "ISSUED"} />
                  </div>
                  <p>{money(row.total)}</p>
                  <Link
                    className="outline"
                    to={`/workspace/invoices/${row.appointmentId}`}
                  >
                    View invoice
                  </Link>
                </Card>
              ))}
            </div>
          )}
        </ResourcePage>
      )}
    </>
  );
}
export function LedgerInvoice({
  api,
  appointmentId,
  patient,
  demo,
}: {
  api: Api;
  appointmentId: string;
  patient: boolean;
  demo: boolean;
}) {
  const base = `/api/v1/appointments/${appointmentId}`;
  const query = useCareQuery(["billing", appointmentId], (signal) =>
    api<Schemas["InvoiceDetails"]>(`${base}/invoice`, { signal }),
  );
  const action = useAction(api, query.refresh);
  const [error, setError] = useState("");
  const invoice = query.data?.invoice;
  async function pdf(name: string) {
    try {
      await download(api, `${base}/${name}`, `CareLink-${name}`);
    } catch (e) {
      setError(errorMessage(e));
    }
  }
  return (
    <section className="resource-subsection">
      <h2>Invoice</h2>
      <ActionFeedback {...action} />
      {error && <ErrorState message={error} />}
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {invoice && (
          <Card>
            <div className="section-head">
              <h3>{invoice.number}</h3>
              <StatusPill status={invoice.status ?? "ISSUED"} />
            </div>
            <DataTable
              caption="Invoice lines"
              rows={query.data?.lines ?? []}
              columns={[
                {
                  key: "description",
                  label: "Description",
                  value: (row) => row.description ?? "",
                },
                {
                  key: "quantity",
                  label: "Quantity",
                  value: (row) => row.quantity ?? "",
                },
                {
                  key: "price",
                  label: "Unit price",
                  value: (row) => money(row.unitPrice),
                },
                { key: "tax", label: "Tax", value: (row) => money(row.tax) },
              ]}
              rowKey={(row) =>
                `${row.description}-${row.quantity}-${row.unitPrice}`
              }
            />
            <dl className="invoice-summary">
              <div>
                <dt>Subtotal</dt>
                <dd>{money(query.data?.subtotal)}</dd>
              </div>
              <div>
                <dt>Tax</dt>
                <dd>{money(query.data?.tax)}</dd>
              </div>
              <div className="invoice-total">
                <dt>Total</dt>
                <dd>{money(invoice.total)}</dd>
              </div>
            </dl>
            <div className="actions">
              {patient && invoice.status === "ISSUED" && (
                <Button
                  loading={action.busy}
                  onClick={() =>
                    void action.run(`${base}/accept`, "POST").catch(() => {})
                  }
                >
                  Accept invoice
                </Button>
              )}
              {patient && invoice.status === "ACCEPTED" && demo && (
                <ConfirmDialog
                  title="Simulated payment"
                  description="No real money will be collected."
                  trigger={<Button>Pay {money(invoice.total)} (demo)</Button>}
                  onConfirm={() => action.run(`${base}/demo-pay`, "POST")}
                />
              )}
              <Button variant="secondary" onClick={() => pdf("invoice.pdf")}>
                Download invoice PDF
              </Button>
              {["PAID", "DEMO_PAID"].includes(invoice.status ?? "") && (
                <Button variant="secondary" onClick={() => pdf("receipt.pdf")}>
                  Download receipt PDF
                </Button>
              )}
            </div>
          </Card>
        )}
      </ScreenState>
    </section>
  );
}
