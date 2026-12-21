import { lazy, Suspense, useCallback, useEffect, useRef, useState } from "react";
import Dashboard from "./Dashboard.jsx";
import { announceChange, useLiveQuery } from "./live";
import FlipCard from "./components/FlipCard.jsx";
import LandingPage from "./components/LandingPage.jsx";
import PatientDetailsFields from "./components/PatientDetailsFields.jsx";
import NotificationBell from "./components/NotificationBell.jsx";
import AccountProfile from "./components/AccountProfile.jsx";
import { hospitals } from "./hospitals.js";
const SignIn = lazy(() => import("./components/SignIn.jsx"));

const roles = { PATIENT: "Patient", DOCTOR: "Doctor", CLINIC_ADMIN: "Platform administrator" };
const publicPath = (path, method = "GET") => ["/api/v1/auth/mfa/verify", "/api/v1/auth/refresh", "/api/v1/auth/logout", "/api/auth/login", "/api/auth/register", "/api/auth/register-doctor", "/api/auth/verify-otp", "/api/auth/resend-otp", "/api/auth/google/exchange", "/api/auth/google/complete-profile", "/api/public/impact"].includes(path)
  || (method === "POST" && path.startsWith("/api/auth/email-code/"))
  || (method === "GET" && ["/api/doctors", "/api/hospitals"].includes(path));
const time = value => value ? new Date(value).toLocaleString([], { dateStyle: "medium", timeStyle: "short" }) : "Time unavailable";
const doctorName = d => d.fullName || d.account?.email?.split("@")[0] || "CareLink specialist";
const pendingDoctor = profile => profile?.role === "DOCTOR" && profile.doctorApproved === false;
const workspacePage = profile => pendingDoctor(profile) ? "doctor-approval" : "dashboard";

function readSignInLink() {
  const params = new URLSearchParams(window.location.hash.slice(1));
  const google = params.get("carelink-google-sign-in");
  if (google) {
    if (/^[a-f0-9]{64}$/.test(google)) return { provider: "google", token: google };
    return { provider: "google", error: google === "unavailable"
      ? "Google sign-in has not been configured for CareLink." : "Google sign-in was interrupted. Please try again." };
  }
  const token = params.get("carelink-sign-in");
  const email = params.get("email");
  return token && email && /^[a-f0-9]{64}$/.test(token) ? { email, token } : null;
}

