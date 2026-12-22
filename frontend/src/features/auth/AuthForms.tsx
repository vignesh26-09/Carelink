import {
  Button,
  Checkbox,
  Input,
  Select,
  Textarea,
  DatePicker,
} from "../../components/ui/Controls";
import { Stepper } from "../../components/ui/Surfaces";
import { Link } from "react-router-dom";
import { PasswordInput, OtpInput } from "../../components/ui/Controls";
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
    <main id="main-content" tabIndex={-1} className="page">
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
  const [step, setStep] = useState(0);
  const [password, setPassword] = useState("");
  const panelRefs = useRef<(HTMLElement | null)[]>([]);
  const steps = doctorRegistration
    ? ["Account", "Professional details", "Review"]
    : ["Account", "Health basics", "Consent"];
  function validate(index: number) {
    const fields = panelRefs.current[index]?.querySelectorAll<
      HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement
    >("input,select,textarea");
    for (const field of fields ?? []) {
      if (!field.checkValidity()) {
        field.reportValidity();
        return false;
      }
    }
    return true;
  }
  function next() {
    if (validate(step)) setStep((value) => Math.min(2, value + 1));
  }
  function send(event: FormEvent) {
    event.preventDefault();
    if (step < 2) {
      next();
      return;
    }
    if (validate(step)) void submit(event);
  }
  return (
    <main id="main-content" tabIndex={-1} className="auth-wrap">
      <section className="auth-card onboarding-card">
        <Stepper steps={steps} current={step} />
        <h1>
          {doctorRegistration
            ? "Apply as a doctor"
            : "Create your patient account"}
        </h1>
        {doctorRegistration && (
          <p>
            Verify your email and upload your certificate before your hospital
            administrator reviews the application.
          </p>
        )}
        {error && (
          <p className="form-message" role="alert">
            {error}
          </p>
        )}
        <form onSubmit={send} noValidate>
          <section
            className="onboarding-fields"
            hidden={step !== 0}
            ref={(node) => {
              panelRefs.current[0] = node;
            }}
          >
            <Input
              label="Full name"
              name="fullName"
              autoComplete="name"
              required
              maxLength={100}
            />
            <Input
              label="Email address"
              name="email"
              type="email"
              autoComplete="username"
              required
              maxLength={254}
            />
            <PasswordInput
              label="Password"
              name="password"
              autoComplete="new-password"
              required
              minLength={12}
              maxLength={72}
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              hint="Use at least 12 characters."
            />
            <small role="status">
              {password.length < 12
                ? `Password length: ${password.length} of 12 required characters`
                : "Minimum length reached. Use a unique passphrase."}
            </small>
          </section>
          <section
            className="onboarding-fields"
            hidden={step !== 1}
            ref={(node) => {
              panelRefs.current[1] = node;
            }}
          >
            {doctorRegistration ? (
              <>
                <Select label="Hospital" name="hospitalId" required>
                  <option value="">Choose hospital</option>
                  {hospitals.map((hospital) => (
                    <option key={hospital.id} value={hospital.id}>
                      {hospital.name}
                    </option>
                  ))}
                </Select>
                {hospitalError && <p role="alert">{hospitalError}</p>}
                <Input
                  label="Specialization"
                  name="specialization"
                  required
                  maxLength={120}
                />
                <Input
                  label="Consultation fee (INR)"
                  name="consultationFee"
                  type="number"
                  min=".01"
                  max="100000"
                  step=".01"
                  required
                />
                <Input
                  label="Years of experience"
                  name="yearsOfExperience"
                  type="number"
                  min="0"
                  step="1"
                  required
                />
                <Input
                  label="Medical registration number"
                  name="registrationNumber"
                  maxLength={100}
                />
                <Textarea
                  label="Qualifications"
                  name="qualifications"
                  maxLength={1000}
                />
                <Input
                  label="Languages (separated by commas)"
                  name="languages"
                />
                <Textarea label="Biography" name="bio" maxLength={3000} />
                <Input
                  label="Contact number"
                  type="tel"
                  name="phone"
                  maxLength={32}
                />
              </>
            ) : (
              <>
                <PatientDetailsFields />
                <DatePicker
                  label="Date of birth (optional)"
                  name="dateOfBirth"
                  max={new Date().toISOString().slice(0, 10)}
                />
                <Select label="Gender (optional)" name="gender">
                  <option value="">Choose</option>
                  {["Female", "Male", "Other", "Prefer not to say"].map(
                    (item) => (
                      <option key={item}>{item}</option>
                    ),
                  )}
                </Select>
                <Textarea
                  label="Allergies (optional)"
                  name="allergies"
                  maxLength={2000}
                />
                <Textarea
                  label="Chronic conditions (optional)"
                  name="conditions"
                  maxLength={2000}
                />
              </>
            )}
          </section>
          <section
            className="onboarding-fields"
            hidden={step !== 2}
            ref={(node) => {
              panelRefs.current[2] = node;
            }}
          >
            {doctorRegistration ? (
              <>
                <h2>Review your application</h2>
                <p>
                  After email verification, sign in to upload your medical
                  certificate and select or review hospital memberships. Your
                  application remains pending until the hospital approves it.
                </p>
                <Checkbox
                  label="I confirm that my professional details are accurate"
                  name="confirmed"
                  required
                />
              </>
            ) : (
              <>
                <h2>Consent and review</h2>
                <p>
                  Review the{" "}
                  <Link to="/terms" target="_blank" rel="noopener">
                    terms of use
                  </Link>{" "}
                  and{" "}
                  <Link to="/privacy" target="_blank" rel="noopener">
                    privacy information
                  </Link>
                  .
                </p>
                <Checkbox
                  label="I accept the terms of use"
                  name="terms"
                  required
                />
                <Checkbox
                  label="I accept the privacy notice"
                  name="privacy"
                  required
                />
              </>
            )}
          </section>
          <div className="ui-actions">
            {step > 0 && (
              <Button
                variant="secondary"
                onClick={() => setStep((value) => value - 1)}
              >
                Back
              </Button>
            )}
            {step < 2 ? (
              <Button type="button" onClick={next}>
                Continue
              </Button>
            ) : (
              <Button
                type="submit"
                loading={busy}
                disabled={doctorRegistration && !hospitals.length}
              >
                {doctorRegistration
                  ? "Submit application"
                  : "Create my account"}
              </Button>
            )}
          </div>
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
          Already registered?{" "}
          <button type="button" onClick={switchPage}>
            Sign in
          </button>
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
    <main id="main-content" tabIndex={-1} className="auth-wrap">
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
          <OtpInput
            label="Verification code"
            value={otp}
            readOnly={Boolean(pending)}
            onChange={(event) => setOtp(event.target.value)}
            required
          />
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
    <main id="main-content" tabIndex={-1} className="auth-wrap">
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
              <PasswordInput
                label="New password"
                name="password"
                autoComplete="new-password"
                minLength={12}
                maxLength={72}
                required
                hint="Use at least 12 characters."
              />
              <PasswordInput
                label="Confirm new password"
                name="confirmPassword"
                autoComplete="new-password"
                required
              />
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
