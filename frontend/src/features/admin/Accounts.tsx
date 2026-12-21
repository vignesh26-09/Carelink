import { useState } from "react";
import type { Api } from "../../lib/api";
import {
  errorMessage,
  type Doctor,
  type Refresh,
  type FormEvent,
  type Account,
  type Patient,
} from "../../lib/types";
import { useCareQuery } from "../../lib/query";
import { ErrorBox, name, money } from "../../components/ui/WorkspaceDetails";
export default function Accounts({
  api,
  loadDoctors,
}: {
  api: Api;
  loadDoctors: Refresh;
}) {
  const [error, setError] = useState(""),
    [message, setMessage] = useState(""),
    [pending, setPending] = useState<{
      type: string;
      id: number;
      name: string;
    } | null>(null),
    [busy, setBusy] = useState(false);
  const live = useCareQuery(["accounts", "patients"], (signal) =>
    api<Patient[]>("/api/patients", { signal }),
  );
  const patients = live.data || [],
    load = live.refresh;
  const directory = useCareQuery(["accounts", "doctors"], (signal) =>
    api<(Doctor & { id: number; account: Account })[]>("/api/admin/doctors", {
      signal,
    }),
  );
  const doctors = directory.data || [];
  async function add(e: FormEvent) {
    e.preventDefault();
    const form = e.currentTarget;
    const data = Object.fromEntries(new FormData(form));
    setBusy(true);
    setError("");
    try {
      await api("/api/doctors", {
        method: "POST",
        body: JSON.stringify({
          ...data,
          consultationFee: Number(data.consultationFee),
          yearsOfExperience: Number(data.yearsOfExperience),
        }),
      });
      form.reset();
      await Promise.all([loadDoctors(), directory.refresh()]);
      setMessage("Doctor account created. Share their credentials privately.");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function deactivate() {
    if (!pending) return;
    setBusy(true);
    setError("");
    try {
      await api("/api/" + pending.type + "/" + pending.id, {
        method: "DELETE",
      });
      setPending(null);
      await Promise.all([load(), loadDoctors(), directory.refresh()]);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section>
      <h2>Clinic accounts</h2>
      <ErrorBox error={error || live.error || directory.error} />
      {message && <p role="status">{message}</p>}
      <details className="create-doctor">
        <summary>Add a doctor</summary>
        <form className="inline-form" onSubmit={add}>
          <label>
            Doctor full name
            <input name="fullName" required maxLength={100} />
          </label>
          <label>
            Doctor email
            <input name="email" type="email" required />
          </label>
          <label>
            Initial password
            <input
              name="password"
              type="password"
              required
              minLength={12}
              maxLength={72}
              autoComplete="new-password"
            />
          </label>
          <label>
            Specialization
            <input name="specialization" required />
          </label>
          <label>
            Consultation fee (₹)
            <input
              name="consultationFee"
              type="number"
              min=".01"
              max="100000"
              step=".01"
              required
            />
          </label>
          <label>
            Years of experience
            <input
              name="yearsOfExperience"
              type="number"
              min="0"
              step="1"
              required
            />
          </label>
          <button className="button" disabled={busy}>
            Create doctor account
          </button>
        </form>
      </details>
      {pending && (
        <div className="notice" role="alert">
          Deactivate {pending.name}? History will be retained.
          <button disabled={busy} onClick={deactivate}>
            Confirm deactivation
          </button>
          <button onClick={() => setPending(null)}>Keep active</button>
        </div>
      )}
      <div className="admin-grid">
        <section>
          <h3>Doctors ({doctors.length})</h3>
          {doctors.map((d) => (
            <div className="list-row" key={d.id}>
              <span>
                Dr. {name(d)}
                <small>
                  {d.account.email} · {money(d.consultationFee)}
                </small>
              </span>
              <button
                className="text-button"
                onClick={() =>
                  setPending({ type: "doctors", id: d.id, name: name(d) })
                }
              >
                Deactivate
              </button>
            </div>
          ))}
        </section>
        <section>
          <h3>Patients ({patients.length})</h3>
          {patients.map((p) => (
            <div className="list-row" key={p.id}>
              <span>
                {p.fullName}
                <small>{p.account.email}</small>
              </span>
              {p.account.active ? (
                <button
                  className="text-button"
                  onClick={() =>
                    setPending({ type: "patients", id: p.id, name: p.fullName })
                  }
                >
                  Deactivate
                </button>
              ) : (
                <span className="status">Inactive</span>
              )}
            </div>
          ))}
        </section>
      </div>
    </section>
  );
}