export default function App() {
  const [session, setSession] = useState(null);
  const accessToken = useRef(null);
  const refreshing = useRef(null);
  const [mfa, setMfa] = useState(null);
  const [recovery, setRecovery] = useState(null);
  const [checking, setChecking] = useState(true);
  const [incomingLink, setIncomingLink] = useState(readSignInLink);
  const [openedFromLink] = useState(() => Boolean(incomingLink));
  const [page, setPage] = useState(openedFromLink ? "login" : "home");
  const [doctors, setDoctors] = useState([]);
  const [doctorError, setDoctorError] = useState("");
  const [notice, setNotice] = useState("");
  const [registrationError, setRegistrationError] = useState("");
  const [verificationEmail, setVerificationEmail] = useState("");
  const [busy, setBusy] = useState(false);
  useEffect(() => {
    if (!notice) return;
    const timeout = setTimeout(() => setNotice(""), 3000);
    return () => clearTimeout(timeout);
  }, [notice]);
  const [showSplash, setShowSplash] = useState(() => !openedFromLink && !sessionStorage.getItem("carelink_intro_seen"));
  const [hospitalId, setHospitalId] = useState(() => sessionStorage.getItem("carelink_hospital") || "harbor");
  function chooseHospital(id) { sessionStorage.setItem("carelink_hospital", id); setHospitalId(id); setPage(session ? "dashboard" : "home"); }

  const refreshAccess = useCallback(() => {
    if (!refreshing.current) {
      const rotate = async () => {
        const response = await fetch("/api/v1/auth/refresh", { method: "POST", headers: { "X-CareLink-CSRF": "1" } });
        if (!response.ok) return null;
        const result = await response.json();
        accessToken.current = result.token;
        return result.token;
      };
      const operation = navigator.locks ? navigator.locks.request("carelink-refresh", rotate) : rotate();
      refreshing.current = operation.finally(() => { refreshing.current = null; });
    }
    return refreshing.current;
  }, []);

  const api = useCallback(async (path, { asBlob, ...options } = {}) => {
    const isPublic = publicPath(path, options.method);
    const send = token => fetch(path, {
      ...options,
      headers: { ...(options.body && !(options.body instanceof FormData) ? { "Content-Type": "application/json" } : {}),
        ...(!isPublic && token ? { Authorization: `Bearer ${token}` } : {}), ...options.headers }
    });
    const token = accessToken.current;
    let response = await send(token);
    if (response.status === 401 && !isPublic) {
      const renewed = accessToken.current && accessToken.current !== token ? accessToken.current : await refreshAccess();
      if (renewed) response = await send(renewed);
    }
    if (response.ok && asBlob) return response.blob();
    const raw = await response.text();
    let data;
    try { data = raw ? JSON.parse(raw) : null; } catch { data = null; }
    if (!response.ok) {
      if (response.status === 401 && !isPublic) {
        accessToken.current = null;
        setSession(null); setPage("login");
      }
      const message = data?.error || (response.status === 403 ? "Your account cannot perform this action." : `Request failed (${response.status}). Please try again.`);
      throw Object.assign(new Error(message), { status: response.status });
    }
    if (options.method && options.method !== "GET") announceChange();
    return data;
  }, [refreshAccess]);
  useEffect(() => {
    if (!session?.email) return undefined;
    const controller = new AbortController();
    let lastId = "";
    let retry;
    async function connect() {
      try {
        const headers = { Authorization: `Bearer ${accessToken.current}` };
        if (lastId) headers["Last-Event-ID"] = lastId;
        const response = await fetch("/api/v1/events", { headers, signal: controller.signal });
        if (response.status === 401) { if (!(await refreshAccess())) return; }
        else if (response.ok && response.body) {
          const reader = response.body.getReader();
          const decoder = new TextDecoder();
          let buffer = "";
          try {
            while (!controller.signal.aborted) {
              const chunk = await reader.read();
              if (chunk.done) break;
              buffer += decoder.decode(chunk.value, { stream: true });
              const frames = buffer.split(/\r?\n\r?\n/);
              buffer = frames.pop() || "";
              for (const frame of frames) {
                const event = frame.match(/^event:\s*(.+)$/m)?.[1];
                const id = frame.match(/^id:\s*(.+)$/m)?.[1];
                if (id) lastId = id;
                if (event && event !== "ready") window.dispatchEvent(new Event("carelink:changed"));
              }
            }
          } finally { reader.releaseLock(); }
        }
      } catch (error) {
        if (error.name === "AbortError") return;
      }
      if (!controller.signal.aborted) retry = window.setTimeout(connect, 5000);
    }
    void connect();
    return () => { controller.abort(); clearTimeout(retry); };
  }, [session?.email, refreshAccess]);
  const hospitalQuery = useLiveQuery(signal => api("/api/hospitals", { signal }), [api]);
  const hospitalNetwork = hospitalQuery.data?.length ? hospitalQuery.data : hospitals;
  const selectedHospital = hospitalNetwork.find(h => h.id === (session?.hospitalId || hospitalId)) || hospitalNetwork[0];
  const hospitalAdmin = session?.role === "CLINIC_ADMIN" && Boolean(session.hospitalId);
  async function addHospital(values) {
    const hospital = await api("/api/hospitals", { method: "POST",
      body: JSON.stringify({ ...values, focus: values.focus.trim() || "General care" }) });
    hospitalQuery.refresh();
    return hospital;
  }
  const doctorQuery = useLiveQuery(signal => api("/api/doctors", {signal}), [api]);
  const loadDoctors = doctorQuery.refresh;
  useEffect(() => {
    if (doctorQuery.data) setDoctors(doctorQuery.data);
    setDoctorError(doctorQuery.error);
  }, [doctorQuery.data, doctorQuery.error]);
  useEffect(() => {
    let live = true;
    if (openedFromLink) {
      window.history.replaceState(null, "", window.location.pathname + window.location.search);
      setChecking(false);
      return;
    }
    sessionStorage.removeItem("carelink_token");
    sessionStorage.removeItem("carelink_user");
    refreshAccess().then(token => token ? api("/api/auth/me") : null)
      .then(user => { if (live && user) { setSession(user); setPage(workspacePage(user)); } })
      .catch(e => { if (live) setNotice(e.message); })
      .finally(() => { if (live) setChecking(false); });
    return () => { live = false; };
  }, [api, openedFromLink, refreshAccess]);
  useEffect(() => {
    if (!showSplash) return undefined;
    const timer = window.setTimeout(() => {
      sessionStorage.setItem("carelink_intro_seen", "true");
      setShowSplash(false);
    }, 1450);
    return () => window.clearTimeout(timer);
  }, [showSplash]);
  useEffect(() => {
    function openSignInLink() {
      const link = readSignInLink();
      if (!link) return;
      window.history.replaceState(null, "", window.location.pathname + window.location.search);
      setIncomingLink(link);
      setShowSplash(false);
      setPage("login");
    }
    window.addEventListener("hashchange", openSignInLink);
    return () => window.removeEventListener("hashchange", openSignInLink);
  }, []);
  async function signOut() {
    try {
      await api("/api/v1/auth/logout", { method: "POST", headers: { "X-CareLink-CSRF": "1" } });
      accessToken.current = null;
      setSession(null); setPage("home"); setNotice("You have signed out.");
    } catch (error) { setNotice(error.message); }
  }
  async function registerAccount(event, mode) {
    event.preventDefault(); setBusy(true); setRegistrationError("");
    const values = Object.fromEntries(new FormData(event.currentTarget));
    if (mode === "register-doctor") {
      values.consultationFee = Number(values.consultationFee);
      values.yearsOfExperience = Number(values.yearsOfExperience);
    }
    try {
      const data = await api("/api/auth/" + mode, { method: "POST", body: JSON.stringify(values) });
      openVerification(data.email);
    } catch (e) {
      setRegistrationError(e.message);
    } finally { setBusy(false); }
  }
  function openVerification(email = "") {
    setVerificationEmail(email);
    setRegistrationError("");
    setNotice("");
    setPage("verify-email");
  }
  const startSession = useCallback(async token => {
    accessToken.current = token;
    const profile = await api("/api/auth/me");
    setSession(profile); setPage(profile.role === "PATIENT" ? "hospitals" : workspacePage(profile));
    loadDoctors();
  }, [api, loadDoctors]);
  const clearSignInLink = useCallback(() => setIncomingLink(null), []);
  const completeSignIn = useCallback(async data => {
    if (data.mfaChallenge) { setMfa(data); setPage("mfa"); return; }
    if (data.recoveryCodes?.length) { setRecovery(data); setPage("recovery-codes"); return; }
    await startSession(data.token);
    if (data.emailNotification === "QUEUED") setNotice("You’re signed in. Your email notification is queued.");
    else if (data.emailNotification === "FAILED") setNotice("You’re signed in, but the email notification could not be delivered.");
    else setNotice("You’re signed in. Welcome to your CareLink space.");
  }, [startSession]);
  function book(doctor) {
    if (!session) { setPage("login"); setNotice("Sign in to choose an appointment."); }
    else if (session.role !== "PATIENT") setNotice("Appointment booking is available to patient accounts.");
    else setPage({ kind: "booking", doctor });
  }
  // Hospital membership will be enforced by the API once hospital workspaces
  // exist server-side. Until then, keep the care directory useful at every
  // selected hospital rather than presenting an empty directory.
  const visibleDoctors = doctors;
  const showingDashboard = page === "dashboard" || page === "dashboard-profile";
  function openProfile() {
    if (pendingDoctor(session)) document.getElementById("submitted-profile")?.focus();
    else {
      setPage("dashboard-profile");
      window.scrollTo(0, 0);
    }
  }
  if (showSplash) return <IntroSplash/>;
  if (page === "mfa" && mfa) return <MfaVerification challenge={mfa} api={api} complete={data => { setMfa(null); return completeSignIn(data); }} cancel={() => { setMfa(null); setPage("login"); }}/>;
  if (page === "recovery-codes" && recovery) return <main className="page"><section className="card form-card">
    <h1>Save your recovery codes</h1><p>Store these codes privately. Each can be used once if you lose access to your authenticator.</p>
    <ul>{recovery.recoveryCodes.map(code => <li key={code}><code>{code}</code></li>)}</ul>
    <button className="button" onClick={async () => { await startSession(recovery.token); setRecovery(null); }}>I have saved my codes</button>
  </section></main>;
  if (!checking && (page === "login" || page === "password-login")) return <div className="app-shell blue-shell">
    <Suspense fallback={<main className="page" aria-busy="true">Opening sign-in…</main>}>
    <SignIn key={incomingLink?.token || incomingLink?.error || page} api={api} incomingLink={incomingLink} clearLink={clearSignInLink}
      initialStage={page === "password-login" ? "password" : "email"} initialEmail={page === "password-login" ? verificationEmail : ""}
      complete={completeSignIn}
      goHome={() => { setIncomingLink(null); setPage(session ? workspacePage(session) : "home"); }}
      forgotPassword={email => { setIncomingLink(null); setVerificationEmail(email); setNotice(""); setPage("password-reset"); }}
      verifyEmail={(email, message) => { setIncomingLink(null); openVerification(email); setNotice(message); }}
      createAccount={() => { setIncomingLink(null); setNotice(""); setPage("register"); }}/>
    </Suspense>
    <NotificationToast message={notice} dismiss={() => setNotice("")}/>
  </div>;
  return <div className="app-shell blue-shell">
    {(!session || !showingDashboard) && <header className={page === "home" ? "site-header landing-header" : "site-header"}>
      <div className="brand-area"><button className="brand" onClick={() => setPage(session ? workspacePage(session) : "home")}><span className="brand-mark">✦</span>CareLink</button>{session?.role === "PATIENT" && <button className="hospital-chip" onClick={() => setPage("hospitals")} aria-label="Choose hospital"><span className="hospital-chip-dot"/> {selectedHospital.name}<span>⌄</span></button>}</div>
      <nav aria-label="Main navigation">
        {session && !pendingDoctor(session) && !hospitalAdmin && <button onClick={() => setPage("doctors")}>Doctors</button>}
        {session ? <><NotificationBell api={api}/><button type="button" className="account-chip" aria-label={`View profile for ${session.fullName}`} onClick={openProfile}>{session.fullName} · {hospitalAdmin ? "Hospital administrator" : roles[session.role]}</button><button onClick={signOut}>Sign out</button></>
          : <><button className="button small" onClick={() => setPage("login")}>Sign in</button><button className="quiet" onClick={() => setPage("register")}>Create account</button></>}
      </nav>
    </header>}
    <NotificationToast message={notice} dismiss={() => setNotice("")}/>
    {checking ? <main className="page"><p>Checking your account…</p></main> : <>
      {page === "home" && <LandingPage api={api} signIn={() => setPage("login")}/>}
      {page === "hospitals" && session && <HospitalPicker hospitals={hospitalNetwork} selected={hospitalId} choose={chooseHospital}/>}
      {page === "password-reset" && <PasswordResetForm api={api} initialEmail={verificationEmail} back={() => setPage("password-login")}
        complete={email => { setVerificationEmail(email); setPage("password-login"); setNotice("Password updated. Sign in with your new password."); }}/>}
      {page === "register" && <RegistrationForm busy={busy} error={registrationError} submit={e => registerAccount(e, "register")} switchPage={() => { setRegistrationError(""); setPage("login"); }}
        verifyEmail={() => openVerification()} applyAsDoctor={() => { setRegistrationError(""); setPage("register-doctor"); }}/>}
      {page === "register-doctor" && <RegistrationForm doctorRegistration hospitals={hospitalQuery.data ?? []} hospitalError={hospitalQuery.error} busy={busy} error={registrationError}
        submit={e => registerAccount(e, "register-doctor")} switchPage={() => { setRegistrationError(""); setPage("login"); }} verifyEmail={() => openVerification()}/>}
      {page === "verify-email" && <RegistrationVerification email={verificationEmail} api={api}
        back={() => { setNotice(""); setPage("register"); }}
        complete={email => {
          setVerificationEmail(email);
          setPage("password-login");
          setNotice("Email verified. You can now sign in.");
        }}/>}
      {page === "doctors" && session && <main className="page"><p className="eyebrow">{selectedHospital.name} care team</p><h1>Find someone who understands.</h1><DoctorList doctors={visibleDoctors} error={doctorError} retry={loadDoctors} book={book} canBook={session.role === "PATIENT"}/></main>}
      {page?.kind === "booking" && <Booking doctor={page.doctor} api={api} done={() => { setPage("dashboard"); setNotice("Your appointment is booked. Your doctor will confirm it shortly."); }}/>}
      {page === "doctor-approval" && session && <DoctorApproval profile={session} hospital={selectedHospital} api={api}
        approved={profile => { setSession(profile); setPage("dashboard"); loadDoctors(); }}/>}
      {showingDashboard && session && !pendingDoctor(session) && <Dashboard key={session.email} initialTab={page === "dashboard-profile" ? "profile" : "overview"} session={session} doctors={visibleDoctors} doctorError={doctorError} loadDoctors={loadDoctors} book={book} api={api} hospital={selectedHospital} hospitals={hospitalQuery.data ?? []} addHospital={addHospital} signOut={signOut}/>}
    </>}
    {page !== "home" && <footer>✦ CareLink — Care should feel connected.</footer>}
  </div>;
}

