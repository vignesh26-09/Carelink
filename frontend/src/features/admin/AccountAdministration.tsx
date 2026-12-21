import type { Api } from "../../lib/api";
import {
  errorMessage,
  type Account,
  type DoctorApplication,
  type Hospital,
  type Refresh,
  type FormEvent,
} from "../../lib/types";
import { useState } from "react";
import { useCareQuery } from "../../lib/query";
import { downloadCertificate } from "../account/ProfileEditor";

const fee = new Intl.NumberFormat("en-IN", {
  style: "currency",
  currency: "INR",
});

export function DoctorApplications({
  api,
  loadDoctors,
}: {
  api: Api;
  loadDoctors: Refresh;
}) {
  const applications = useCareQuery(["applications"], (signal) =>
    api<DoctorApplication[]>("/api/admin/doctor-applications", { signal }),
  );
  const [approving, setApproving] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [rejecting, setRejecting] = useState<number | null>(null);
  const [reason, setReason] = useState("");

  async function approve(doctor: DoctorApplication) {
    setApproving(true);
    setError("");
    setNotice("");
    try {
      await api(`/api/admin/doctor-applications/${doctor.id}/approve`, {
        method: "POST",
      });
      setNotice(`${doctor.fullName}'s application was approved.`);
      await Promise.all([applications.refresh(), loadDoctors()]);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setApproving(false);
    }
  }

  async function reject(doctor: DoctorApplication) {
    if (!reason.trim()) return;
    setApproving(true);
    setError("");
    try {
      await api(
        `/api/v1/admin/doctor-applications/${doctor.membershipId}/reject`,
        {
          method: "POST",
          body: JSON.stringify({ reason: reason.trim() }),
        },
      );
      setNotice(`${doctor.fullName}'s application was rejected.`);
      setRejecting(null);
      setReason("");
      await applications.refresh();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setApproving(false);
    }
  }

  return (
    <section className="dashboard-section">
      <h2>Doctor applications</h2>
      {(error || applications.error) && (
        <p className="form-message" role="alert">
          {error || applications.error}
        </p>
      )}
      {notice && <p role="status">{notice}</p>}
      {applications.data?.length === 0 && (
        <p className="muted">No applications are waiting for approval.</p>
      )}
      {applications.data?.map((doctor) => (
        <div className="list-row" key={doctor.id}>
          <span>
            <strong>{doctor.fullName}</strong>
            <small>
              {doctor.account.email} · {doctor.specialization}
            </small>
            <small>
              {doctor.yearsOfExperience} years of experience ·{" "}
              {fee.format(doctor.consultationFee)}
            </small>
            {doctor.registrationNumber && (
              <small>Registration number {doctor.registrationNumber}</small>
            )}
          </span>
          <span className="status">
            {doctor.account.verified
              ? "Email verified"
              : "Waiting for email verification"}
          </span>
          {doctor.certificateUploaded && doctor.account.verified && (
            <button
              className="text-button"
              onClick={async () => {
                setError("");
                try {
                  await downloadCertificate(
                    api,
                    `/api/admin/doctor-applications/${doctor.id}/certificate`,
                  );
                } catch (failure) {
                  setError(errorMessage(failure));
                }
              }}
            >
              Download certificate
            </button>
          )}
          <button
            className="button"
            disabled={
              approving ||
              !doctor.account.verified ||
              (Boolean(doctor.membershipId) && !doctor.certificateUploaded)
            }
            onClick={() => approve(doctor)}
          >
            Approve
          </button>
          {doctor.membershipId &&
            (rejecting === doctor.id ? (
              <>
                <label>
                  Reason for rejection
                  <input
                    value={reason}
                    maxLength={1000}
                    onChange={(e) => setReason(e.target.value)}
                  />
                </label>
                <button
                  className="text-button"
                  disabled={approving || !reason.trim()}
                  onClick={() => reject(doctor)}
                >
                  Confirm rejection
                </button>
                <button
                  className="text-button"
                  onClick={() => {
                    setRejecting(null);
                    setReason("");
                  }}
                >
                  Cancel
                </button>
              </>
            ) : (
              <button
                className="text-button"
                disabled={approving}
                onClick={() => {
                  setRejecting(doctor.id);
                  setReason("");
                }}
              >
                Reject
              </button>
            ))}
        </div>
      ))}
    </section>
  );
}

