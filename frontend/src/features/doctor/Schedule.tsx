import { useState } from "react";
import type { Api } from "../../lib/api";
import {
  errorMessage,
  type Appointment,
  type Refresh,
  type FormEvent,
  type Slot,
} from "../../lib/types";
import { useCareQuery } from "../../lib/query";
import { ErrorBox, date, labels } from "../../components/ui/WorkspaceDetails";
export default function Schedule({
  api,
  visits,
  refresh,
}: {
  api: Api;
  visits: Appointment[];
  refresh: Refresh;
}) {
  const [error, setError] = useState(""),
    [message, setMessage] = useState(""),
    [busy, setBusy] = useState(false),
    [removing, setRemoving] = useState<number | null>(null);
  const live = useCareQuery(["schedule"], (signal) =>
    api<Slot[]>("/api/schedule/my", { signal }),
  );
  const slots = live.data || [],
    load = live.refresh;
  async function create(e: FormEvent) {
    e.preventDefault();
    const form = e.currentTarget;
    const params = new URLSearchParams(
      Array.from(new FormData(form), ([key, value]) => [key, String(value)]),
    );
    setBusy(true);
    setError("");
    try {
      await api("/api/schedule/slots?" + params, { method: "POST" });
      form.reset();
      setMessage("Availability added.");
      await load();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  async function remove(id: number) {
    setBusy(true);
    setError("");
    try {
      await api("/api/schedule/slots/" + id, { method: "DELETE" });
      setRemoving(null);
      setMessage("Availability removed.");
      await load();
      refresh();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <section>
      <h2>Your availability</h2>
      <ErrorBox error={error || live.error} />
      {message && <p role="status">{message}</p>}
      <form className="schedule-form" onSubmit={create}>
        <label>
          Starts
          <input name="start" type="datetime-local" required />
        </label>
        <label>
          Ends
          <input name="end" type="datetime-local" required />
        </label>
        <button className="button" disabled={busy}>
          Add availability
        </button>
      </form>
      <div className="slot-list">
        {slots
          .filter((s) => !s.withdrawn && new Date(s.endTime) > new Date())
          .map((s) => {
            const visit = visits.find(
              (a) => a.slot.id === s.id && a.status !== "CANCELLED",
            );
            return (
              <article key={s.id} className="slot-item">
                <strong>{date(s.startTime)}</strong>
                <small>Until {date(s.endTime)}</small>
                <span className="status">
                  {visit
                    ? labels[visit.status]
                    : s.booked
                      ? "Booked"
                      : "Available"}
                </span>
                {visit && <span>{visit.patient.fullName}</span>}
                {!s.booked &&
                  (removing === s.id ? (
                    <>
                      <span>Remove this available slot?</span>
                      <button
                        className="text-button"
                        disabled={busy}
                        onClick={() => remove(s.id)}
                      >
                        Confirm removal
                      </button>
                      <button
                        className="text-button"
                        onClick={() => setRemoving(null)}
                      >
                        Keep slot
                      </button>
                    </>
                  ) : (
                    <button
                      className="text-button"
                      onClick={() => setRemoving(s.id)}
                    >
                      Remove slot
                    </button>
                  ))}
              </article>
            );
          })}
      </div>
    </section>
  );
}