function MfaVerification({ challenge, api, complete, cancel }) {
  const [code, setCode] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function submit(event) {
    event.preventDefault(); setBusy(true); setError("");
    try {
      const result = await api("/api/v1/auth/mfa/verify", { method: "POST", body: JSON.stringify({ challenge: challenge.mfaChallenge, code: code.trim() }) });
      await complete(result);
    } catch (failure) { setError(failure.message); }
    finally { setBusy(false); }
  }
  return <main className="page"><section className="card form-card">
    <h1>{challenge.mfaSetupKey ? "Set up your authenticator" : "Two-step verification"}</h1>
    {challenge.mfaSetupKey && <><p>Add a time-based account in your authenticator app using this setup key.</p><p><code style={{ overflowWrap: "anywhere" }}>{challenge.mfaSetupKey}</code></p></>}
    <form onSubmit={submit}><label htmlFor="authenticator-code">{challenge.mfaSetupKey ? "Six-digit authenticator code" : "Authenticator or recovery code"}</label>
      <input id="authenticator-code" autoComplete="one-time-code" required maxLength={24} value={code} onChange={event => setCode(event.target.value)}/>
      {error && <p role="alert">{error}</p>}
      <button className="button" disabled={busy}>{busy ? "Verifying?" : "Verify"}</button>
      <button type="button" className="outline" onClick={cancel}>Cancel</button>
    </form>
  </section></main>;
}