export function AdministratorAccounts({
  api,
  hospitals,
}: {
  api: Api;
  hospitals: Hospital[];
}) {
  const accounts = useCareQuery(["accounts", "administrators"], (signal) =>
    api<Account[]>("/api/admin/accounts", { signal }),
  );
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  async function update(
    request: () => Promise<unknown>,
    success: string,
    form?: HTMLFormElement,
  ) {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await request();
      form?.reset();
      setNotice(success);
      await accounts.refresh();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }

  function create(event: FormEvent) {
    event.preventDefault();
    const form = event.currentTarget;
    const body = JSON.stringify(Object.fromEntries(new FormData(form)));
    return update(
      () => api("/api/admin/accounts", { method: "POST", body }),
      "Administrator account created.",
      form,
    );
  }

  function assign(event: FormEvent, account: Account) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    return update(
      () =>
        api(`/api/admin/accounts/${account.id}/hospital`, {
          method: "PATCH",
          body: JSON.stringify(values),
        }),
      "Hospital assignment saved.",
    );
  }

  function toggle(account: Account) {
    const active = !account.active;
    return update(
      () =>
        api(`/api/admin/accounts/${account.id}`, {
          method: "PATCH",
          body: JSON.stringify({ active }),
        }),
      active ? "Administrator reactivated." : "Administrator deactivated.",
    );
  }

  return (
    <section>
      <h2>Administrators</h2>
      {(error || accounts.error) && (
        <p className="form-message" role="alert">
          {error || accounts.error}
        </p>
      )}
      {notice && <p role="status">{notice}</p>}
      <details className="create-doctor">
        <summary>Add an administrator</summary>
        <form className="inline-form" onSubmit={create}>
          <label>
            Email address
            <input name="email" type="email" maxLength={254} required />
          </label>
          <label>
            Initial password
            <input
              name="password"
              type="password"
              minLength={12}
              maxLength={72}
              autoComplete="new-password"
              required
            />
          </label>
          <HospitalField hospitals={hospitals} />
          <button className="button" disabled={busy || !hospitals.length}>
            Create hospital administrator
          </button>
        </form>
      </details>
      {accounts.data?.length === 0 && (
        <p className="muted">No additional administrators.</p>
      )}
      {accounts.data?.map((account) => (
        <div className="list-row" key={account.id}>
          <span>
            {account.email}
            <small>
              {hospitals.find((hospital) => hospital.id === account.hospitalId)
                ?.name || "Unassigned platform admin"}
            </small>
          </span>
          <span className="status">
            {account.active ? "Active" : "Inactive"}
          </span>
          <form
            className="hospital-assignment"
            onSubmit={(event) => assign(event, account)}
            key={account.hospitalId ?? "unassigned"}
          >
            <HospitalField hospitals={hospitals} current={account.hospitalId} />
            <button
              className="text-button"
              disabled={busy || !hospitals.length}
            >
              Save assignment
            </button>
          </form>
          <button
            className="text-button"
            disabled={busy}
            onClick={() => toggle(account)}
          >
            {account.active ? "Deactivate" : "Reactivate"}
          </button>
        </div>
      ))}
    </section>
  );
}

function HospitalField({
  hospitals,
  current,
}: {
  hospitals: Hospital[];
  current?: string | null;
}) {
  return (
    <label>
      Hospital
      <select name="hospitalId" defaultValue={current ?? ""} required>
        <option value="">Choose a hospital</option>
        {hospitals.map((hospital) => (
          <option key={hospital.id} value={hospital.id}>
            {hospital.name}
          </option>
        ))}
      </select>
    </label>
  );
}
