import { ThemeToggle } from "./theme";
import { Banner, Dialog, Skeleton } from "../components/ui/Surfaces";
import { Button } from "../components/ui/Controls";
import type { ReactNode } from "react";
import {
  lazy,
  Suspense,
  useCallback,
  useEffect,
  useRef,
  useState,
} from "react";
import { Outlet, useLocation, useMatches, useNavigate } from "react-router-dom";
import { useTranslation } from "react-i18next";
import { apiClient, type Api } from "../lib/api";
import {
  announceChange,
  mutationEvent,
  queryClient,
  useCareQuery,
} from "../lib/query";
import { connectEvents } from "../lib/sse";
import { hospitalDirectory } from "../lib/hospitals";
import { doctorDirectory } from "../lib/doctors";
import {
  canAccessTab,
  canBook,
  homeFor,
  pendingDoctor,
  safeReturnTo,
  scope,
} from "../lib/permissions";
import type { WorkspaceTab } from "../lib/permissions";
import type {
  AuthResult,
  Doctor,
  Hospital,
  Profile,
  SignInLink,
  FormEvent,
  Refresh,
  Slot,
} from "../lib/types";
import { errorMessage, formValues } from "../lib/types";
import type { Screen } from "./router";
import NotificationBell from "../features/notifications/NotificationBell";
import { NotificationToast, IntroSplash } from "../components/ui/Feedback";
const DoctorSearch = lazy(() =>
  import("../features/public/Directory").then((m) => ({
    default: m.DoctorSearch,
  })),
);
const DoctorDetail = lazy(() =>
  import("../features/public/Directory").then((m) => ({
    default: m.DoctorDetail,
  })),
);
const HospitalsDirectory = lazy(() =>
  import("../features/public/Directory").then((m) => ({
    default: m.HospitalsDirectory,
  })),
);
const HospitalDetail = lazy(() =>
  import("../features/public/Directory").then((m) => ({
    default: m.HospitalDetail,
  })),
);
const LegalPage = lazy(() =>
  import("../features/public/Directory").then((m) => ({
    default: m.LegalPage,
  })),
);
const BookingById = lazy(() =>
  import("../features/booking/Booking").then((m) => ({
    default: m.BookingById,
  })),
);
const MfaVerification = lazy(() =>
  import("../features/auth/AuthForms").then((m) => ({
    default: m.MfaVerification,
  })),
);
const RegistrationForm = lazy(() =>
  import("../features/auth/AuthForms").then((m) => ({
    default: m.RegistrationForm,
  })),
);
const RegistrationVerification = lazy(() =>
  import("../features/auth/AuthForms").then((m) => ({
    default: m.RegistrationVerification,
  })),
);
const PasswordResetForm = lazy(() =>
  import("../features/auth/AuthForms").then((m) => ({
    default: m.PasswordResetForm,
  })),
);
const DoctorApproval = lazy(() =>
  import("../features/doctor/DoctorApproval").then((m) => ({
    default: m.DoctorApproval,
  })),
);
const Dashboard = lazy(() => import("./layouts/Dashboard"));
const LandingPage = lazy(() => import("../features/public/LandingPage"));
const SignIn = lazy(() => import("../features/auth/SignIn"));
const roles = {
  PATIENT: "Patient",
  DOCTOR: "Doctor",
  CLINIC_ADMIN: "Platform administrator",
  STAFF: "Staff",
};
function readSignInLink(): SignInLink | null {
  const params = new URLSearchParams(window.location.hash.slice(1));
  const google = params.get("carelink-google-sign-in");
  if (google)
    return /^[a-f0-9]{64}$/.test(google)
      ? { provider: "google", token: google }
      : {
          provider: "google",
          error:
            google === "unavailable"
              ? "Google sign-in has not been configured for CareLink."
              : "Google sign-in was interrupted. Please try again.",
        };
  const token = params.get("carelink-sign-in"),
    email = params.get("email");
  return token && email && /^[a-f0-9]{64}$/.test(token)
    ? { email, token }
    : null;
}
const pagePaths: Record<string, string> = {
  home: "/",
  login: "/signin",
  "password-login": "/signin/password",
  register: "/register",
  "register-doctor": "/doctor/apply",
  "verify-email": "/verify-email",
  "password-reset": "/forgot-password",
  mfa: "/mfa",
  "recovery-codes": "/recovery-codes",
  hospitals: "/hospitals",
  doctors: "/doctors",
  "doctor-approval": "/doctor/approval",
  dashboard: "/workspace/overview",
  "dashboard-profile": "/workspace/profile",
};
function removePrivateQueries() {
  void queryClient.cancelQueries();
  queryClient.removeQueries({
    predicate: (q) => q.queryKey[0] !== "directory",
  });
}

