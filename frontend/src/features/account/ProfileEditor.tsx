import type { Api } from "../../lib/api";
import {
  errorMessage,
  formValues,
  type Profile,
  type Refresh,
  type FormEvent,
} from "../../lib/types";
import { useState } from "react";
import PatientDetailsFields from "../auth/PatientDetailsFields";

export async function downloadCertificate(api: Api, endpoint: string) {
  const blob = await api(endpoint, { asBlob: true });
  const extension =
    (
      {
        "application/pdf": "pdf",
        "image/jpeg": "jpg",
        "image/png": "png",
      } as Record<string, string>
    )[blob.type] || "download";
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = `doctor-certificate.${extension}`;
  link.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export default function ProfileEditor({
  profile,
  api,
  refresh,
}: {
  profile: Profile;
  api: Api;
  refresh: Refresh;
}) {
  const doctor = profile.role === "DOCTOR";
  const administrator = profile.role === "CLINIC_ADMIN";
  const profilePath = administrator
    ? "administrator"
    : doctor
      ? "doctor"
      : "patient";
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [status, setStatus] = useState("");

  async function run(action: () => Promise<unknown>, success: string) {
    setBusy(true);
    setError("");
    setStatus("");
    try {
      await action();
      setStatus(success);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }

  function save(event: FormEvent) {
    event.preventDefault();
    const values = formValues(event.currentTarget);
    if (doctor) {
      values.yearsOfExperience = Number(values.yearsOfExperience);
      values.consultationFee = Number(values.consultationFee);
    }
    return run(async () => {
      await api(`/api/profile/${profilePath}`, {
        method: "PUT",
        body: JSON.stringify(values),
      });
      await refresh();
      setEditing(false);
    }, "Profile details saved.");
  }

  function upload(event: FormEvent) {
    event.preventDefault();
    const form = event.currentTarget;
    const body = new FormData(form);
    const file = body.get("file");
    if (!(file instanceof File) || !file.size || file.size > 5 * 1024 * 1024) {
      setError("Choose a PDF, JPEG, or PNG file up to 5 MB.");
      return;
    }
    return run(async () => {
      await api("/api/profile/doctor/certificate", { method: "PUT", body });
      form.reset();
      await refresh();
    }, "Certificate saved.");
  }

  return (
    <div className="workspace-profile-actions">
      {!editing && (
        <button
          className="outline"
          type="button"
          onClick={() => setEditing(true)}
        >
          Edit profile details
        </button>
      )}
      {editing && (
        <form className="workspace-fields" onSubmit={save}>
          <label>
            Full name
            <input
              name="fullName"
              autoComplete="name"
              maxLength={100}
              required
              defaultValue={
                administrator && profile.fullName === "Clinic administrator"
                  ? ""
                  : profile.fullName
              }
            />
          </label>
          <label>
            Contact number
            <input
              name="contactNumber"
              type="tel"
              autoComplete="tel"
              maxLength={32}
              defaultValue={profile.contactNumber ?? ""}
            />
          </label>
          {(doctor || administrator) && (
            <label>
              Qualification
              <input
                name="qualification"
                maxLength={160}
                defaultValue={profile.qualification ?? ""}
              />
            </label>
          )}
          {doctor ? (
            <>
              <label>
                Specialization
                <input
                  name="specialization"
                  required
                  maxLength={120}
                  defaultValue={profile.specialization}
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
                  defaultValue={profile.yearsOfExperience}
                />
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
                  defaultValue={profile.consultationFee}
                />
              </label>
              <label>
                Medical registration number
                <input
                  name="registrationNumber"
                  maxLength={100}
                  defaultValue={profile.registrationNumber ?? ""}
                />
              </label>
            </>
          ) : (
            !administrator && (
              <PatientDetailsFields
                bloodGroup={profile.bloodGroup}
                emergencyContact={profile.emergencyContact}
              />
            )
          )}
          <div className="actions">
            <button className="button" disabled={busy}>
              Save details
            </button>
            <button
              className="text-button"
              type="button"
              disabled={busy}
              onClick={() => setEditing(false)}
            >
              Cancel
            </button>
          </div>
        </form>
      )}
      {doctor && (
        <section className="workspace-certificate">
          <h3>Medical certificate</h3>
          <p className="muted">
            Upload a PDF, JPEG, or PNG up to 5 MB for your application review.
          </p>
          <form onSubmit={upload}>
            <label>
              Certificate file
              <input
                type="file"
                name="file"
                accept=".pdf,.png,.jpg,.jpeg"
                required
              />
            </label>
            <div className="actions">
              <button className="button" disabled={busy}>
                {profile.certificateUploaded
                  ? "Replace certificate"
                  : "Upload certificate"}
              </button>
              {profile.certificateUploaded && (
                <button
                  className="text-button"
                  type="button"
                  disabled={busy}
                  onClick={() =>
                    run(
                      () =>
                        downloadCertificate(
                          api,
                          "/api/profile/doctor/certificate",
                        ),
                      "Certificate downloaded.",
                    )
                  }
                >
                  Download certificate
                </button>
              )}
            </div>
          </form>
        </section>
      )}
      {status && <p role="status">{status}</p>}
      {error && (
        <p className="form-message" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