function NotificationToast({ message, dismiss }) {
  return message ? <div className="notification-toast">
    <span className="notification-toast-mark" aria-hidden="true">✦</span>
    <p role="status">{message}</p>
    <button type="button" aria-label="Dismiss notification" onClick={dismiss}>×</button>
  </div> : null;
}

function IntroSplash() {
  return <main className="intro-splash" aria-label="Opening CareLink"><div className="intro-orbit"><span>✦</span></div><p>CareLink</p><small>Care, closer to home.</small></main>;
}

function RegistrationForm({ doctorRegistration, hospitals, hospitalError, busy, error, submit, switchPage, verifyEmail, applyAsDoctor }) {
  return <main className="auth-wrap"><section className="auth-card">
    <p className="eyebrow">Your first step</p>
    <h1>{doctorRegistration ? "Apply as a doctor" : "Let’s get to know you."}</h1>
    {doctorRegistration && <p>Verify your email, then a clinic administrator will review your application.</p>}
    {error && <p className="form-message" role="alert">{error}</p>}
    <form onSubmit={submit}>
      <label>Full name<input name="fullName" autoComplete="name" required maxLength={100}/></label>
      <label>Email address<input name="email" type="email" autoComplete="username" maxLength={254} required/></label>
      <label><span id="auth-password-label">Password</span><input name="password" type="password" autoComplete="new-password" aria-labelledby="auth-password-label" aria-describedby="auth-password-hint" required minLength={12} maxLength={72}/><small id="auth-password-hint">Use at least 12 characters.</small></label>
      {!doctorRegistration && <PatientDetailsFields/>}
      {doctorRegistration && <>
        <label>Hospital<select name="hospitalId" required><option value="">Choose a hospital</option>
          {hospitals.map(hospital => <option key={hospital.id} value={hospital.id}>{hospital.name}</option>)}
        </select></label>
        {hospitalError && <p role="alert">{hospitalError}</p>}
        <label>Specialization<input name="specialization" required maxLength={120}/></label>
        <label>Consultation fee (₹)<input name="consultationFee" type="number" min=".01" max="100000" step=".01" required/></label>
        <label>Years of experience<input name="yearsOfExperience" type="number" min="0" step="1" required/></label>
      </>}
      <button className="button wide" disabled={busy || (doctorRegistration && !hospitals.length)}>{busy ? "Please wait…" : doctorRegistration ? "Submit application" : "Create my account"}</button>
    </form>
    <p className="auth-switch"><button type="button" disabled={busy} onClick={verifyEmail}>Verify an existing registration</button></p>
    {applyAsDoctor && <p className="auth-switch"><button type="button" onClick={applyAsDoctor}>Apply as a doctor</button></p>}
    <p className="auth-switch">Already registered? <button onClick={switchPage}>Sign in</button></p>
  </section></main>;
}

