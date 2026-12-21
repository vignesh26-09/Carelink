import type { Api } from "../../lib/api";
import {
  errorMessage,
  type Profile,
  type Hospital,
  type Refresh,
  type ActiveSession,
  type AuthResult,
  type Page,
  type FormEvent,
} from "../../lib/types";
import { useState } from "react";
import ProfileEditor from "./ProfileEditor";

function InfoCard({
  label,
  value,
}: {
  label: string;
  value?: React.ReactNode;
}) {
  return (
    <div className="profile-info">
      <dt>{label}</dt>
      <dd>{value || "Not added"}</dd>
    </div>
  );
}

export default function AccountProfile({
  profile,
  roleLabel,
  hospital,
  api,
  refresh,
  signOut,
}: {
  profile: Profile;
  roleLabel: string;
  hospital: Hospital | null;
  api: Api;
  refresh: Refresh;
  signOut?: () => void | Promise<void>;
}) {
  const [security, setSecurity] = useState(false);
  const patient = profile.role === "PATIENT";
  const doctor = profile.role === "DOCTOR";
  const administrator = profile.role === "CLINIC_ADMIN";
  const fullName =
    administrator && profile.fullName === "Clinic administrator"
      ? ""
      : profile.fullName;
  const name = fullName || "Name not added";
  const heading =
    profile.role === "STAFF"
      ? "Staff details"
      : administrator
        ? "Administrator details"
        : doctor
          ? "Doctor details"
          : "Patient details";
  const initials = fullName?.trim()
    ? fullName
        .trim()
        .split(/\s+/)
        .slice(0, 2)
        .map((word) => word[0].toUpperCase())
        .join("")
    : "CL";
  const assignedHospital = profile.hospitalId
    ? hospital?.name
    : administrator && profile.masterAdmin
      ? "All hospitals"
      : "Unassigned";
  return (
    <section className="profile-card account-profile">
      <div className="account-profile-heading">
        <h1>My profile</h1>
        <span className="account-profile-role">{roleLabel}</span>
      </div>
      <div className="account-profile-identity">
        <span className="account-profile-avatar" aria-hidden="true">
          {initials}
        </span>
        <div>
          <p>{heading}</p>
          <h2>{name}</h2>
          <span>
            {profile.emailVerified === true
              ? "Verified account"
              : profile.emailVerified === false
                ? "Email verification pending"
                : "Account details"}
          </span>
        </div>
      </div>
      <dl className="account-profile-grid">
        <InfoCard label="Email address" value={profile.email} />
        <InfoCard label="Contact number" value={profile.contactNumber} />
        {(doctor || administrator) && (
          <InfoCard label="Qualification" value={profile.qualification} />
        )}
        {(doctor || administrator) && (
          <InfoCard
            label={
              administrator && profile.masterAdmin
                ? "Access"
                : "Assigned hospital"
            }
            value={assignedHospital}
          />
        )}
        {patient && (
          <>
            <InfoCard label="Blood group" value={profile.bloodGroup} />
            <InfoCard
              label="Emergency contact"
              value={profile.emergencyContact}
            />
          </>
        )}
        {doctor && (
          <>
            <InfoCard label="Specialization" value={profile.specialization} />
            <InfoCard
              label="Experience"
              value={
                profile.yearsOfExperience == null
                  ? ""
                  : `${profile.yearsOfExperience} years`
              }
            />
            <InfoCard
              label="Consultation fee"
              value={
                profile.consultationFee == null
                  ? ""
                  : new Intl.NumberFormat("en-IN", {
                      style: "currency",
                      currency: "INR",
                    }).format(profile.consultationFee)
              }
            />
            <InfoCard
              label="Medical registration number"
              value={profile.registrationNumber}
            />
          </>
        )}
      </dl>
      <div className="account-profile-footer">
        {profile.role !== "STAFF" && (
          <ProfileEditor profile={profile} api={api} refresh={refresh} />
        )}
        <button
          className="outline"
          type="button"
          onClick={() => setSecurity(!security)}
        >
          Account security
        </button>
        {signOut && (
          <button
            className="outline workspace-sign-out"
            type="button"
            onClick={signOut}
          >
            Sign out
          </button>
        )}
      </div>
      {security && <SecuritySettings api={api} signOut={signOut} />}
    </section>
  );
}

