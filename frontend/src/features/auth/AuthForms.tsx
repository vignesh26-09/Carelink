import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { useState, useRef } from "react";
import type { Api } from "../../lib/api";
import {
  errorMessage,
  type AuthResult,
  type Hospital,
  type FormEvent,
} from "../../lib/types";
import { ErrorMessage } from "../../components/ui/Feedback";
import PatientDetailsFields from "./PatientDetailsFields";

export function MfaVerification({
  challenge,
  api,
  complete,
  cancel,
}: {
  challenge: AuthResult;
  api: Api;
  complete: (data: AuthResult) => Promise<void>;
  cancel: () => void;
}) {
  const schema = z.object({
    code: z
      .string()
      .trim()
      .min(1, "Enter your authenticator or recovery code.")
      .max(24),
  });
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<z.infer<typeof schema>>({ resolver: zodResolver(schema) });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit({ code }: z.infer<typeof schema>) {
    setBusy(true);
    setError("");
    try {
      const result = await api<AuthResult>("/api/v1/auth/mfa/verify", {
        method: "POST",
        body: JSON.stringify({
          challenge: challenge.mfaChallenge,
          code: code.trim(),
        }),
      });
      await complete(result);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="page">
      <section className="card form-card">
        <h1>
          {challenge.mfaSetupKey
            ? "Set up your authenticator"
            : "Two-step verification"}
        </h1>
        {challenge.mfaSetupKey && (
          <>
            <p>
              Add a time-based account in your authenticator app using this
              setup key.
            </p>
            <p>
              <code style={{ overflowWrap: "anywhere" }}>
                {challenge.mfaSetupKey}
              </code>
            </p>
          </>
        )}
        <form onSubmit={handleSubmit(submit)}>
          <label htmlFor="authenticator-code">
            {challenge.mfaSetupKey
              ? "Six-digit authenticator code"
              : "Authenticator or recovery code"}
          </label>
          <input
            id="authenticator-code"
            autoComplete="one-time-code"
            required
            maxLength={24}
            {...register("code")}
            aria-invalid={Boolean(errors.code)}
            aria-describedby={errors.code ? "authenticator-error" : undefined}
          />
          {errors.code && (
            <p id="authenticator-error" role="alert">
              {errors.code.message}
            </p>
          )}
          {error && <p role="alert">{error}</p>}
          <button className="button" disabled={busy}>
            {busy ? "Verifying?" : "Verify"}
          </button>
          <button type="button" className="outline" onClick={cancel}>
            Cancel
          </button>
        </form>
      </section>
    </main>
  );
}

export function RegistrationForm({
  doctorRegistration = false,
  hospitals = [],
  hospitalError,
  busy,
  error,
  submit,
  switchPage,
  verifyEmail,
  applyAsDoctor,
}: {
  doctorRegistration?: boolean;
  hospitals?: Hospital[];
  hospitalError?: string;
  busy: boolean;
  error: string;
  submit: (event: FormEvent) => void | Promise<void>;
  switchPage: () => void;
  verifyEmail: () => void;
  applyAsDoctor?: () => void;
}) {
  return (
    <main className="auth-wrap">
      <section className="auth-card">
        <p className="eyebrow">Your first step</p>
        <h1>
          {doctorRegistration ? "Apply as a doctor" : "Let’s get to know you."}
        </h1>
        {doctorRegistration && (
          <p>
            Verify your email, then a clinic administrator will review your
            application.
          </p>
        )}
        {error && (
          <p className="form-message" role="alert">
            {error}
          </p>
        )}
        <form onSubmit={submit}>
          <label>
            Full name
            <input
              name="fullName"
              autoComplete="name"
              required
              maxLength={100}
            />
          </label>
          <label>
            Email address
            <input
              name="email"
              type="email"
              autoComplete="username"
              maxLength={254}
              required
            />
          </label>
          <label>
            <span id="auth-password-label">Password</span>
            <input
              name="password"
              type="password"
              autoComplete="new-password"
              aria-labelledby="auth-password-label"
              aria-describedby="auth-password-hint"
              required
              minLength={12}
              maxLength={72}
            />
            <small id="auth-password-hint">Use at least 12 characters.</small>
          </label>
          {!doctorRegistration && <PatientDetailsFields />}
          {doctorRegistration && (
            <>
              <label>
                Hospital
                <select name="hospitalId" required>
                  <option value="">Choose a hospital</option>
                  {hospitals.map((hospital) => (
                    <option key={hospital.id} value={hospital.id}>
                      {hospital.name}
                    </option>
                  ))}
                </select>
              </label>
              {hospitalError && <p role="alert">{hospitalError}</p>}
              <label>
                Specialization
                <input name="specialization" required maxLength={120} />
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
            </>
          )}
          <button
            className="button wide"
            disabled={busy || (doctorRegistration && !hospitals.length)}
          >
            {busy
              ? "Please wait…"
              : doctorRegistration
                ? "Submit application"
                : "Create my account"}
          </button>
        </form>
        <p className="auth-switch">
          <button type="button" disabled={busy} onClick={verifyEmail}>
            Verify an existing registration
          </button>
        </p>
        {applyAsDoctor && (
          <p className="auth-switch">
            <button type="button" onClick={applyAsDoctor}>
              Apply as a doctor
            </button>
          </p>
        )}
        <p className="auth-switch">
          Already registered? <button onClick={switchPage}>Sign in</button>
        </p>
      </section>
    </main>
  );
}

export function RegistrationVerification({
  email: initialEmail,
  api,
  back,
  complete,
}: {
  email: string;
  api: Api;
  back: () => void;
  complete: (email: string) => void;
}) {
  const [email, setEmail] = useState(initialEmail);
  const [otp, setOtp] = useState("");
  const [pending, setPending] = useState("");
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const emailField = useRef<HTMLInputElement>(null);

  async function submit(
    action: string,
    payload: { email: string; otp?: string },
  ) {
    setPending(action);
    setMessage("");
    setError("");
    try {
      const data = await api<{ message: string }>("/api/auth/" + action, {
        method: "POST",
        body: JSON.stringify(payload),
      });
      if (action === "verify-otp") complete(email);
      else {
        setOtp("");
        setMessage(data.message);
      }
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending("");
    }
  }

  return (
    <main className="auth-wrap">
      <section className="auth-card">
        <h1>Verify your email</h1>
        <p>
          Enter the six-digit code from CareLink. It expires after 10 minutes.
        </p>
        <ErrorMessage message={error} />
        {message && <p role="status">{message}</p>}
        <form
          onSubmit={(event) => {
            event.preventDefault();
            void submit("verify-otp", { email, otp });
          }}
        >
          <label>
            Email address
            <input
              ref={emailField}
              type="email"
              autoComplete="email"
              maxLength={254}
              value={email}
              readOnly={Boolean(pending)}
              onChange={(event) => setEmail(event.target.value)}
              required
            />
          </label>
          <label>
            Verification code
            <input
              type="text"
              inputMode="numeric"
              autoComplete="one-time-code"
              pattern="[0-9]{6}"
              maxLength={6}
              value={otp}
              readOnly={Boolean(pending)}
              onChange={(event) => setOtp(event.target.value)}
              required
            />
          </label>
          <button className="button wide" disabled={Boolean(pending)}>
            {pending === "verify-otp" ? "Verifying…" : "Verify email"}
          </button>
        </form>
        <p className="auth-switch">
          <button
            type="button"
            disabled={Boolean(pending)}
            onClick={() => {
              if (emailField.current?.reportValidity())
                void submit("resend-otp", { email });
            }}
          >
            {pending === "resend-otp" ? "Sending…" : "Resend code"}
          </button>
          <button type="button" disabled={Boolean(pending)} onClick={back}>
            Back to registration
          </button>
        </p>
      </section>
    </main>
  );
}

export function PasswordResetForm({
  api,
  initialEmail,
  back,
  complete,
}: {
  api: Api;
  initialEmail: string;
  back: () => void;
  complete: (email: string) => void;
}) {
  const [email, setEmail] = useState(initialEmail);
  const [codeRequested, setCodeRequested] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const endpoint = "/api/auth/email-code/reset";

  async function submit(event: FormEvent) {
    event.preventDefault();
    const values = Object.fromEntries(new FormData(event.currentTarget));
    if (codeRequested && values.password !== values.confirmPassword) {
      setError("The passwords must match.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      if (!codeRequested) {
        await api(endpoint + "/request", {
          method: "POST",
          body: JSON.stringify({ email }),
        });
        setCodeRequested(true);
      } else {
        const payload = { email, code: values.code, password: values.password };
        await api(endpoint + "/verify", {
          method: "POST",
          body: JSON.stringify(payload),
        });
        complete(email);
      }
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="auth-wrap">
      <section className="auth-card">
        <h1>Reset your password</h1>
        {codeRequested && (
          <p role="status">
            If an active account exists for {email}, check that inbox for a
            six-digit code. The code expires in 10 minutes.
          </p>
        )}
        <ErrorMessage message={error} />
        <form onSubmit={submit}>
          {codeRequested ? (
            <>
              <label>
                Six-digit code
                <input
                  name="code"
                  type="text"
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  pattern="[0-9]{6}"
                  maxLength={6}
                  required
                />
              </label>
              <label>
                <span id="reset-password-label">New password</span>
                <input
                  name="password"
                  type="password"
                  autoComplete="new-password"
                  minLength={12}
                  maxLength={72}
                  aria-labelledby="reset-password-label"
                  aria-describedby="reset-password-hint"
                  required
                />
                <small id="reset-password-hint">
                  Use at least 12 characters.
                </small>
              </label>
              <label>
                Confirm new password
                <input
                  name="confirmPassword"
                  type="password"
                  autoComplete="new-password"
                  required
                />
              </label>
            </>
          ) : (
            <label>
              Email address
              <input
                type="email"
                autoComplete="username"
                maxLength={254}
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                required
              />
            </label>
          )}
          <button className="button wide" disabled={busy}>
            {busy
              ? "Please wait…"
              : codeRequested
                ? "Reset password"
                : "Send code"}
          </button>
        </form>
        <p className="auth-switch">
          {codeRequested && (
            <button
              disabled={busy}
              onClick={() => {
                setCodeRequested(false);
                setError("");
              }}
            >
              Change email or request a new code
            </button>
          )}
          <button disabled={busy} onClick={back}>
            Back to password sign-in
          </button>
        </p>
      </section>
    </main>
  );
}