function DoctorApproval({ profile, hospital, api, approved }) {
  const live = useLiveQuery(signal => api("/api/auth/me", { signal }), [api, profile.email]);
  const details = live.data || profile;
  useEffect(() => {
    if (live.data?.doctorApproved) approved(live.data);
  }, [live.data, approved]);

  return <main className="page">
    <section className="approval-status-card">
      <h1>{details.doctorApplicationStatus === "REJECTED" ? "Application reviewed" : details.doctorApplicationStatus === "SUSPENDED" ? "Workspace suspended" : "Waiting for approval"}</h1>
      <p role="status">{details.doctorApplicationStatus === "REJECTED" || details.doctorApplicationStatus === "SUSPENDED" ? (details.rejectionReason || "Contact your hospital administrator about your application.") : "Your email is verified. A clinic administrator will review your application before opening your doctor workspace."}</p>
      <ErrorMessage message={live.error} retry={live.refresh}/>
    </section>
    <div id="submitted-profile" tabIndex={-1}>
      <AccountProfile profile={details} roleLabel="Doctor applicant" hospital={hospital} api={api} refresh={live.refresh}/>
    </div>
  </main>;
}
function RegistrationVerification({ email: initialEmail, api, back, complete }) {
  const [email, setEmail] = useState(initialEmail);
  const [otp, setOtp] = useState("");
  const [pending, setPending] = useState("");
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const emailField = useRef(null);

  async function submit(action, payload) {
    setPending(action);
    setMessage("");
    setError("");
    try {
      const data = await api("/api/auth/" + action, { method: "POST", body: JSON.stringify(payload) });
      if (action === "verify-otp") complete(email);
      else {
        setOtp("");
        setMessage(data.message);
      }
    } catch (e) { setError(e.message); }
    finally { setPending(""); }
  }

  return <main className="auth-wrap"><section className="auth-card">
    <h1>Verify your email</h1>
    <p>Enter the six-digit code from CareLink. It expires after 10 minutes.</p>
    <ErrorMessage message={error}/>
    {message && <p role="status">{message}</p>}
    <form onSubmit={event => { event.preventDefault(); void submit("verify-otp", { email, otp }); }}>
      <label>Email address<input ref={emailField} type="email" autoComplete="email" maxLength={254} value={email}
        readOnly={Boolean(pending)} onChange={event => setEmail(event.target.value)} required/></label>
      <label>Verification code<input type="text" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}"
        maxLength={6} value={otp} readOnly={Boolean(pending)} onChange={event => setOtp(event.target.value)} required/></label>
      <button className="button wide" disabled={Boolean(pending)}>{pending === "verify-otp" ? "Verifying…" : "Verify email"}</button>
    </form>
    <p className="auth-switch">
      <button type="button" disabled={Boolean(pending)} onClick={() => {
        if (emailField.current.reportValidity()) void submit("resend-otp", { email });
      }}>{pending === "resend-otp" ? "Sending…" : "Resend code"}</button>
      <button type="button" disabled={Boolean(pending)} onClick={back}>Back to registration</button>
    </p>
  </section></main>;
}