function SecuritySettings({
  api,
  signOut,
}: {
  api: Api;
  signOut?: () => void | Promise<void>;
}) {
  const [sessions, setSessions] = useState<ActiveSession[] | null>(null);
  const [message, setMessage] = useState("");
  const [setup, setSetup] = useState<AuthResult | null>(null);
  const [codes, setCodes] = useState<string[] | null>(null);
  async function list() {
    try {
      setSessions(
        (await api<Page<ActiveSession>>("/api/v1/auth/sessions?size=100"))
          .content,
      );
      setMessage("");
    } catch (error) {
      setMessage(errorMessage(error));
    }
  }
  async function enroll(event: FormEvent) {
    event.preventDefault();
    const password = new FormData(event.currentTarget).get("password");
    try {
      setSetup(
        await api<AuthResult>("/api/v1/auth/mfa/enrol", {
          method: "POST",
          body: JSON.stringify({ password }),
        }),
      );
      setMessage("");
    } catch (error) {
      setMessage(errorMessage(error));
    }
  }
  async function verify(event: FormEvent) {
    event.preventDefault();
    const code = new FormData(event.currentTarget).get("code");
    try {
      const data = await api<AuthResult>("/api/v1/auth/mfa/verify", {
        method: "POST",
        body: JSON.stringify({ challenge: setup?.mfaChallenge, code }),
      });
      setCodes(data.recoveryCodes ?? null);
      setSetup(null);
      setMessage(
        "Authenticator enabled. Sign in again using your authenticator.",
      );
    } catch (error) {
      setMessage(errorMessage(error));
    }
  }
  async function revoke(id: string) {
    try {
      await api(`/api/v1/auth/sessions/${id}`, { method: "DELETE" });
      await list();
    } catch (error) {
      setMessage(errorMessage(error));
    }
  }
  async function logoutAll() {
    try {
      await api("/api/v1/auth/logout-all", {
        method: "POST",
        headers: { "X-CareLink-CSRF": "1" },
      });
      await signOut?.();
    } catch (error) {
      setMessage(errorMessage(error));
    }
  }
  return (
    <section className="profile-info">
      <h2>Account security</h2>
      <button type="button" className="outline" onClick={list}>
        View active sessions
      </button>
      <form onSubmit={enroll}>
        <label>
          Current password
          <input
            type="password"
            name="password"
            required
            autoComplete="current-password"
          />
        </label>
        <button className="outline">Set up authenticator</button>
      </form>
      {signOut && (
        <button type="button" className="outline" onClick={logoutAll}>
          Sign out of all devices
        </button>
      )}
      {sessions && (
        <ul>
          {sessions.map((session) => (
            <li key={session.id}>
              {session.userAgent || "Device"}{" "}
              <button type="button" onClick={() => revoke(session.id)}>
                Revoke
              </button>
            </li>
          ))}
        </ul>
      )}
      {setup?.mfaSetupKey && (
        <form onSubmit={verify}>
          <p>Add this key to your authenticator app.</p>
          <p>
            <code style={{ overflowWrap: "anywhere" }}>
              {setup.mfaSetupKey}
            </code>
          </p>
          <label>
            Six-digit code
            <input
              name="code"
              required
              pattern="[0-9]{6}"
              autoComplete="one-time-code"
            />
          </label>
          <button className="button">Verify</button>
        </form>
      )}
      {codes && (
        <>
          <p>Save these single-use recovery codes privately.</p>
          <ul>
            {codes.map((code) => (
              <li key={code}>
                <code>{code}</code>
              </li>
            ))}
          </ul>
        </>
      )}
      {message && <p role="status">{message}</p>}
    </section>
  );
}