function renderRoute(content: ReactNode) {
  return (
    <Outlet
      context={
        <>
          <ShellUtilities />
          {content}
        </>
      }
    />
  );
}
function ShellUtilities() {
  const { t } = useTranslation();
  const [online, setOnline] = useState(navigator.onLine);
  useEffect(() => {
    const change = () => setOnline(navigator.onLine);
    window.addEventListener("online", change);
    window.addEventListener("offline", change);
    return () => {
      window.removeEventListener("online", change);
      window.removeEventListener("offline", change);
    };
  }, []);
  return (
    <>
      <a className="skip-link" href="#main-content">
        {t("ui.skip")}
      </a>
      {!online && (
        <div className="global-offline">
          <Banner tone="warning">{t("ui.offline")}</Banner>
        </div>
      )}
    </>
  );
}
export default function App() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const matches = useMatches();
  const route = matches.at(-1);
  const page =
    (route?.handle as { screen?: Screen } | undefined)?.screen ?? "not-found";
  const tab = route?.params.tab ?? "overview";
  const [session, setSession] = useState<Profile | null>(null);
  const [mfa, setMfa] = useState<AuthResult | null>(null),
    [recovery, setRecovery] = useState<AuthResult | null>(null);
  const [checking, setChecking] = useState(true),
    [incomingLink, setIncomingLink] = useState<SignInLink | null>(
      readSignInLink,
    );
  const [openedFromLink] = useState(() => Boolean(incomingLink));
  const [notice, setNotice] = useState(""),
    [registrationError, setRegistrationError] = useState(""),
    [verificationEmail, setVerificationEmail] = useState(""),
    [busy, setBusy] = useState(false);
  const onboardingDraft = useRef<{
    email: string;
    mode: "register" | "register-doctor";
    details: Record<string, string | number>;
  } | null>(null);
  const [hospitalId, setHospitalId] = useState(
    () => sessionStorage.getItem("carelink_hospital") || "",
  );
  const [showSplash, setShowSplash] = useState(
    () =>
      !openedFromLink &&
      !window.matchMedia("(prefers-reduced-motion: reduce)").matches &&
      location.pathname === "/" &&
      !sessionStorage.getItem("carelink_intro_seen"),
  );
  const returnTo = useRef(new URLSearchParams(location.search).get("returnTo"));
  const routeRef = useRef(location);
  routeRef.current = location;
  const api = apiClient.request;
  const setPage = useCallback(
    (name: string) => {
      navigate(pagePaths[name] ?? "/not-found");
    },
    [navigate],
  );
  const [noticeTone, setNoticeTone] = useState<"success" | "danger">("success");
  const [sessionExpired, setSessionExpired] = useState(false);
  const dismissNotice = useCallback(() => {
    setNotice("");
    setNoticeTone("success");
  }, []);
  useEffect(() => {
    apiClient.onMutation = (path) => announceChange(mutationEvent(path));
    apiClient.onUnauthorized = () => {
      setSessionExpired(true);
      removePrivateQueries();
      setSession(null);
      const current = routeRef.current;
      returnTo.current = current.pathname + current.search;
      navigate(`/signin?returnTo=${encodeURIComponent(returnTo.current)}`, {
        replace: true,
      });
    };
    return () => {
      apiClient.onUnauthorized = () => {};
      apiClient.onMutation = () => {};
    };
  }, [navigate]);
  useEffect(() => {
    if (session?.email) return connectEvents();
  }, [session?.email]);
  const hospitalQuery = useCareQuery(["directory", "hospitals"], (signal) =>
    hospitalDirectory(api, signal),
  );
  const hospitals = hospitalQuery.data ?? [];
  const selectedHospital =
    hospitals.find((h) => h.id === (session?.hospitalId || hospitalId)) ??
    hospitals[0] ??
    null;
  const hospitalAdmin = scope(session) === "hospitalAdmin";
  const doctorQuery = useCareQuery(["directory", "doctors"], (signal) =>
    doctorDirectory(api, signal),
  );
  const doctors = doctorQuery.data ?? [],
    doctorError = doctorQuery.error,
    loadDoctors = doctorQuery.refresh;
  const bookingDoctor =
    page === "booking"
      ? doctors.find((d) => String(d.id) === route?.params.doctorId)
      : undefined;
  function chooseHospital(id: string) {
    sessionStorage.setItem("carelink_hospital", id);
    setHospitalId(id);
    setPage(session ? "dashboard" : "login");
  }
  useEffect(() => {
    let active = true;
    if (openedFromLink) {
      navigate("/signin", { replace: true });
      setChecking(false);
      return;
    }
    sessionStorage.removeItem("carelink_token");
    sessionStorage.removeItem("carelink_user");
    apiClient
      .refresh()
      .then((token) => (token ? api<Profile>("/api/auth/me") : null))
      .then((user) => {
        if (active && user) {
          setSession(user);
          if (routeRef.current.pathname === "/")
            navigate(homeFor(user), { replace: true });
        }
      })
      .catch((error) => {
        if (active) {
          setNoticeTone("danger");
          setNotice(errorMessage(error));
        }
      })
      .finally(() => {
        if (active) setChecking(false);
      });
    return () => {
      active = false;
    };
  }, [api, navigate, openedFromLink]);
  useEffect(() => {
    if (!showSplash) return;
    const timer = setTimeout(() => {
      sessionStorage.setItem("carelink_intro_seen", "true");
      setShowSplash(false);
    }, 1450);
    return () => clearTimeout(timer);
  }, [showSplash]);
  useEffect(() => {
    function openLink() {
      const link = readSignInLink();
      if (!link) return;
      setIncomingLink(link);
      setShowSplash(false);
      navigate("/signin", { replace: true });
    }
    window.addEventListener("hashchange", openLink);
    return () => window.removeEventListener("hashchange", openLink);
  }, [navigate]);
  const protectedScreen =
    page === "workspace" || page === "booking" || page === "doctor-approval";
  const allowed =
    page === "workspace"
      ? canAccessTab(session, tab)
      : page === "booking"
        ? canBook(session)
        : page === "doctor-approval"
          ? pendingDoctor(session)
          : true;
  useEffect(() => {
    if (checking) return;
    if ((page === "mfa" && !mfa) || (page === "recovery-codes" && !recovery)) {
      navigate("/signin", { replace: true });
      return;
    }
    if (protectedScreen && !session) {
      returnTo.current = location.pathname + location.search;
      navigate(`/signin?returnTo=${encodeURIComponent(returnTo.current)}`, {
        replace: true,
      });
    } else if (protectedScreen && !allowed && session)
      navigate(homeFor(session), { replace: true });
  }, [
    checking,
    page,
    mfa,
    recovery,
    protectedScreen,
    allowed,
    session,
    location.pathname,
    location.search,
    navigate,
  ]);
  useEffect(() => {
    if (page === "recovery-codes" && mfa) setMfa(null);
    if (session && page !== "mfa" && page !== "recovery-codes") {
      if (mfa) setMfa(null);
      if (recovery) setRecovery(null);
    }
  }, [page, session, mfa, recovery]);
  async function signOut() {
    try {
      await api("/api/v1/auth/logout", {
        method: "POST",
        headers: { "X-CareLink-CSRF": "1" },
      });
      apiClient.clear();
      removePrivateQueries();
      setSession(null);
      setPage("home");
      setNoticeTone("success");
      setNotice(t("app.signedOut"));
    } catch (error) {
      setNoticeTone("danger");
      setNotice(errorMessage(error));
    }
  }
  async function registerAccount(
    event: FormEvent,
    mode: "register" | "register-doctor",
  ) {
    event.preventDefault();
    setBusy(true);
    setRegistrationError("");
    const values = formValues(event.currentTarget);
    const common = {
      email: String(values.email),
      password: String(values.password),
      fullName: String(values.fullName),
    };
    const body =
      mode === "register"
        ? {
            ...common,
            bloodGroup: values.bloodGroup,
            emergencyContact: values.emergencyContact,
          }
        : {
            ...common,
            hospitalId: values.hospitalId,
            specialization: values.specialization,
            consultationFee: Number(values.consultationFee),
            yearsOfExperience: Number(values.yearsOfExperience),
          };
    try {
      const result = await api<{ email: string }>(`/api/v1/auth/${mode}`, {
        method: "POST",
        body: JSON.stringify(body),
      });
      const { password, ...details } = values;
      onboardingDraft.current = { email: result.email, mode, details };
      openVerification(result.email);
    } catch (error) {
      setRegistrationError(errorMessage(error));
    } finally {
      setBusy(false);
    }
  }
  function openVerification(email = "") {
    setVerificationEmail(email);
    setRegistrationError("");
    setNotice("");
    setPage("verify-email");
  }
  const startSession = useCallback(
    async (token?: string) => {
      if (!token) throw new Error("Sign-in did not return a session.");
      apiClient.establish(token);
      removePrivateQueries();
      const profile = await api<Profile>("/api/auth/me");
      setSession(profile);
      const draft = onboardingDraft.current;
      let requiresConsent = false;
      let onboardingError = false;
      try {
        if (draft?.email.toLowerCase() === profile.email.toLowerCase()) {
          const details = draft.details;
          if (profile.role === "PATIENT" && draft.mode === "register") {
            await api("/api/v1/patient/profile", {
              method: "PUT",
              body: JSON.stringify({
                fullName: details.fullName,
                bloodGroup: details.bloodGroup,
                dateOfBirth: details.dateOfBirth || null,
                gender: details.gender || null,
                allergies: details.allergies || null,
                conditions: details.conditions || null,
              }),
            });
            for (const type of ["TERMS", "PRIVACY"])
              await api("/api/v1/patient/consents", {
                method: "POST",
                body: JSON.stringify({ type, version: "2026-12-21" }),
              });
          } else if (
            profile.role === "DOCTOR" &&
            draft.mode === "register-doctor"
          )
            await api("/api/v1/doctor/profile", {
              method: "PUT",
              body: JSON.stringify({
                name: details.fullName,
                specialty: details.specialization,
                registrationNumber: details.registrationNumber || null,
                qualifications: details.qualifications || null,
                languages: String(details.languages ?? "")
                  .split(",")
                  .map((value) => value.trim())
                  .filter(Boolean),
                bio: details.bio || null,
                experience: Number(details.yearsOfExperience),
                fee: Number(details.consultationFee),
                phone: details.phone || null,
              }),
            });
          onboardingDraft.current = null;
        }
        if (profile.role === "PATIENT") {
          const result = await api<{
            content: { type: string; version: string }[];
          }>("/api/v1/patient/consents?size=100");
          requiresConsent = !["TERMS", "PRIVACY"].every((type) =>
            result.content.some(
              (item) => item.type === type && item.version === "2026-12-21",
            ),
          );
        }
      } catch (error) {
        onboardingError = true;
        setNoticeTone("danger");
        setNotice(errorMessage(error));
        if (profile.role === "PATIENT") requiresConsent = true;
      }
      const destination = safeReturnTo(returnTo.current, profile);
      returnTo.current = null;
      navigate(
        requiresConsent
          ? "/workspace/profile"
          : (destination ??
              (profile.role === "PATIENT" ? "/hospitals" : homeFor(profile))),
        { replace: true },
      );
      void loadDoctors();
      return !onboardingError;
    },
    [api, navigate, loadDoctors],
  );
  const clearSignInLink = useCallback(() => setIncomingLink(null), []);
  const completeSignIn = useCallback(
    async (data: AuthResult) => {
      if (data.mfaChallenge) {
        setMfa(data);
        setPage("mfa");
        return;
      }
      if (data.recoveryCodes?.length) {
        setRecovery(data);
        setPage("recovery-codes");
        return;
      }
      if (await startSession(data.token)) {
        setNoticeTone("success");
        setNotice(t("app.signedIn"));
      }
    },
    [startSession, setPage, t],
  );
  function book(doctor: Doctor) {
    const destination = `/book/${doctor.publicId ?? doctor.id}${doctor.membershipId ? `?membershipId=${doctor.membershipId}` : ""}`;
    if (!session) {
      returnTo.current = destination;
      navigate(`/signin?returnTo=${encodeURIComponent(returnTo.current)}`);
    } else if (!canBook(session)) {
      setNoticeTone("danger");
      setNotice("Appointment booking is available to patient accounts.");
    } else navigate(destination);
  }
  function openProfile() {
    if (pendingDoctor(session))
      document.getElementById("submitted-profile")?.focus();
    else setPage("dashboard-profile");
  }
  if (showSplash)
    return (
      <>
        <IntroSplash />
        <Button
          className="splash-skip"
          variant="secondary"
          onClick={() => {
            sessionStorage.setItem("carelink_intro_seen", "true");
            setShowSplash(false);
          }}
        >
          {t("ui.skip")}
        </Button>
      </>
    );
  if (checking || (protectedScreen && !allowed))
    return (
      <main id="main-content" tabIndex={-1} className="page" aria-busy="true">
        <Skeleton label={t("app.checking")} />
      </main>
    );
  if (page === "mfa" && mfa)
    return renderRoute(
      <Suspense
        fallback={
          <main id="main-content" tabIndex={-1} className="page">
            <Skeleton label={t("ui.loading")} />
          </main>
        }
      >
        <MfaVerification
          challenge={mfa}
          api={api}
          complete={completeSignIn}
          cancel={() => {
            setMfa(null);
            setPage("login");
          }}
        />
      </Suspense>,
    );
  if (page === "recovery-codes" && recovery)
    return renderRoute(
      <main id="main-content" tabIndex={-1} className="page">
        <section className="card form-card">
          <h1>Save your recovery codes</h1>
          <p>
            Store these codes privately. Each can be used once if you lose
            access to your authenticator.
          </p>
          <ul>
            {recovery.recoveryCodes?.map((code) => (
              <li key={code}>
                <code>{code}</code>
              </li>
            ))}
          </ul>
          <button
            className="button"
            onClick={async () => {
              await startSession(recovery.token);
            }}
          >
            I have saved my codes
          </button>
        </section>
      </main>,
    );
  if (page === "login" || page === "password-login")
    return renderRoute(
      <div className="app-shell carelink-shell">
        <Suspense
          fallback={
            <main
              id="main-content"
              tabIndex={-1}
              className="page"
              aria-busy="true"
            >
              <Skeleton label={t("ui.loading")} />
            </main>
          }
        >
          <SignIn
            key={incomingLink?.token || incomingLink?.error || page}
            api={api}
            incomingLink={incomingLink}
            clearLink={clearSignInLink}
            initialStage={page === "password-login" ? "password" : "email"}
            initialEmail={page === "password-login" ? verificationEmail : ""}
            complete={completeSignIn}
            goHome={() => {
              setIncomingLink(null);
              navigate(session ? homeFor(session) : "/");
            }}
            forgotPassword={(email) => {
              setIncomingLink(null);
              setVerificationEmail(email);
              setNotice("");
              setPage("password-reset");
            }}
            verifyEmail={(email, message) => {
              setIncomingLink(null);
              openVerification(email);
              setNotice(message);
            }}
            createAccount={() => {
              setIncomingLink(null);
              setNotice("");
              setPage("register");
            }}
          />
        </Suspense>
        <NotificationToast
          message={notice}
          dismiss={dismissNotice}
          tone={noticeTone}
        />
        <Dialog
          open={sessionExpired}
          onOpenChange={setSessionExpired}
          title={t("ui.sessionExpired")}
          description={t("ui.sessionExpiredDetail")}
        >
          <Button onClick={() => setSessionExpired(false)}>
            {t("ui.signIn")}
          </Button>
        </Dialog>
      </div>,
    );
  return renderRoute(
    <div className="app-shell carelink-shell">
      {page !== "workspace" && (
        <header
          className={
            page === "home" ? "site-header landing-header" : "site-header"
          }
        >
          <div className="brand-area">
            <button
              className="brand"
              onClick={() => navigate(session ? homeFor(session) : "/")}
            >
              <span className="brand-mark">✦</span>CareLink
            </button>
            {session?.role === "PATIENT" && (
              <button
                className="hospital-chip"
                onClick={() => setPage("hospitals")}
                aria-label={`${selectedHospital?.name ?? "Choose hospital"}, choose hospital`}
              >
                <span className="hospital-chip-dot" />
                {selectedHospital?.name ?? "Choose hospital"}
                <span aria-hidden="true">⌄</span>
              </button>
            )}
          </div>
          <nav aria-label="Main navigation">
            <ThemeToggle />
            {(!session || (!pendingDoctor(session) && !hospitalAdmin)) && (
              <>
                <button onClick={() => setPage("hospitals")}>Hospitals</button>
                <button onClick={() => setPage("doctors")}>Doctors</button>
              </>
            )}
            {session ? (
              <>
                <NotificationBell api={api} />
                <button
                  type="button"
                  className="account-chip"
                  aria-label={`View profile for ${session.fullName}, ${hospitalAdmin ? "Hospital administrator" : roles[session.role]}`}
                  onClick={openProfile}
                >
                  {session.fullName} ·{" "}
                  {hospitalAdmin
                    ? "Hospital administrator"
                    : roles[session.role]}
                </button>
                <button onClick={signOut}>Sign out</button>
              </>
            ) : (
              <>
                <button
                  className="button small"
                  onClick={() => setPage("login")}
                >
                  Sign in
                </button>
                <button className="quiet" onClick={() => setPage("register")}>
                  Create account
                </button>
              </>
            )}
          </nav>
        </header>
      )}
      <NotificationToast
        message={notice}
        dismiss={dismissNotice}
        tone={noticeTone}
      />
      <Suspense
        fallback={
          <main
            id="main-content"
            tabIndex={-1}
            className="page"
            aria-busy="true"
          >
            <Skeleton label={t("ui.loading")} />
          </main>
        }
      >
        {page === "home" && (
          <LandingPage
            api={api}
            signIn={() => setPage("login")}
            hospitals={hospitals}
            hospitalError={hospitalQuery.error}
          />
        )}
        {page === "hospitals" && (
          <HospitalsDirectory
            api={api}
            choose={session?.role === "PATIENT" ? chooseHospital : undefined}
          />
        )}
        {page === "hospital-detail" && route?.params.hospitalId && (
          <HospitalDetail
            api={api}
            id={route.params.hospitalId}
            choose={session?.role === "PATIENT" ? chooseHospital : undefined}
          />
        )}
        {(page === "terms" || page === "privacy") && <LegalPage kind={page} />}
        {page === "password-reset" && (
          <PasswordResetForm
            api={api}
            initialEmail={verificationEmail}
            back={() => setPage("password-login")}
            complete={(email) => {
              setVerificationEmail(email);
              setPage("password-login");
              setNotice("Password updated. Sign in with your new password.");
            }}
          />
        )}
        {page === "register" && (
          <RegistrationForm
            busy={busy}
            error={registrationError}
            submit={(e) => registerAccount(e, "register")}
            switchPage={() => {
              setRegistrationError("");
              setPage("login");
            }}
            verifyEmail={() => openVerification()}
            applyAsDoctor={() => {
              setRegistrationError("");
              setPage("register-doctor");
            }}
          />
        )}
        {page === "register-doctor" && (
          <RegistrationForm
            doctorRegistration
            hospitals={hospitals}
            hospitalError={hospitalQuery.error}
            busy={busy}
            error={registrationError}
            submit={(e) => registerAccount(e, "register-doctor")}
            switchPage={() => {
              setRegistrationError("");
              setPage("login");
            }}
            verifyEmail={() => openVerification()}
          />
        )}
        {page === "verify-email" && (
          <RegistrationVerification
            email={verificationEmail}
            api={api}
            back={() => {
              setNotice("");
              setPage("register");
            }}
            complete={(email) => {
              setVerificationEmail(email);
              setPage("password-login");
              setNotice("Email verified. You can now sign in.");
            }}
          />
        )}
        {page === "doctors" && (
          <main className="page" id="main-content" tabIndex={-1}>
            <DoctorSearch
              api={api}
              hospitals={hospitals}
              book={book}
              patient={canBook(session)}
              visitor={!session}
            />
          </main>
        )}
        {page === "doctor-detail" && route?.params.doctorId && (
          <DoctorDetail
            api={api}
            id={route.params.doctorId}
            membershipId={
              new URLSearchParams(location.search).get("membershipId") ??
              undefined
            }
            book={book}
            patient={canBook(session)}
            visitor={!session}
          />
        )}
        {page === "booking" && route?.params.doctorId && (
          <BookingById
            api={api}
            id={bookingDoctor?.publicId ?? route.params.doctorId}
            membershipId={
              new URLSearchParams(location.search).get("membershipId") ??
              bookingDoctor?.membershipId ??
              undefined
            }
            done={(id) => navigate(`/workspace/bookings/${id}`)}
          />
        )}
        {page === "doctor-approval" && session && (
          <DoctorApproval
            profile={session}
            hospital={selectedHospital}
            hospitals={hospitals}
            api={api}
            approved={(profile) => {
              setSession(profile);
              setPage("dashboard");
              void loadDoctors();
            }}
          />
        )}
        {page === "workspace" && session && canAccessTab(session, tab) && (
          <Dashboard
            key={session.email}
            initialTab={tab}
            onNavigate={(next: WorkspaceTab) => navigate(`/workspace/${next}`)}
            session={session}
            loadDoctors={loadDoctors}
            book={book}
            api={api}
            hospital={selectedHospital}
            hospitals={hospitals}
            selectHospital={chooseHospital}
            signOut={signOut}
          />
        )}
        {page === "not-found" && (
          <main id="main-content" tabIndex={-1} className="page">
            <h1>{t("app.notFound")}</h1>
            <button className="button" onClick={() => setPage("home")}>
              {t("app.home")}
            </button>
          </main>
        )}
      </Suspense>
      {page !== "home" && (
        <footer>✦ CareLink — Care should feel connected.</footer>
      )}
    </div>,
  );
}
