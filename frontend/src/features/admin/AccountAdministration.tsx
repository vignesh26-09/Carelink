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
import { formatCurrency } from "../../lib/format";

const fee = { format: (value: number) => formatCurrency(value, "INR") };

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
