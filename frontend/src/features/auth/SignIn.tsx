import { useTranslation } from "react-i18next";
import { ApiError } from "../../lib/api";
import { ThemeToggle } from "../../app/theme";
import { LanguageSwitcher } from "../../i18n/LanguageSwitcher";
import type { Api } from "../../lib/api";
import {
  errorMessage,
  errorStatus,
  type AuthResult,
  type SignInLink,
  type FormEvent,
} from "../../lib/types";
import { useEffect, useRef, useState } from "react";
import artImage from "../../assets/sign-in-source-640.webp";
import artStill from "../../assets/sign-in-still.svg";
import PatientDetailsFields from "./PatientDetailsFields";
import "../../styles/auth.css";

function MailIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.7"
      aria-hidden="true"
    >
      <rect x="3.5" y="5.5" width="17" height="13" rx="2.5" />
      <path d="m5 8 7 5 7-5" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

function GoogleIcon() {
  return (
    <svg viewBox="0 0 48 48" aria-hidden="true">
      <path
        fill="#4285f4"
        d="M46 24.5c0-1.5-.1-3-.4-4.4H24v8.4h12.4a10.6 10.6 0 0 1-4.6 6.9v5.7h7.4C43.5 37.1 46 31.4 46 24.5Z"
      />
      <path
        fill="#34a853"
        d="M24 47c6.2 0 11.4-2.1 15.2-5.9l-7.4-5.7a13.9 13.9 0 0 1-20.7-7.3H3.5v5.9A23 23 0 0 0 24 47Z"
      />
      <path
        fill="#fbbc05"
        d="M11.1 28.1a13.9 13.9 0 0 1 0-8.2V14H3.5a23 23 0 0 0 0 20l7.6-5.9Z"
      />
      <path
        fill="#ea4335"
        d="M24 9.5c3.4 0 6.4 1.2 8.8 3.4l6.6-6.5A22.2 22.2 0 0 0 24 1 23 23 0 0 0 3.5 14l7.6 5.9A13.7 13.7 0 0 1 24 9.5Z"
      />
    </svg>
  );
}

