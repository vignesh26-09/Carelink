import { lazy, Suspense } from "react";
import { Button } from "../../components/ui/Controls";
import { Drawer } from "../../components/ui/Surfaces";
const AppointmentScreens = lazy(() =>
  import("../../features/appointments/AppointmentScreens").then((m) => ({
    default: m.AppointmentScreens,
  })),
);
const Invoices = lazy(() =>
  import("../../features/appointments/AppointmentScreens").then((m) => ({
    default: m.Invoices,
  })),
);
const PatientHealth = lazy(() =>
  import("../../features/patient/PatientWorkspace").then((m) => ({
    default: m.PatientHealth,
  })),
);
const Family = lazy(() =>
  import("../../features/patient/PatientWorkspace").then((m) => ({
    default: m.Family,
  })),
);
const MedicalRecords = lazy(() =>
  import("../../features/patient/PatientWorkspace").then((m) => ({
    default: m.MedicalRecords,
  })),
);
const DataRequests = lazy(() =>
  import("../../features/patient/PatientWorkspace").then((m) => ({
    default: m.DataRequests,
  })),
);
const DoctorSearch = lazy(() =>
  import("../../features/public/Directory").then((m) => ({
    default: m.DoctorSearch,
  })),
);
const TodayQueue = lazy(() =>
  import("../../features/doctor/DoctorWorkspace").then((m) => ({
    default: m.TodayQueue,
  })),
);
const ProfessionalDetails = lazy(() =>
  import("../../features/doctor/DoctorWorkspace").then((m) => ({
    default: m.ProfessionalDetails,
  })),
);
const Memberships = lazy(() =>
  import("../../features/doctor/DoctorWorkspace").then((m) => ({
    default: m.Memberships,
  })),
);
const WeeklyAvailability = lazy(() =>
  import("../../features/doctor/DoctorWorkspace").then((m) => ({
    default: m.WeeklyAvailability,
  })),
);
const DoctorPatients = lazy(() =>
  import("../../features/doctor/DoctorWorkspace").then((m) => ({
    default: m.DoctorPatients,
  })),
);
const Earnings = lazy(() =>
  import("../../features/doctor/DoctorWorkspace").then((m) => ({
    default: m.Earnings,
  })),
);
const HospitalDepartments = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.HospitalDepartments,
  })),
);
const HospitalSettings = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.HospitalSettings,
  })),
);
const PlatformHospitals = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.PlatformHospitals,
  })),
);
const StaffAccounts = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.StaffAccounts,
  })),
);
const PlatformAdministrators = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.PlatformAdministrators,
  })),
);
const DoctorMembershipReview = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.DoctorMembershipReview,
  })),
);
const HospitalReports = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.HospitalReports,
  })),
);
const AuditLog = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.AuditLog,
  })),
);
const PlatformMetrics = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.PlatformMetrics,
  })),
);
const WalkIn = lazy(() =>
  import("../../features/admin/Administration").then((m) => ({
    default: m.WalkIn,
  })),
);
const NotificationCenter = lazy(
  () => import("../../features/notifications/NotificationCenter"),
);
import { ThemeToggle } from "../theme";
import { Avatar, DropdownMenu, Skeleton } from "../../components/ui/Surfaces";
import type { Api } from "../../lib/api";
import {
  errorMessage,
  formValues,
  type Appointment,
  type Doctor,
  type DashboardStats,
  type Profile,
  type Hospital,
  type Role,
  type Refresh,
  type FormEvent,
  type Medicine,
  type MedicineRow,
  type Invoice as InvoiceData,
  type Slot,
  type Account,
  type Patient,
} from "../../lib/types";
import { workspaceTabs, scope, type WorkspaceTab } from "../../lib/permissions";
import { hospitalImage } from "../../lib/hospitals";
import { useState } from "react";
import { useCareQuery } from "../../lib/query";
import NotificationBell from "../../features/notifications/NotificationBell";
import AccountProfile from "../../features/account/AccountProfile";
import "../../styles/workspaces.css";
import { DoctorApplications } from "../../features/admin/AccountAdministration";
import { ErrorBox, Metric, money } from "../../components/ui/WorkspaceDetails";
import { VisitList } from "../../features/appointments/Visits";
import Schedule from "../../features/doctor/Schedule";
import Accounts from "../../features/admin/Accounts";
export default function Dashboard({
  session,
  initialTab,
  onNavigate,
  loadDoctors,
  book,
  api,
  hospital,
  hospitals,
  selectHospital,
  signOut,
}: {
  session: Profile;
  initialTab: WorkspaceTab;
  onNavigate: (tab: WorkspaceTab) => void;
  loadDoctors: Refresh;
  book: (doctor: Doctor) => void;
  api: Api;
  hospital: Hospital | null;
  hospitals: Hospital[];
  selectHospital: (id: string) => void;
  signOut: () => Promise<void>;
}) {
  const tab = initialTab;
  const [bookingFilter, setBookingFilter] = useState("ALL");
  const [mobileOpen, setMobileOpen] = useState(false);
  const role = session.role;
  const patient = role === "PATIENT";
  const doctor = role === "DOCTOR";
  const admin = role === "CLINIC_ADMIN";
  const hospitalAdmin = admin && Boolean(session.hospitalId);
  const staff = role === "STAFF";
  const reviewOnly = hospitalAdmin || session.masterAdmin || staff;
  const live = useCareQuery(["workspace", session.email], async (signal) => {
    const [visits, stats, profile, approvals] = await Promise.all([
      reviewOnly
        ? []
        : api<Appointment[]>(
            admin ? "/api/appointments" : "/api/appointments/my",
            { signal },
          ),
      session.masterAdmin
        ? api<DashboardStats>("/api/v1/platform/metrics", { signal })
        : reviewOnly
          ? null
          : api<DashboardStats>("/api/dashboard", { signal }),
      api<Profile>("/api/auth/me", { signal }),
      admin
        ? api<{ pendingApprovals: number }>(
            "/api/admin/doctor-applications/count",
            { signal },
          )
        : null,
    ]);
    return { visits, stats, profile, approvals };
  });
  const { visits, stats, profile = session, approvals } = live.data ?? {};
  const { error, refresh } = live;
  const tabLabels: Record<WorkspaceTab, string> = {
    overview: "Dashboard",
    profile: "My profile",
    doctors: "Doctors",
    bookings: patient ? "My bookings" : "Appointments",
    invoices: patient ? "Medicines & invoices" : "Invoices & earnings",
    schedule: "Availability",
    applications: "Doctor applications",
    accounts: "Doctors & patients",
    network: "Hospital network",
    administrators: "Administrators",
    family: "Family",
    records: "Medical records",
    notifications: "Notifications",
    patients: "Patients",
    memberships: "Memberships",
    departments: "Departments",
    staff: "Staff",
    hospital: "Hospital settings",
    reports: "Reports",
    audit: "Audit log",
    "walk-in": "Walk-in booking",
    "clinic-doctors": "Doctors",
    metrics: "Platform metrics",
  };
  const tabs = workspaceTabs(session).map(
    (key) => [key, tabLabels[key]] as const,
  );
  const accountName = profile.fullName || "My account";
  const roleLabel = staff
    ? "Staff"
    : patient
      ? "Patient"
      : doctor
        ? "Doctor"
        : hospitalAdmin
          ? "Hospital administrator"
          : "Platform administrator";
  const visitProps = { role, api, refresh, demo: stats?.demoPaymentsEnabled };

  function open(next: WorkspaceTab, filter = "ALL") {
    setBookingFilter(filter);
    onNavigate(next);
    setMobileOpen(false);
    window.scrollTo(0, 0);
  }

  return (
    <div className="workspace">
      <header className="workspace-topbar">
        <div className="workspace-identity">
          <div className="dashboard-brand">
            <span aria-hidden="true">✦</span>
            <strong>
              {admin && !hospitalAdmin
                ? "CareLink administration"
                : (hospital?.name ?? "CareLink")}
            </strong>
          </div>
          {patient && hospitals.length > 0 && (
            <DropdownMenu
              trigger={
                <button
                  type="button"
                  className="hospital-chip"
                  aria-label="Switch hospital"
                >
                  Switch hospital <span aria-hidden="true">{"\u2304"}</span>
                </button>
              }
              items={hospitals.map((item) => ({
                label: item.name,
                onSelect: () => selectHospital(item.id),
              }))}
            />
          )}
          {doctor && (
            <button
              type="button"
              className="workspace-queue"
              onClick={() => open("bookings", "PENDING")}
            >
              <strong>{stats?.pendingAppointments ?? "…"}</strong> Pending
              appointments
            </button>
          )}
          {admin && (
            <button
              type="button"
              className="workspace-queue"
              onClick={() => open("applications")}
            >
              <strong>{approvals?.pendingApprovals ?? "…"}</strong> Pending
              approvals
            </button>
          )}
        </div>
        <ThemeToggle />
        <NotificationBell api={api} />
        <DropdownMenu
          trigger={
            <button className="dashboard-user" type="button">
              <span className="sr-only">View profile for</span>
              <Avatar name={accountName} />
              <span>
                <strong>{accountName}</strong>
                <small>{roleLabel}</small>
              </span>
            </button>
          }
          items={[
            { label: "My profile", onSelect: () => open("profile") },
            { label: "Sign out", onSelect: () => void signOut() },
          ]}
        />
      </header>
      <nav className="workspace-navigation" aria-label="Dashboard sections">
        {tabs.map(([key, label]) => (
          <button
            key={key}
            aria-current={tab === key ? "page" : undefined}
            onClick={() => open(key)}
          >
            {label}
          </button>
        ))}
      </nav>
      <nav
        className="mobile-workspace-nav"
        aria-label="Mobile workspace navigation"
      >
        {tabs.slice(0, 3).map(([key, label]) => (
          <Button
            key={key}
            variant={tab === key ? "primary" : "ghost"}
            aria-current={tab === key ? "page" : undefined}
            onClick={() => open(key)}
          >
            {label}
          </Button>
        ))}
        {tabs.length > 3 && (
          <Drawer
            open={mobileOpen}
            onOpenChange={setMobileOpen}
            title="Workspace navigation"
            trigger={<Button variant="ghost">More</Button>}
          >
            <div className="resource-list">
              {tabs.slice(3).map(([key, label]) => (
                <Button
                  key={key}
                  variant={tab === key ? "primary" : "secondary"}
                  onClick={() => open(key)}
                >
                  {label}
                </Button>
              ))}
            </div>
          </Drawer>
        )}
      </nav>
      <main
        id="main-content"
        tabIndex={-1}
        className="workspace-main workspace-content"
      >
        <Suspense fallback={<Skeleton label="Loading workspace" lines={4} />}>
          {live.isLoading && <Skeleton label="Loading workspace" lines={4} />}
          {error && (
            <div className="workspace-sync">
              <ErrorBox error={error} />
              <button className="text-button" onClick={refresh}>
                Refresh now
              </button>
            </div>
          )}
          {tab === "overview" && (
            <>
              <section className="workspace-welcome">
                <div>
                  <p className="eyebrow">{roleLabel} workspace</p>
                  <h1>
                    Welcome, {doctor ? "Dr. " : ""}
                    {profile.fullName || "there"}
                  </h1>
                  <p>
                    {patient
                      ? "Manage your visits and keep your care details up to date."
                      : doctor
                        ? "Review appointment requests and continue patient consultations."
                        : staff
                          ? "Manage walk-in booking and patient check-in."
                          : hospitalAdmin
                            ? "Review applications for your hospital."
                            : "Track outstanding approvals and manage CareLink accounts."}
                  </p>
                  <button
                    className="button"
                    onClick={() =>
                      open(
                        staff
                          ? "walk-in"
                          : patient
                            ? "doctors"
                            : doctor
                              ? "bookings"
                              : "applications",
                      )
                    }
                  >
                    {staff
                      ? "Book a walk-in visit"
                      : patient
                        ? "Find a doctor"
                        : doctor
                          ? "View appointments"
                          : "View approval queue"}
                  </button>
                </div>
                <img
                  src={hospitalImage(hospital)}
                  alt=""
                  width="768"
                  height="512"
                />
              </section>
              {patient && (
                <div className="resource-grid">
                  <Button variant="secondary" onClick={() => open("records")}>
                    Medical records
                  </Button>
                  <Button variant="secondary" onClick={() => open("family")}>
                    Family members
                  </Button>
                  <Button variant="secondary" onClick={() => open("invoices")}>
                    Invoices
                  </Button>
                </div>
              )}
              {doctor && <TodayQueue api={api} />}
              {staff && (
                <div className="actions">
                  <Button onClick={() => open("bookings")}>
                    Appointments and check-in
                  </Button>
                </div>
              )}
              {hospitalAdmin && (
                <div className="actions">
                  <Button onClick={() => open("reports")}>
                    Hospital reports
                  </Button>
                  <Button variant="secondary" onClick={() => open("staff")}>
                    Manage staff
                  </Button>
                </div>
              )}
              {session.masterAdmin && (
                <div className="metrics">
                  <Metric
                    label="Patients consulted"
                    value={stats?.patientsConsulted}
                  />
                  <Metric
                    label="Completed visits"
                    value={stats?.completedVisits}
                  />
                  <Metric
                    label="Pending appointments"
                    value={stats?.pendingAppointments}
                  />
                </div>
              )}
              {staff ? null : reviewOnly ? (
                <div className="workspace-summary">
                  <Metric
                    label="Doctor applications ready for review"
                    value={approvals?.pendingApprovals}
                  />
                  <button
                    className="outline"
                    onClick={() =>
                      open(
                        session.masterAdmin ? "administrators" : "applications",
                      )
                    }
                  >
                    {session.masterAdmin
                      ? "Manage hospital administrators"
                      : "Review doctor applications"}
                  </button>
                </div>
              ) : (
                <>
                  <div className="metrics workspace-metrics">
                    <Metric
                      label="Awaiting confirmation"
                      value={stats?.pendingAppointments}
                    />
                    <Metric label="In consultation" value={stats?.inProgress} />
                    <Metric
                      label="Completed consultations"
                      value={stats?.completedVisits}
                    />
                  </div>
                  {!patient && (
                    <details className="workspace-insights">
                      <summary>Consultation outcomes</summary>
                      <div className="metrics workspace-metrics">
                        <Metric
                          label="Patients consulted"
                          value={stats?.patientsConsulted}
                        />
                        <Metric
                          label="Patient-reported recoveries"
                          value={stats?.patientsReportedRecovered}
                        />
                        <Metric
                          label="In-person referrals"
                          value={stats?.inPersonReferrals}
                        />
                      </div>
                    </details>
                  )}
                  <section className="dashboard-section">
                    <div className="section-head">
                      <h2>
                        {patient ? "Recent visits" : "Recent appointments"}
                      </h2>
                      <button
                        className="text-button"
                        onClick={() => open("bookings")}
                      >
                        View all appointments
                      </button>
                    </div>
                    <VisitList
                      visits={visits?.slice(-3).reverse()}
                      {...visitProps}
                      compact
                      onOpen={() => open("bookings")}
                    />
                  </section>
                </>
              )}
            </>
          )}
          {tab === "profile" && (
            <>
              <AccountProfile
                profile={profile}
                roleLabel={roleLabel}
                hospital={hospital}
                api={api}
                refresh={refresh}
                signOut={signOut}
              />
              {patient && (
                <div className="resource-list">
                  <PatientHealth api={api} />
                  <DataRequests api={api} />
                </div>
              )}
              {doctor && <ProfessionalDetails api={api} profile={profile} />}
            </>
          )}
          {tab === "network" && session.masterAdmin && (
            <PlatformHospitals
              api={api}
              refresh={async () => {
                await loadDoctors();
                await refresh();
              }}
            />
          )}
          {tab === "doctors" && (
            <DoctorSearch
              api={api}
              hospitals={hospitals}
              book={book}
              patient={patient}
              visitor={false}
            />
          )}
          {tab === "bookings" && (
            <AppointmentScreens
              key={bookingFilter}
              api={api}
              profile={profile}
              initialFilter={bookingFilter}
              demo={stats?.demoPaymentsEnabled}
            />
          )}
          {tab === "invoices" &&
            (patient ? (
              <Invoices
                api={api}
                profile={profile}
                demo={Boolean(stats?.demoPaymentsEnabled)}
              />
            ) : doctor ? (
              <Earnings api={api} />
            ) : (
              <VisitList
                visits={visits?.filter((a) => a.invoice)}
                {...visitProps}
              />
            ))}
          {tab === "schedule" && (
            <>
              <h1>Availability</h1>
              <WeeklyAvailability api={api} />
              <Schedule api={api} visits={visits ?? []} refresh={refresh} />
            </>
          )}
          {tab === "family" && patient && <Family api={api} />}
          {tab === "records" && patient && <MedicalRecords api={api} />}
          {tab === "memberships" && doctor && (
            <>
              <h1>Hospital memberships</h1>
              <Memberships api={api} hospitals={hospitals} />
            </>
          )}
          {tab === "patients" && doctor && <DoctorPatients api={api} />}
          {tab === "notifications" && <NotificationCenter api={api} />}
          {tab === "applications" &&
            (session.masterAdmin ? (
              <section>
                <h1>Doctor applications</h1>
                <Metric
                  label="Applications ready for hospital review"
                  value={approvals?.pendingApprovals}
                />
                <p>
                  Each hospital administrator reviews applications for their
                  hospital.
                </p>
                <Button onClick={() => open("administrators")}>
                  Manage hospital administrators
                </Button>
              </section>
            ) : hospitalAdmin ? (
              <DoctorMembershipReview
                api={api}
                refresh={async () => {
                  await loadDoctors();
                  await refresh();
                }}
              />
            ) : (
              <DoctorApplications api={api} loadDoctors={loadDoctors} />
            ))}
          {tab === "accounts" && admin && !reviewOnly && (
            <Accounts api={api} loadDoctors={loadDoctors} />
          )}
          {tab === "administrators" && session.masterAdmin && (
            <PlatformAdministrators api={api} hospitals={hospitals} />
          )}
          {tab === "clinic-doctors" && hospitalAdmin && (
            <DoctorMembershipReview
              approved
              api={api}
              refresh={async () => {
                await loadDoctors();
                await refresh();
              }}
            />
          )}
          {tab === "departments" && hospitalAdmin && (
            <HospitalDepartments api={api} />
          )}
          {tab === "staff" && hospitalAdmin && <StaffAccounts api={api} />}
          {tab === "hospital" && hospitalAdmin && (
            <HospitalSettings api={api} />
          )}
          {tab === "reports" && hospitalAdmin && <HospitalReports api={api} />}
          {tab === "audit" && (hospitalAdmin || session.masterAdmin) && (
            <AuditLog api={api} platform={session.masterAdmin} />
          )}
          {tab === "metrics" && session.masterAdmin && (
            <PlatformMetrics api={api} />
          )}
          {tab === "walk-in" && staff && <WalkIn api={api} profile={profile} />}
        </Suspense>
      </main>
    </div>
  );
}