function PasswordResetForm({ api, initialEmail, back, complete }) {
  const [email, setEmail] = useState(initialEmail);
  const [codeRequested, setCodeRequested] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const endpoint = "/api/auth/email-code/reset";

  async function submit(event) {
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
        await api(endpoint + "/request", { method: "POST", body: JSON.stringify({ email }) });
        setCodeRequested(true);
      } else {
        const payload = { email, code: values.code, password: values.password };
        await api(endpoint + "/verify", { method: "POST", body: JSON.stringify(payload) });
        complete(email);
      }
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  return <main className="auth-wrap"><section className="auth-card">
    <h1>Reset your password</h1>
    {codeRequested && <p role="status">If an active account exists for {email}, check that inbox for a six-digit code. The code expires in 10 minutes.</p>}
    <ErrorMessage message={error}/>
    <form onSubmit={submit}>
      {codeRequested ? <>
        <label>Six-digit code<input name="code" type="text" inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} required/></label>
        <label><span id="reset-password-label">New password</span><input name="password" type="password" autoComplete="new-password" minLength={12} maxLength={72} aria-labelledby="reset-password-label" aria-describedby="reset-password-hint" required/><small id="reset-password-hint">Use at least 12 characters.</small></label>
        <label>Confirm new password<input name="confirmPassword" type="password" autoComplete="new-password" required/></label>
      </> : <label>Email address<input type="email" autoComplete="username" maxLength={254} value={email} onChange={e => setEmail(e.target.value)} required/></label>}
      <button className="button wide" disabled={busy}>{busy ? "Please wait…" : codeRequested ? "Reset password" : "Send code"}</button>
    </form>
    <p className="auth-switch">
      {codeRequested && <button disabled={busy} onClick={() => { setCodeRequested(false); setError(""); }}>Change email or request a new code</button>}
      <button disabled={busy} onClick={back}>Back to password sign-in</button>
    </p>
  </section></main>;
}

