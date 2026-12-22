import { StatusPill } from "../../components/ui/Surfaces";
import { useState } from "react";
import type { Api } from "../../lib/api";
import {
  errorMessage,
  type Appointment,
  type Role,
  type Refresh,
  type Medicine,
  type MedicineRow,
  type Invoice as InvoiceData,
  type FormEvent,
} from "../../lib/types";
import {
  ErrorBox,
  date,
  name,
  money,
  labels,
} from "../../components/ui/WorkspaceDetails";
import PrescriptionTable, {
  prescriptionInstructions,
} from "../consultation/PrescriptionTable";
type VisitProps = { role: Role; api: Api; refresh: Refresh; demo?: boolean };
type VisitListProps = VisitProps & {
  visits?: Appointment[] | null;
  compact?: boolean;
  onOpen?: () => void;
};
export function Bookings(props: VisitListProps & { initialFilter: string }) {
  const [filter, setFilter] = useState(props.initialFilter);
  const filtered = props.visits?.filter(
    (a) =>
      filter === "ALL" ||
      (filter === "QUEUE" && ["PENDING", "CONFIRMED"].includes(a.status)) ||
      a.status === filter,
  );
  return (
    <section>
      <h2>Appointment history</h2>
      <div className="filter-tabs">
        {[
          ["ALL", "All"],
          ["PENDING", "Pending"],
          ["QUEUE", "In queue"],
          ["IN_PROGRESS", "In progress"],
          ["COMPLETED", "Completed"],
          ["CANCELLED", "Cancelled"],
        ].map(([key, label]) => (
          <button
            key={key}
            aria-pressed={filter === key}
            onClick={() => setFilter(key)}
          >
            {label}
          </button>
        ))}
      </div>
      <VisitList {...props} visits={filtered} />
    </section>
  );
}
export function VisitList({
  visits,
  compact,
  onOpen,
  ...props
}: VisitListProps) {
  if (!visits) return <p>Loading appointments…</p>;
  if (!visits.length)
    return <p className="empty">No appointments in this view.</p>;
  return (
    <div className="appointment-list">
      {visits.map((visit) =>
        compact ? (
          <article className="workspace-visit" key={visit.id}>
            <div>
              <strong>
                {props.role === "PATIENT"
                  ? "Dr. " + name(visit.doctor)
                  : visit.patient.fullName}
              </strong>
              <small>{date(visit.slot.startTime)}</small>
            </div>
            <StatusPill status={visit.status}>
              {labels[visit.status]}
            </StatusPill>
            <button className="text-button" onClick={onOpen}>
              View appointments
            </button>
          </article>
        ) : (
          <Visit key={visit.id} a={visit} {...props} />
        ),
      )}
    </div>
  );
}
function Visit({
  a,
  role,
  api,
  refresh,
  demo,
}: VisitProps & { a: Appointment }) {
  const [busy, setBusy] = useState(false),
    [error, setError] = useState(""),
    [confirm, setConfirm] = useState(false);
  async function act(path: string, body?: unknown, method = "POST") {
    setBusy(true);
    setError("");
    try {
      await api(path, {
        method,
        ...(body ? { body: JSON.stringify(body) } : {}),
      });
      setConfirm(false);
      refresh();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <article className="visit-card">
      <div className="section-head">
        <div>
          <h3>
            {role === "PATIENT" ? "Dr. " + name(a.doctor) : a.patient.fullName}
          </h3>
          <p>
            Visit #{a.id} · {date(a.slot.startTime)}
          </p>
          <small>
            {role !== "PATIENT" ? "Dr. " + name(a.doctor) + " · " : ""}
            {a.doctor.specialization}
          </small>
        </div>
        <span key={a.status} className="status state-change" role="status">
          {labels[a.status]}
        </span>
      </div>
      <p>{a.reasonForVisit}</p>
      <ErrorBox error={error} />
      {a.diagnosis && (
        <div className="visit-notes">
          <strong>Consultation notes</strong>
          <p>{a.diagnosis}</p>
          {!a.invoice && <p>{a.medications || "No medicines recorded"}</p>}
        </div>
      )}
      <div className="actions">
        {role === "DOCTOR" && a.status === "PENDING" && (
          <button
            disabled={busy}
            className="button"
            onClick={() =>
              act("/api/v1/appointments/" + a.publicId + "/confirm")
            }
          >
            Approve appointment
          </button>
        )}
        {role === "DOCTOR" && a.status === "CONFIRMED" && (
          <button
            disabled={busy}
            className="button"
            onClick={() => act("/api/v1/appointments/" + a.publicId + "/start")}
          >
            Start consultation
          </button>
        )}
        {role !== "CLINIC_ADMIN" &&
          ["PENDING", "CONFIRMED"].includes(a.status) &&
          (confirm ? (
            <>
              <span>Cancel this appointment?</span>
              <button
                className="outline"
                disabled={busy}
                onClick={() =>
                  act("/api/v1/appointments/" + a.publicId + "/cancel", {})
                }
              >
                Yes, cancel
              </button>
              <button className="text-button" onClick={() => setConfirm(false)}>
                Keep appointment
              </button>
            </>
          ) : (
            <button className="text-button" onClick={() => setConfirm(true)}>
              Cancel appointment
            </button>
          ))}
      </div>
      {role === "DOCTOR" && a.status === "IN_PROGRESS" && (
        <CarePlan
          fee={a.consultationFeeSnapshot ?? a.doctor.consultationFee}
          busy={busy}
          submit={(body) =>
            act("/api/v1/appointments/" + a.publicId + "/complete", body)
          }
        />
      )}
      {a.invoice && (
        <Invoice
          a={a}
          role={role}
          busy={busy}
          act={act}
          demo={demo}
          api={api}
        />
      )}
    </article>
  );
}
export function CarePlan({
  fee,
  busy,
  submit,
}: {
  fee: number;
  busy: boolean;
  submit: (body: unknown) => void;
}) {
  const [rows, setRows] = useState<MedicineRow[]>([]),
    [referral, setReferral] = useState(false);
  function send(event: FormEvent) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    const medicines = referral
      ? []
      : rows.map(({ id, ...row }) => ({
          ...row,
          quantity: Number(row.quantity),
          unitPrice: Number(row.unitPrice),
          mealTiming: row.mealTiming || null,
        }));
    submit({
      diagnosis: values.diagnosis,
      medicines,
      inPersonRequired: referral,
      referralNote: values.referralNote || "",
      outcome: values.outcome,
      notes: values.notes || null,
      icd10Code: values.icd10Code || null,
      followUpDate: values.followUpDate || null,
    });
  }
  const total =
    Number(fee) +
    (referral
      ? 0
      : rows.reduce((s, r) => s + Number(r.quantity) * Number(r.unitPrice), 0));
  return (
    <form className="inline-form care-plan" onSubmit={send}>
      <h4>Care plan & prescription</h4>
      <label>
        Diagnosis
        <textarea name="diagnosis" required maxLength={5000} />
      </label>
      <label>
        Clinical notes
        <textarea name="notes" maxLength={5000} />
      </label>
      <label>
        ICD-10 code (optional)
        <input name="icd10Code" maxLength={16} />
      </label>
      <label>
        Follow-up date
        <input
          name="followUpDate"
          type="date"
          min={new Date().toISOString().slice(0, 10)}
        />
      </label>
      <label className="check-label">
        <input
          type="checkbox"
          checked={referral}
          onChange={(e) => setReferral(e.target.checked)}
        />
        In-person check required
      </label>
      {referral ? (
        <label>
          In-person assessment instructions
          <textarea name="referralNote" required maxLength={2000} />
          <small>
            No medicine delivery order will be created for this referral.
          </small>
        </label>
      ) : (
        <PrescriptionTable rows={rows} setRows={setRows} />
      )}
      <label>
        Recorded outcome
        <select name="outcome" defaultValue="NOT_RECORDED">
          <option value="NOT_RECORDED">Not yet assessed</option>
          <option value="FOLLOW_UP">Follow-up needed</option>
          <option value="IMPROVED">Patient improved</option>
          <option value="RECOVERED">Patient reported recovered</option>
        </select>
      </label>
      <div className="invoice-total">
        Doctor fee {money(fee)} · Invoice total {money(total)}
      </div>
      <button className="button" disabled={busy}>
        Complete consultation
      </button>
    </form>
  );
}
function Invoice({
  a,
  role,
  busy,
  act,
  demo,
  api,
}: {
  a: Appointment;
  role: Role;
  busy: boolean;
  act: (path: string, body?: unknown, method?: string) => Promise<void>;
  demo?: boolean;
  api: Api;
}) {
  const [confirm, setConfirm] = useState(false),
    [downloadError, setDownloadError] = useState("");
  if (!a.invoice) return null;
  const inv: InvoiceData = a.invoice;
  const items: Medicine[] = JSON.parse(inv.itemsJson);
  async function download() {
    try {
      const name =
        inv.status === "DEMO_PAID" || inv.status === "PAID"
          ? "receipt.pdf"
          : "invoice.pdf";
      const blob = await api(`/api/v1/appointments/${a.publicId}/${name}`, {
        asBlob: true,
      });
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `CareLink-${name}`;
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (error) {
      setDownloadError(errorMessage(error));
    }
  }
  return (
    <section className="invoice">
      <div className="section-head">
        <h4>Prescription & invoice CL-{inv.id}</h4>
        <StatusPill status={inv.status} />
      </div>
      {inv.inPersonRequired && (
        <div className="referral">
          <strong>In-person check required</strong>
          <p>{inv.referralNote}</p>
          <small>
            Follow your clinician’s instructions. Medicine delivery is not
            available for this referral.
          </small>
        </div>
      )}
      {items.length > 0 ? (
        <div className="table-scroll">
          <table>
            <caption>Prescribed medicines for invoice CL-{inv.id}</caption>
            <thead>
              <tr>
                <th scope="col">Medicine & instructions</th>
                <th scope="col">Quantity</th>
                <th scope="col">Unit price</th>
                <th scope="col">Amount</th>
              </tr>
            </thead>
            <tbody>
              {items.map((m, i) => (
                <tr key={i}>
                  <td>
                    <strong>{m.name}</strong>
                    <small>{prescriptionInstructions(m)}</small>
                  </td>
                  <td>{m.quantity}</td>
                  <td>{money(m.unitPrice)}</td>
                  <td>{money(m.quantity * m.unitPrice)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <p>No medicines prescribed.</p>
      )}
      <dl className="invoice-summary">
        <div>
          <dt>Doctor consultation fee</dt>
          <dd>{money(inv.doctorFee)}</dd>
        </div>
        <div>
          <dt>Medicine charges</dt>
          <dd>{money(inv.medicineTotal)}</dd>
        </div>
        <div className="invoice-total">
          <dt>Total</dt>
          <dd>{money(inv.total)}</dd>
        </div>
      </dl>
      <p className="muted">
        Issued {date(inv.issuedAt)} · Outcome:{" "}
        {inv.outcome.replaceAll("_", " ").toLowerCase()}
      </p>
      {role === "PATIENT" && inv.status === "ISSUED" && (
        <button
          className="button"
          disabled={busy}
          onClick={() => act("/api/v1/appointments/" + a.publicId + "/accept")}
        >
          {items.length
            ? "Accept medicines & invoice"
            : "Accept consultation invoice"}
        </button>
      )}
      {role === "PATIENT" &&
        inv.status === "ACCEPTED" &&
        (demo ? (
          <div className="demo-banner">
            <p>Demo checkout: no real charge or delivery will take place.</p>
            {confirm ? (
              <>
                <button
                  className="button"
                  disabled={busy}
                  onClick={() =>
                    act("/api/v1/appointments/" + a.publicId + "/demo-pay")
                  }
                >
                  Confirm demo payment {money(inv.total)}
                </button>
                <button
                  className="text-button"
                  onClick={() => setConfirm(false)}
                >
                  Go back
                </button>
              </>
            ) : (
              <button className="button" onClick={() => setConfirm(true)}>
                Pay {money(inv.total)} (demo)
              </button>
            )}
          </div>
        ) : (
          <p>Payment checkout is not configured. Contact the clinic.</p>
        ))}
      {inv.status === "DEMO_PAID" && (
        <div className="demo-banner" role="status">
          {inv.deliveryStatus === "DEMO_QUEUED"
            ? "Demo order placed — your medicine delivery is queued. In a live service, your medicines would be delivered soon. No medicine has actually been dispatched."
            : "Demo payment recorded. " +
              (inv.inPersonRequired
                ? "Please attend the in-person assessment."
                : "No medicine delivery is required.")}
        </div>
      )}
      <ErrorBox error={downloadError} />
      <div className="actions">
        <button className="text-button" onClick={download}>
          Download printable PDF
        </button>
      </div>
    </section>
  );
}