export default function SignIn({
  api,
  complete,
  goHome,
  createAccount,
  incomingLink,
  clearLink,
  initialEmail,
  initialStage,
  forgotPassword,
  verifyEmail,
}: {
  api: Api;
  complete: (data: AuthResult, passwordMode?: boolean) => Promise<void>;
  goHome: () => void;
  createAccount: () => void;
  incomingLink: SignInLink | null;
  clearLink: () => void;
  initialEmail: string;
  initialStage: "password" | "email";
  forgotPassword: (email: string) => void;
  verifyEmail: (email: string, message: string) => void;
}) {
  const { t } = useTranslation();
  const [email, setEmail] = useState(incomingLink?.email ?? initialEmail ?? "");
  const [stage, setStage] = useState<string>(
    incomingLink?.provider === "google"
      ? incomingLink.token
        ? "google"
        : "email"
      : incomingLink
        ? "link"
        : initialStage,
  );
  const [error, setError] = useState("");
  const [providerMessage, setProviderMessage] = useState(
    incomingLink?.error ?? "",
  );
  const [busy, setBusy] = useState(false);
  const [passwordVisible, setPasswordVisible] = useState(false);
  const [capsLock, setCapsLock] = useState(false);
  const [lockedUntil, setLockedUntil] = useState(0),
    [clock, setClock] = useState(Date.now());
  const remaining = Math.max(0, Math.ceil((lockedUntil - clock) / 1000));
  useEffect(() => {
    if (!lockedUntil) return;
    const timer = setInterval(() => setClock(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [lockedUntil]);
  const [googleStarting, setGoogleStarting] = useState(false);
  const panel = useRef<HTMLDivElement>(null);
  const brand = useRef<HTMLButtonElement>(null);
  const submitButton = useRef<HTMLButtonElement>(null);
  const art = useRef<ReturnType<
    (typeof import("asciify-engine/kit"))["artPanel"]
  > | null>(null);
  const emailField = useRef<HTMLInputElement>(null);
  const codeField = useRef<HTMLInputElement>(null);
  const passwordField = useRef<HTMLInputElement>(null);
  const googleExchange = useRef<Promise<AuthResult> | null>(null);
  const passwordMode = stage === "password";
  const returningFromGoogle = stage === "google";
  const googleProfile = stage === "google-profile";
  const submitLabel = passwordMode ? t("auth.signIn") : t("auth.continue");

  useEffect(() => {
    if (returningFromGoogle) return undefined;
    const animate = window.matchMedia(
      "(min-width: 741px) and (pointer: fine) and (prefers-reduced-motion: no-preference)",
    );
    if (!animate.matches) return undefined;
    let active = true;
    async function startArt() {
      try {
        const image = new Image();
        image.src = artImage;
        const [{ artPanel }] = await Promise.all([
          import("asciify-engine/kit"),
          image.decode(),
        ]);
        if (!active || !animate.matches || !panel.current || !brand.current)
          return;
        art.current = artPanel(panel.current, {
          image,
          clear: brand.current,
          ink: "--leaf",
          lazy: false,
          focus: { x: 0.43, y: 0.46 },
          look: { cellSize: 10 },
          poster: artStill,
        });
      } catch {
        // Leave the poster visible if the animation cannot start.
      }
    }

    const idle = typeof window.requestIdleCallback === "function";
    const scheduled = idle
      ? window.requestIdleCallback(startArt, { timeout: 1000 })
      : window.setTimeout(startArt, 250);
    return () => {
      active = false;
      if (idle) window.cancelIdleCallback(scheduled);
      else window.clearTimeout(scheduled);
      art.current?.destroy();
      art.current = null;
    };
  }, [returningFromGoogle]);

  useEffect(() => {
    const clearGoogleStarting = () => setGoogleStarting(false);
    window.addEventListener("pageshow", clearGoogleStarting);
    return () => window.removeEventListener("pageshow", clearGoogleStarting);
  }, []);

  useEffect(() => {
    if (stage !== "google") return undefined;
    let current = true;
    googleExchange.current ??= api<AuthResult>("/api/auth/google/exchange", {
      method: "POST",
      body: JSON.stringify({ proof: incomingLink?.token }),
    });
    async function finishGoogleSignIn() {
      try {
        const data = await googleExchange.current;
        if (!current) return;
        if (!data) return;
        if (data.profileRequired) {
          setEmail(data.email ?? "");
          setStage("google-profile");
          return;
        }
        await complete(data, false);
        if (current) clearLink();
      } catch (failure) {
        if (!current) return;
        setStage("email");
        setProviderMessage(errorMessage(failure));
      }
    }
    void finishGoogleSignIn();
    return () => {
      current = false;
    };
  }, [stage, api, incomingLink, complete, clearLink]);

  useEffect(() => {
    if (stage === "code") codeField.current?.focus();
    if (stage === "password") {
      const field = emailField.current;
      if (field?.validity.valid) passwordField.current?.focus();
      else field?.focus();
    }
  }, [stage]);

  function changeStage(next: string) {
    setStage(next);
    setPasswordVisible(false);
    setError("");
    setProviderMessage("");
  }

  async function submitGoogleProfile(event: FormEvent) {
    event.preventDefault();
    if (busy || remaining > 0) return;
    const values = Object.fromEntries(new FormData(event.currentTarget));
    setError("");
    setBusy(true);
    try {
      const data = await api<AuthResult>("/api/auth/google/complete-profile", {
        method: "POST",
        body: JSON.stringify({ ...values, proof: incomingLink?.token }),
      });
      await complete(data, false);
      clearLink();
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    if (
      (stage === "email" || passwordMode) &&
      !emailField.current?.validity.valid
    ) {
      setError(t("auth.validEmail"));
      emailField.current?.focus();
      return;
    }
    if (passwordMode && !passwordField.current?.value) {
      setError(t("auth.enterPassword"));
      passwordField.current?.focus();
      return;
    }

    setError("");
    setProviderMessage("");
    setBusy(true);

    try {
      if (submitButton.current) art.current?.pulse(submitButton.current, 1.8);
      art.current?.shimmer(true);
      let data: AuthResult | undefined;
      if (stage === "email") {
        await api("/api/auth/email-code/login/request", {
          method: "POST",
          body: JSON.stringify({ email }),
        });
        setStage("code");
      } else if (passwordMode) {
        const password = passwordField.current?.value ?? "";
        data = await api<AuthResult>("/api/auth/login", {
          method: "POST",
          body: JSON.stringify({ email, password }),
        });
      } else if (stage === "link") {
        data = await api<AuthResult>("/api/auth/email-code/login/link", {
          method: "POST",
          body: JSON.stringify(incomingLink),
        });
      } else {
        const code = codeField.current?.value ?? "";
        if (!/^[0-9]{6}$/.test(code)) {
          setError(t("auth.enterCode"));
          codeField.current?.focus();
          return;
        }
        data = await api<AuthResult>("/api/auth/email-code/login/verify", {
          method: "POST",
          body: JSON.stringify({ email, code }),
        });
      }
      if (data) {
        await complete(data, passwordMode);
        clearLink();
      }
    } catch (failure) {
      if (
        failure instanceof ApiError &&
        failure.status === 429 &&
        failure.retryAfterSeconds
      ) {
        setClock(Date.now());
        setLockedUntil(Date.now() + failure.retryAfterSeconds * 1000);
      }
      if (passwordMode && errorStatus(failure) === 403)
        verifyEmail(email, errorMessage(failure));
      else setError(errorMessage(failure));
    } finally {
      art.current?.shimmer(false);
      setBusy(false);
    }
  }

  const title = googleProfile
    ? t("auth.googleProfileTitle")
    : stage === "code"
      ? t("auth.checkEmailTitle")
      : stage === "link"
        ? t("auth.confirmLinkTitle")
        : t("auth.title");
  const help = passwordMode
    ? t("auth.passwordHelp")
    : stage === "email"
      ? t("auth.emailHelp")
      : stage === "code"
        ? t("auth.codeHelp")
        : t("auth.linkHelp");

  return (
    <main id="main-content" tabIndex={-1} className="split-sign-in">
      <div
        className="sign-in-art"
        ref={panel}
        style={
          { "--sign-in-poster": `url("${artStill}")` } as React.CSSProperties
        }
      >
        <button
          className="sign-in-brand"
          type="button"
          onClick={goHome}
          ref={brand}
        >
          <span aria-hidden="true">✦</span> CareLink
        </button>
      </div>
      <section className="sign-in-content" aria-labelledby="sign-in-title">
        <div className="sign-in-inner">
          <div className="sign-in-controls">
            <button
              className="brand sign-in-mobile-brand"
              type="button"
              onClick={goHome}
            >
              {"\u2726"} CareLink
            </button>
            <LanguageSwitcher />
            <ThemeToggle />
          </div>
          <h1 id="sign-in-title">{title}</h1>
          {stage === "google" ? (
            <p className="sign-in-help" role="status">
              {t("auth.finishingGoogle")}
            </p>
          ) : googleProfile ? (
            <>
              <p className="sign-in-help">
                {t("auth.googleVerifiedIntro", { email })}
              </p>
              <form
                className="google-profile-form"
                onSubmit={submitGoogleProfile}
              >
                <label>
                  Full name
                  <input
                    name="fullName"
                    autoComplete="name"
                    maxLength={100}
                    required
                  />
                </label>
                <PatientDetailsFields validatePhone />
                {error && (
                  <p className="form-message" role="alert">
                    {error}
                  </p>
                )}
                <button
                  className="sign-in-submit"
                  type="submit"
                  disabled={busy || remaining > 0}
                  aria-busy={busy}
                >
                  {busy ? t("auth.saving") : t("auth.saveAndContinue")}
                </button>
              </form>
              <div className="sign-in-alternatives">
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => {
                    changeStage("email");
                    clearLink();
                  }}
                >
                  {t("auth.backToSignIn")}
                </button>
              </div>
            </>
          ) : (
            <>
              <p className="sign-in-help">{help}</p>
              <form noValidate onSubmit={submit}>
                <div className="sign-in-label-row">
                  <label
                    htmlFor={
                      stage === "code" ? "sign-in-code" : "sign-in-email"
                    }
                  >
                    {stage === "code"
                      ? t("auth.codeLabel")
                      : t("auth.emailLabel")}
                  </label>
                  <span id="sign-in-error" role="alert" title={error}>
                    {error}
                  </span>
                </div>
                {stage === "code" ? (
                  <input
                    className="sign-in-pill sign-in-code"
                    id="sign-in-code"
                    ref={codeField}
                    inputMode="numeric"
                    autoComplete="one-time-code"
                    pattern="[0-9]{6}"
                    maxLength={6}
                    required
                    readOnly={busy}
                    aria-invalid={Boolean(error)}
                    aria-describedby="sign-in-error"
                  />
                ) : (
                  <div className="sign-in-email">
                    <MailIcon />
                    <input
                      className="sign-in-pill"
                      id="sign-in-email"
                      name="email"
                      ref={emailField}
                      type="email"
                      autoComplete="username"
                      maxLength={254}
                      required
                      value={email}
                      readOnly={busy || stage === "link"}
                      placeholder="you@example.com"
                      aria-invalid={Boolean(error)}
                      aria-describedby="sign-in-error"
                      onChange={(event) => {
                        setEmail(event.target.value);
                        setError("");
                      }}
                    />
                  </div>
                )}
                {passwordMode && (
                  <>
                    <div className="sign-in-label-row">
                      <label htmlFor="sign-in-password">
                        {t("auth.passwordLabel")}
                      </label>
                    </div>
                    <div className="sign-in-password">
                      <input
                        className="sign-in-pill"
                        id="sign-in-password"
                        name="password"
                        ref={passwordField}
                        onKeyDown={(event) =>
                          setCapsLock(event.getModifierState("CapsLock"))
                        }
                        onKeyUp={(event) =>
                          setCapsLock(event.getModifierState("CapsLock"))
                        }
                        onBlur={() => setCapsLock(false)}
                        type={passwordVisible ? "text" : "password"}
                        autoComplete="current-password"
                        maxLength={72}
                        required
                        readOnly={busy}
                        aria-describedby="sign-in-error"
                        onChange={() => setError("")}
                      />
                      <button
                        type="button"
                        className="sign-in-password-toggle"
                        aria-label={
                          passwordVisible
                            ? t("ui.hidePassword")
                            : t("ui.showPassword")
                        }
                        aria-controls="sign-in-password"
                        onClick={() =>
                          setPasswordVisible((visible) => !visible)
                        }
                      >
                        <svg
                          viewBox="0 0 24 24"
                          fill="none"
                          stroke="currentColor"
                          strokeWidth="1.7"
                          strokeLinecap="round"
                          strokeLinejoin="round"
                          aria-hidden="true"
                        >
                          <path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6Z" />
                          <circle cx="12" cy="12" r="2.5" />
                          {passwordVisible && <path d="M4 4 20 20" />}
                        </svg>
                      </button>
                    </div>
                    {capsLock && <small role="status">{t("ui.capsLock")}</small>}
                  </>
                )}
                <button
                  className="sign-in-submit"
                  type="submit"
                  ref={submitButton}
                  disabled={busy || remaining > 0}
                  aria-busy={busy}
                >
                  <span className="sign-in-glyph" aria-hidden="true">
                    {busy ? "◌" : "→"}
                  </span>
                  <span>
                    {busy
                      ? stage === "email"
                        ? t("auth.sending")
                        : t("auth.signingIn")
                      : submitLabel}
                  </span>
                </button>
              </form>
              {remaining > 0 && (
                <p role="status">
                  {t("auth.tryAgainIn", {
                    time: `${Math.floor(remaining / 60)}:${String(remaining % 60).padStart(2, "0")}`,
                  })}
                </p>
              )}

              {stage === "email" ? (
                <>
                  <div className="sign-in-divider">
                    <span>{t("auth.or")}</span>
                  </div>
                  <a
                    className="sign-in-provider"
                    href="/oauth2/authorization/google"
                    aria-busy={googleStarting}
                    onClick={(event) => {
                      if (
                        !event.ctrlKey &&
                        !event.metaKey &&
                        !event.shiftKey &&
                        !event.altKey
                      )
                        setGoogleStarting(true);
                    }}
                  >
                    <GoogleIcon />
                    {googleStarting
                      ? t("auth.openingGoogle")
                      : t("auth.continueGoogle")}
                  </a>
                  <p className="sign-in-provider-status" role="status">
                    {providerMessage}
                  </p>
                  <div className="sign-in-alternatives">
                    <button
                      type="button"
                      onClick={() => changeStage("password")}
                      disabled={busy}
                    >
                      {t("auth.usePassword")}
                    </button>
                    <button type="button" onClick={createAccount}>
                      {t("auth.createAccount")}
                    </button>
                  </div>
                </>
              ) : passwordMode ? (
                <>
                  <div className="sign-in-divider">
                    <span>{t("auth.or")}</span>
                  </div>
                  <a
                    className="sign-in-provider"
                    href="/oauth2/authorization/google"
                  >
                    <GoogleIcon />
                    {t("auth.continueGoogle")}
                  </a>
                  <div className="sign-in-alternatives">
                    <button
                      type="button"
                      onClick={() => changeStage("email")}
                      disabled={busy}
                    >
                      {t("auth.useEmailCode")}
                    </button>
                    <button
                      type="button"
                      onClick={() => forgotPassword(email)}
                      disabled={busy}
                    >
                      {t("auth.forgotPassword")}
                    </button>
                    <button
                      type="button"
                      onClick={createAccount}
                      disabled={busy}
                    >
                      {t("auth.createAccount")}
                    </button>
                  </div>
                </>
              ) : (
                <div className="sign-in-alternatives">
                  <button
                    type="button"
                    onClick={() => changeStage("email")}
                    disabled={busy}
                  >
                    {t("auth.useDifferentEmail")}
                  </button>
                  <button
                    type="button"
                    onClick={() => changeStage("password")}
                    disabled={busy}
                  >
                    {t("auth.usePassword")}
                  </button>
                  {stage === "code" && (
                    <button
                      type="button"
                      onClick={createAccount}
                      disabled={busy}
                    >
                      {t("auth.createAccount")}
                    </button>
                  )}
                </div>
              )}
            </>
          )}
        </div>
      </section>
    </main>
  );
}