function ErrorMessage({ message, retry }) {
  return message ? <div className="form-message" role="alert">{message}{retry && <button className="text-button" onClick={retry}> Try again</button>}</div> : null;
}
function DoctorList({ doctors, error, retry, book, canBook = true }) {
  return <><ErrorMessage message={error} retry={retry}/><div className="doctor-grid">{doctors.map(d => <FlipCard key={d.id} label={`Dr. ${doctorName(d)}`} front={<><SpecialtyVisual specialty={d.specialization}/><div className="doctor-card-copy"><p className="specialty">{d.specialization}</p><h2>Dr. {doctorName(d)}</h2>{d.demo && <p className="status">Demo doctor</p>}<p>{d.yearsOfExperience} years of experience</p><p>₹{Number(d.consultationFee).toLocaleString("en-IN")} per consultation</p></div></>} back={<div className="doctor-card-copy doctor-card-back"><p className="specialty">How Dr. {doctorName(d).split(" ")[0]} can help</p><h2>{d.specialization} care, with time to listen.</h2><p>Review availability at your selected hospital and choose a time that feels right.</p>{canBook && <button className="button" onClick={() => book(d)}>See available times</button>}</div>}/>)}</div>{!error && !doctors.length && <div className="empty">No doctors are available at this hospital yet. Choose another hospital or check back soon.</div>}</>;
}
function SpecialtyVisual({specialty}) {
  if (specialty === "Cardiology") return <div className="specialty-visual heart-visual" aria-label="Cardiology illustration"><svg viewBox="0 0 240 130" aria-hidden="true"><path d="M119 106S42 65 42 31c0-22 29-31 45-8 16-23 41-14 42 8 1-22 27-31 43-8 16-23 45-14 45 8 0 34-77 75-98 75Z"/><path d="M18 67h49l13-26 18 48 21-36 17 14h84"/></svg><span>Heart care</span></div>;
  if (specialty === "Dermatology") return <div className="specialty-visual skin-visual" aria-label="Dermatology illustration"><svg viewBox="0 0 240 130" aria-hidden="true"><path d="M53 99c31-51 69-74 126-67-4 47-32 80-76 83-23 2-42-3-50-16Z"/><path d="M81 88c9-25 28-43 57-54M103 100c9-21 25-37 49-47M125 104c8-14 19-25 34-33"/><circle cx="166" cy="29" r="9"/></svg><span>Skin care</span></div>;
  return <div className="specialty-visual general-visual" aria-label="General medicine illustration"><svg viewBox="0 0 240 130" aria-hidden="true"><path d="M120 25v80M80 65h80"/><circle cx="120" cy="65" r="46"/><path d="M48 106c22-13 43-12 61 4M131 110c19-17 40-18 61-4"/></svg><span>Everyday care</span></div>;
}
function HospitalPicker({ hospitals, selected, choose }) {
  return <main className="page hospital-page"><p className="eyebrow">Your local care, your choice</p><h1>Which hospital feels right today?</h1><p className="intro">Your hospital appears beside CareLink and keeps your care team clear as you book.</p><div className="hospital-grid">{hospitals.map(h => <button key={h.id} className={`hospital-card ${selected === h.id ? "selected" : ""}`} style={{"--hospitalTint":h.color}} onClick={() => choose(h.id)}><span className="hospital-symbol">✦</span><strong>{h.name}</strong><small>{h.place}</small><p>{h.focus}</p><span>{selected === h.id ? "Selected" : "Choose this hospital"} →</span></button>)}</div><section className="platform-note"><p className="eyebrow">For hospital teams</p><h2>One CareLink platform, independent hospital workspaces.</h2><p>A platform administrator can give each hospital its own administrator, who manages that hospital’s doctors, schedules and local patient care.</p></section></main>;
}
function Booking({ doctor, api, done }) {
  const [error, setError] = useState(""), [busy, setBusy] = useState(false);
  const slotQuery = useLiveQuery(signal => api(`/api/schedule/slots/${doctor.id}`, {signal}), [api, doctor.id]);
  const slots = slotQuery.data, load = slotQuery.refresh;
  async function submit(e) {
    e.preventDefault(); const data = Object.fromEntries(new FormData(e.currentTarget)); setBusy(true);
    try { await api("/api/appointments/book", { method:"POST", body:JSON.stringify({slotId:Number(data.slotId), reasonForVisit:data.reasonForVisit}) }); done(); }
    catch (e) { setError(e.message); } finally { setBusy(false); }
  }
  return <main className="auth-wrap"><section className="auth-card"><p className="eyebrow">Your next visit</p><h1>Dr. {doctorName(doctor)}</h1>{doctor.demo && <p className="status">Demo appointment</p>}<p>{doctor.specialization} · ₹{doctor.consultationFee}</p><ErrorMessage message={error || slotQuery.error} retry={load}/><form onSubmit={submit}><label>Appointment time<select name="slotId" required><option value="">{slots === null ? "Loading…" : "Choose a time"}</option>{slots?.map(s => <option key={s.id} value={s.id}>{time(s.startTime)}</option>)}</select></label><label>What would you like help with?<textarea name="reasonForVisit" required maxLength={1000}/></label><button className="button" disabled={busy || !slots?.length}>{busy ? "Booking…" : "Confirm appointment"}</button></form>{slots?.length === 0 && <p>No times are available. Please choose another doctor or check later.</p>}</section></main>;
}
