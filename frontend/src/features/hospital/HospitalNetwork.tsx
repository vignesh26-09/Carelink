import { useState } from "react";
import {
  errorMessage,
  formValues,
  type Hospital,
  type FormEvent,
} from "../../lib/types";
import { ErrorBox } from "../../components/ui/WorkspaceDetails";
export default function HospitalNetwork({
  hospitals,
  addHospital,
}: {
  hospitals: Hospital[];
  addHospital: (values: {
    name: string;
    place: string;
    focus: string;
  }) => Promise<void>;
}) {
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      const values = formValues(event.currentTarget);
      await addHospital({
        name: String(values.name),
        place: String(values.place),
        focus: String(values.focus ?? ""),
      });
      setOpen(false);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="network-admin">
      <div className="section-head">
        <h1>Hospital network</h1>
        <button className="button" onClick={() => setOpen((value) => !value)}>
          {open ? "Close form" : "Add hospital"}
        </button>
      </div>
      {open && (
        <form className="workspace-fields" onSubmit={submit}>
          <label>
            Hospital name
            <input name="name" required maxLength={120} />
          </label>
          <label>
            Location
            <input name="place" required maxLength={120} />
          </label>
          <label>
            Care focus
            <input name="focus" maxLength={120} />
          </label>
          <button className="button" disabled={busy}>
            Add to network
          </button>
          <ErrorBox error={error} />
        </form>
      )}
      <div className="hospital-admin-list">
        {hospitals.map((hospital) => (
          <article key={hospital.id}>
            <span aria-hidden="true">✦</span>
            <div>
              <strong>{hospital?.name ?? "CareLink"}</strong>
              <small>
                {hospital.place} · {hospital.focus}
              </small>
            </div>
          </article>
        ))}
      </div>
    </section>
  );
}
