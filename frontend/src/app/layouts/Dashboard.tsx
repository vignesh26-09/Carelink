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
import {
  AdministratorAccounts,
  DoctorApplications,
} from "../../features/admin/AccountAdministration";
import { ErrorBox, Metric, money } from "../../components/ui/WorkspaceDetails";
import HospitalNetwork from "../../features/hospital/HospitalNetwork";
import { Bookings, VisitList } from "../../features/appointments/Visits";
import Schedule from "../../features/doctor/Schedule";
import Accounts from "../../features/admin/Accounts";
import Doctors from "../../features/booking/WorkspaceDoctors";
export default function Dashboard({
  session,
  initialTab,
  onNavigate,
  doctors,
  doctorError,
  loadDoctors,
  book,
  api,
  hospital,
  hospitals,
  addHospital,
  selectHospital,
  signOut,
}: {
  session: Profile;
  initialTab: WorkspaceTab;
  onNavigate: (tab: WorkspaceTab) => void;
  doctors: Doctor[];
  doctorError: string;
  loadDoctors: Refresh;
  book: (doctor: Doctor) => void;
  api: Api;
  hospital: Hospital | null;
  hospitals: Hospital[];
  addHospital: (values: {
    name: string;
    place: string;
    focus: string;
  }) => Promise<void>;
  selectHospital: (id: string) => void;
  signOut: () => Promise<void>;
}) {
  const tab = initialTab;
  const [bookingFilter, setBookingFilter] = useState("ALL");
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
      reviewOnly ? null : api<DashboardStats>("/api/dashboard", { signal }),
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
      <main
        id="main-content"
        tabIndex={-1}
        className="workspace-main workspace-content"
      >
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
                        ? "View your account and hospital assignment."
                        : hospitalAdmin
                          ? "Review applications for your hospital."
                          : "Track outstanding approvals and manage CareLink accounts."}
                </p>
                <button
                  className="button"
                  onClick={() =>
                    open(
                      staff
                        ? "profile"
                        : patient
                          ? "doctors"
                          : doctor
                            ? "bookings"
                            : "applications",
                    )
                  }
                >
                  {staff
                    ? "View profile"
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
                    <h2>{patient ? "Recent visits" : "Recent appointments"}</h2>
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
          <AccountProfile
            profile={profile}
            roleLabel={roleLabel}
            hospital={hospital}
            api={api}
            refresh={refresh}
            signOut={signOut}
          />
        )}
        {tab === "network" && session.masterAdmin && (
          <HospitalNetwork hospitals={hospitals} addHospital={addHospital} />
        )}
        {tab === "doctors" && (
          <section>
            <h1>Find your doctor</h1>
            <Doctors doctors={doctors} book={book} error={doctorError} />
          </section>
        )}
        {tab === "bookings" && (
          <Bookings
            key={bookingFilter}
            initialFilter={bookingFilter}
            visits={visits}
            {...visitProps}
          />
        )}
        {tab === "invoices" && (
          <section>
            <h1>{patient ? "Medicines & invoices" : "Invoices & earnings"}</h1>
            <p className="demo-banner">
              Demo payment mode. No money is collected and no medicine is
              dispatched.
            </p>
            <div className="metrics">
              <Metric
                label={
                  patient ? "Doctor fees (demo paid)" : "Doctor earnings (demo)"
                }
                value={stats && money(stats.demoDoctorEarnings)}
              />
              <Metric
                label="Medicine charges (demo paid)"
                value={stats && money(stats.demoMedicineRevenue)}
              />
              <Metric
                label="Total demo payments"
                value={stats && money(stats.demoGrossRevenue)}
              />
              <Metric
                label="Outstanding"
                value={stats && money(stats.outstanding)}
              />
            </div>
            <VisitList
              visits={visits?.filter((a) => a.invoice)}
              {...visitProps}
            />
          </section>
        )}
        {tab === "schedule" && (
          <Schedule api={api} visits={visits || []} refresh={refresh} />
        )}
        {tab === "applications" &&
          (session.masterAdmin ? (
            <section>
              <h1>Doctor applications</h1>
              <Metric
                label="Applications ready for hospital review"
                value={approvals?.pendingApprovals}
              />
              <p>
                Each hospital administrator reviews the applications assigned to
                their hospital.
              </p>
              <button className="button" onClick={() => open("administrators")}>
                Manage hospital administrators
              </button>
            </section>
          ) : (
            <DoctorApplications api={api} loadDoctors={loadDoctors} />
          ))}
        {tab === "accounts" && admin && !reviewOnly && (
          <Accounts api={api} loadDoctors={loadDoctors} />
        )}
        {tab === "administrators" && session.masterAdmin && (
          <AdministratorAccounts api={api} hospitals={hospitals} />
        )}
      </main>
    </div>
  );
}
