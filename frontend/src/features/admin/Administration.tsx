import { lazy, Suspense, useState } from "react";
import type { Api } from "../../lib/api";
import type { Profile, Hospital, Schemas, PublicSlot } from "../../lib/types";
import { errorMessage } from "../../lib/types";
import { useCareQuery } from "../../lib/query";
import {
  Button,
  Input,
  Select,
  SlotPicker,
  Textarea,
} from "../../components/ui/Controls";
import {
  Card,
  ConfirmDialog,
  DataTable,
  Dialog,
  ErrorState,
  Skeleton,
  StatCard,
  StatusPill,
  EmptyState,
} from "../../components/ui/Surfaces";
const Chart = lazy(() =>
  import("../../components/ui/Chart").then((m) => ({ default: m.Chart })),
);
import {
  ActionFeedback,
  CrudRecords,
  RecordForm,
  ResourcePage,
  ScreenHeading,
  ScreenState,
  download,
  useAction,
  useResourcePage,
  type FieldSpec,
} from "../../components/ui/ResourceScreen";
import { money, date } from "../../components/ui/WorkspaceDetails";
const departmentFields: FieldSpec[] = [
  { name: "name", label: "Department name", required: true, maxLength: 120 },
  {
    name: "description",
    label: "Description",
    type: "textarea",
    maxLength: 2000,
  },
];
const hospitalFields: FieldSpec[] = [
  { name: "name", label: "Hospital name", required: true, maxLength: 120 },
  { name: "address", label: "Address", required: true, maxLength: 255 },
  { name: "focus", label: "Care focus", required: true, maxLength: 120 },
  { name: "phone", label: "Phone", type: "tel", maxLength: 32 },
  { name: "timezone", label: "Timezone", required: true, maxLength: 64 },
];
export function HospitalDepartments({ api }: { api: Api }) {
  return (
    <>
      <ScreenHeading title="Departments" />
      <CrudRecords<Schemas["Department"]>
        api={api}
        path="/api/v1/admin/departments"
        queryKey="admin-departments"
        title="Hospital departments"
        fields={departmentFields}
        summary={(row) => (
          <>
            <h3>{row.name}</h3>
            <p>{row.description}</p>
          </>
        )}
      />
    </>
  );
}
export function HospitalSettings({ api }: { api: Api }) {
  const query = useCareQuery(["directory", "own-hospital"], (signal) =>
    api<Schemas["Hospital"]>("/api/v1/admin/hospital", { signal }),
  );
  const action = useAction(api, query.refresh);
  return (
    <>
      <ScreenHeading title="Hospital settings" />
      <Card>
        <ActionFeedback {...action} />
        <ScreenState
          loading={query.isLoading}
          error={query.error}
          retry={query.refresh}
        >
          {query.data && (
            <RecordForm
              fields={hospitalFields}
              initial={query.data}
              busy={action.busy}
              onSubmit={(values) =>
                action.run("/api/v1/admin/hospital", "PUT", values)
              }
            />
          )}
        </ScreenState>
      </Card>
    </>
  );
}
export function PlatformHospitals({
  api,
  refresh,
}: {
  api: Api;
  refresh: () => void | Promise<unknown>;
}) {
  const path = "/api/v1/platform/hospitals";
  const query = useResourcePage<Schemas["Hospital"]>(api, path, [
    "directory",
    "platform-hospitals",
  ]);
  const action = useAction(api, async () => {
    await query.refresh();
    await refresh();
  });
  const [edit, setEdit] = useState<Schemas["Hospital"] | "new" | null>(null);
  return (
    <>
      <ScreenHeading
        title="Hospital network"
        action={<Button onClick={() => setEdit("new")}>Add hospital</Button>}
      />
      <ActionFeedback {...action} />
      {edit && (
        <Card>
          <h2>{edit === "new" ? "Create hospital" : "Edit hospital"}</h2>
          <RecordForm
            fields={hospitalFields}
            initial={edit === "new" ? { timezone: "Asia/Kolkata" } : edit}
            busy={action.busy}
            onCancel={() => setEdit(null)}
            onSubmit={async (values) => {
              await action.run(
                edit === "new" ? path : `${path}/${edit.id}`,
                edit === "new" ? "POST" : "PUT",
                values,
              );
              setEdit(null);
            }}
          />
        </Card>
      )}
      <ResourcePage query={query}>
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <Card key={row.id}>
                <div className="section-head">
                  <div>
                    <h2>{row.name}</h2>
                    <p>
                      {row.address} · {row.focus}
                    </p>
                  </div>
                  <StatusPill status={row.status ?? "UNKNOWN"} />
                </div>
                <div className="actions">
                  <Button variant="secondary" onClick={() => setEdit(row)}>
                    Edit
                  </Button>
                  <ConfirmDialog
                    title={
                      row.status === "ACTIVE"
                        ? "Deactivate hospital?"
                        : "Activate hospital?"
                    }
                    description="This changes whether the hospital appears in the active directory."
                    danger={row.status === "ACTIVE"}
                    trigger={
                      <Button variant="secondary">
                        {row.status === "ACTIVE" ? "Deactivate" : "Activate"}
                      </Button>
                    }
                    onConfirm={() =>
                      action.run(`${path}/${row.id}/status`, "PATCH", {
                        active: row.status !== "ACTIVE",
                      })
                    }
                  />
                </div>
              </Card>
            ))}
          </div>
        )}
      </ResourcePage>
    </>
  );
}
export function StaffAccounts({ api }: { api: Api }) {
  const path = "/api/v1/admin/staff";
  const query = useResourcePage<Schemas["Staff"]>(api, path, [
    "accounts",
    "staff",
  ]);
  const action = useAction(api, query.refresh);
  const [create, setCreate] = useState(false);
  const fields: FieldSpec[] = [
    { name: "name", label: "Staff name", required: true, maxLength: 100 },
    {
      name: "email",
      label: "Email",
      type: "email",
      required: true,
      maxLength: 254,
    },
    {
      name: "password",
      label: "Initial password (12 characters minimum)",
      type: "password",
      required: true,
      maxLength: 72,
    },
    { name: "phone", label: "Phone", type: "tel", maxLength: 32 },
    { name: "qualification", label: "Qualification", maxLength: 160 },
  ];
  return (
    <>
      <ScreenHeading
        title="Staff"
        description="Manage front-desk accounts for your hospital."
        action={
          <Button onClick={() => setCreate(!create)}>
            Create staff account
          </Button>
        }
      />
      <ActionFeedback {...action} />
      {create && (
        <Card>
          <RecordForm
            fields={fields}
            busy={action.busy}
            onCancel={() => setCreate(false)}
            onSubmit={async (values) => {
              await action.run(path, "POST", values);
              setCreate(false);
            }}
          />
        </Card>
      )}
      <ResourcePage query={query}>
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <Card key={row.id}>
                <div className="section-head">
                  <div>
                    <h3>{row.name}</h3>
                    <p>{row.email}</p>
                    <p>{row.phone}</p>
                  </div>
                  <StatusPill status={row.active ? "ACTIVE" : "INACTIVE"} />
                </div>
                <ConfirmDialog
                  title={
                    row.active
                      ? "Deactivate staff account?"
                      : "Reactivate staff account?"
                  }
                  description="Change the account's access to this hospital."
                  trigger={
                    <Button variant="secondary">
                      {row.active ? "Deactivate" : "Reactivate"}
                    </Button>
                  }
                  onConfirm={() =>
                    action.run(`${path}/${row.id}`, "PATCH", {
                      active: !row.active,
                    })
                  }
                />
              </Card>
            ))}
          </div>
        )}
      </ResourcePage>
    </>
  );
}
export function PlatformAdministrators({
  api,
  hospitals,
}: {
  api: Api;
  hospitals: Hospital[];
}) {
  const path = "/api/v1/platform/administrators";
  const query = useResourcePage<Schemas["Administrator"]>(api, path, [
    "accounts",
    "administrators",
  ]);
  const action = useAction(api, query.refresh);
  const [create, setCreate] = useState(false),
    [assignment, setAssignment] = useState<Schemas["Administrator"] | null>(
      null,
    );
  const hospitalField: FieldSpec = {
    name: "hospitalId",
    label: "Hospital",
    type: "select",
    required: true,
    options: hospitals.map((h) => ({ value: h.publicId, label: h.name })),
  };
  return (
    <>
      <ScreenHeading
        title="Hospital administrators"
        action={
          <Button
            disabled={!hospitals.length}
            onClick={() => setCreate(!create)}
          >
            Create administrator
          </Button>
        }
      />
      <ActionFeedback {...action} />
      {create && (
        <Card>
          <RecordForm
            fields={[
              {
                name: "email",
                label: "Email",
                type: "email",
                required: true,
                maxLength: 254,
              },
              {
                name: "password",
                label: "Initial password (12 characters minimum)",
                type: "password",
                required: true,
                maxLength: 72,
              },
              hospitalField,
            ]}
            busy={action.busy}
            onCancel={() => setCreate(false)}
            onSubmit={async (values) => {
              await action.run(path, "POST", values);
              setCreate(false);
            }}
          />
        </Card>
      )}
      <ResourcePage query={query}>
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <Card key={row.id}>
                <div className="section-head">
                  <div>
                    <h3>{row.email}</h3>
                    <p>
                      {hospitals.find((h) => h.publicId === row.hospitalId)
                        ?.name ?? "Unassigned or inactive hospital"}
                    </p>
                  </div>
                  <StatusPill status={row.active ? "ACTIVE" : "INACTIVE"} />
                </div>
                <div className="actions">
                  <Button
                    variant="secondary"
                    onClick={() => setAssignment(row)}
                  >
                    Assign hospital
                  </Button>
                  <ConfirmDialog
                    title={
                      row.active
                        ? "Deactivate administrator?"
                        : "Reactivate administrator?"
                    }
                    description="This changes administrator access."
                    trigger={
                      <Button variant="secondary">
                        {row.active ? "Deactivate" : "Reactivate"}
                      </Button>
                    }
                    onConfirm={() =>
                      action.run(`${path}/${row.id}/status`, "PATCH", {
                        active: !row.active,
                      })
                    }
                  />
                </div>
              </Card>
            ))}
          </div>
        )}
      </ResourcePage>
      <Dialog
        open={!!assignment}
        onOpenChange={(open) => {
          if (!open) setAssignment(null);
        }}
        title="Assign hospital"
        description="The administrator's existing session will be revoked."
      >
        {assignment && (
          <>
            <ActionFeedback {...action} />
            <RecordForm
              fields={[hospitalField]}
              initial={{ hospitalId: assignment.hospitalId ?? "" }}
              busy={action.busy}
              onSubmit={async (values) => {
                await action.run(
                  `${path}/${assignment.id}/hospital`,
                  "PATCH",
                  values,
                );
                setAssignment(null);
              }}
            />
          </>
        )}
      </Dialog>
    </>
  );
}
export function DoctorMembershipReview({
  api,
  refresh,
  approved = false,
}: {
  api: Api;
  refresh: () => void | Promise<unknown>;
  approved?: boolean;
}) {
  const path = approved
    ? "/api/v1/admin/doctors"
    : "/api/v1/admin/doctor-applications";
  const query = useResourcePage<Schemas["DoctorMembershipApplication"]>(
    api,
    path,
    ["applications", approved ? "doctors" : "pending"],
  );
  const action = useAction(api, async () => {
    await query.refresh();
    await refresh();
  });
  const [decision, setDecision] = useState<{
      id: string;
      type: "reject" | "suspend";
    } | null>(null),
    [reason, setReason] = useState(""),
    [error, setError] = useState("");
  return (
    <>
      <ScreenHeading
        title={approved ? "Doctor memberships" : "Doctor applications"}
        description={
          approved
            ? "Manage clinical access for your hospital."
            : "Review verified applications and certificates for your hospital."
        }
      />
      <ActionFeedback {...action} />
      {error && <ErrorState message={error} />}
      <ResourcePage
        query={query}
        empty={
          approved ? "No reviewed memberships." : "No pending applications."
        }
      >
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <Card key={row.id}>
                <div className="section-head">
                  <div>
                    <h3>Dr. {row.fullName}</h3>
                    <p>{row.specialty}</p>
                    <p>
                      {row.verified
                        ? "Email verified"
                        : "Email verification pending"}
                    </p>
                  </div>
                  <StatusPill status={row.status ?? "PENDING"} />
                </div>
                <div className="actions">
                  {!approved && row.certificateUploaded && (
                    <Button
                      variant="secondary"
                      onClick={async () => {
                        try {
                          await download(
                            api,
                            `${path}/${row.id}/certificate`,
                            "CareLink-certificate",
                          );
                          setError("");
                        } catch (e) {
                          setError(errorMessage(e));
                        }
                      }}
                    >
                      Download certificate
                    </Button>
                  )}
                  {!approved && (
                    <>
                      <ConfirmDialog
                        title="Approve doctor?"
                        description="Confirm you reviewed the certificate and registration details."
                        trigger={
                          <Button
                            disabled={!row.verified || !row.certificateUploaded}
                          >
                            Approve
                          </Button>
                        }
                        onConfirm={() =>
                          action.run(`${path}/${row.id}/approve`, "POST")
                        }
                      />
                      <Button
                        variant="danger"
                        onClick={() => {
                          setDecision({ id: row.id!, type: "reject" });
                          setReason("");
                        }}
                      >
                        Reject
                      </Button>
                    </>
                  )}
                  {approved && row.status === "APPROVED" && (
                    <Button
                      variant="danger"
                      onClick={() => {
                        setDecision({ id: row.id!, type: "suspend" });
                        setReason("");
                      }}
                    >
                      Suspend
                    </Button>
                  )}
                  {approved && row.status === "SUSPENDED" && (
                    <ConfirmDialog
                      title="Reinstate doctor?"
                      description="Restore approved access to this hospital."
                      trigger={<Button>Reinstate</Button>}
                      onConfirm={() =>
                        action.run(`${path}/${row.id}/reinstate`, "POST")
                      }
                    />
                  )}
                </div>
              </Card>
            ))}
          </div>
        )}
      </ResourcePage>
      <Dialog
        open={!!decision}
        onOpenChange={(open) => {
          if (!open) setDecision(null);
        }}
        title={
          decision?.type === "suspend" ? "Suspend doctor" : "Reject application"
        }
        description="A reason will be recorded and the doctor will be notified."
      >
        <ActionFeedback {...action} />
        <Textarea
          label="Reason"
          value={reason}
          required
          maxLength={1000}
          onChange={(event) => setReason(event.target.value)}
        />
        <Button
          variant="danger"
          disabled={!reason.trim()}
          loading={action.busy}
          onClick={async () => {
            if (decision)
              try {
                await action.run(
                  `${path}/${decision.id}/${decision.type}`,
                  "POST",
                  { reason },
                );
                setDecision(null);
              } catch {
                /* feedback */
              }
          }}
        >
          Confirm decision
        </Button>
      </Dialog>
    </>
  );
}
function today() {
  return new Date().toISOString().slice(0, 10);
}
function lastWeek() {
  return new Date(Date.now() - 6 * 86400000).toISOString().slice(0, 10);
}
export function HospitalReports({ api }: { api: Api }) {
  const [from, setFrom] = useState(lastWeek()),
    [to, setTo] = useState(today()),
    [error, setError] = useState("");
  const query = useResourcePage<Schemas["Daily"]>(
    api,
    "/api/v1/admin/reports",
    ["workspace", "reports"],
    { from, to },
    true,
    31,
  );
  return (
    <>
      <ScreenHeading
        title="Hospital reports"
        description="Review visits, completion, no-show counts and revenue."
      />
      <Card>
        <div className="directory-filters">
          <Input
            type="date"
            label="From"
            value={from}
            onChange={(e) => {
              setFrom(e.target.value);
              query.setPage(1);
            }}
          />
          <Input
            type="date"
            label="To"
            value={to}
            onChange={(e) => {
              setTo(e.target.value);
              query.setPage(1);
            }}
          />
          <Button
            variant="secondary"
            onClick={async () => {
              try {
                await download(
                  api,
                  `/api/v1/admin/reports/export?${new URLSearchParams({ from, to })}`,
                  "CareLink-report.csv",
                );
                setError("");
              } catch (e) {
                setError(errorMessage(e));
              }
            }}
          >
            Export CSV
          </Button>
        </div>
        {error && <ErrorState message={error} />}
      </Card>
      <ResourcePage query={query}>
        {(rows) => (
          <>
            <div className="metrics">
              <StatCard
                label="Appointments on this page"
                value={rows.reduce(
                  (sum, row) => sum + (row.appointments ?? 0),
                  0,
                )}
              />
              <StatCard
                label="Completed on this page"
                value={rows.reduce((sum, row) => sum + (row.completed ?? 0), 0)}
              />
              <StatCard
                label="No-shows on this page"
                value={rows.reduce((sum, row) => sum + (row.noShows ?? 0), 0)}
              />
            </div>
            <Card>
              <Suspense fallback={<Skeleton label="Loading chart" />}>
                <Chart
                  title="Appointments per day"
                  points={rows.map((row) => ({
                    label: row.date ?? "",
                    value: row.appointments ?? 0,
                  }))}
                />
              </Suspense>
            </Card>
            <Card>
              <DataTable
                caption="Daily hospital reports"
                rows={rows}
                columns={[
                  {
                    key: "date",
                    label: "Date",
                    value: (row) => row.date ?? "",
                  },
                  {
                    key: "appointments",
                    label: "Appointments",
                    value: (row) => row.appointments ?? 0,
                  },
                  {
                    key: "completed",
                    label: "Completed",
                    value: (row) => row.completed ?? 0,
                  },
                  {
                    key: "noShows",
                    label: "No-shows",
                    value: (row) => row.noShows ?? 0,
                  },
                  {
                    key: "revenue",
                    label: "Revenue",
                    value: (row) => money(row.revenue),
                  },
                ]}
                rowKey={(row) => row.date ?? ""}
              />
            </Card>
          </>
        )}
      </ResourcePage>
    </>
  );
}
export function AuditLog({ api, platform }: { api: Api; platform: boolean }) {
  const [filters, setFilters] = useState<Record<string, string>>({}),
    [error, setError] = useState("");
  const path = platform ? "/api/v1/platform/audit" : "/api/v1/admin/audit";
  const query = useResourcePage<Schemas["AuditEntry"]>(
    api,
    path,
    ["audit", platform],
    filters,
  );
  return (
    <>
      <ScreenHeading
        title="Audit log"
        description="Search administrative and access events."
      />
      <Card>
        <form
          className="directory-filters"
          onSubmit={(event) => {
            event.preventDefault();
            const values = Object.fromEntries(
              Array.from(new FormData(event.currentTarget), ([key, value]) => [
                key,
                String(value),
              ]).filter(([, value]) => value),
            );
            for (const field of ["from", "to"])
              if (values[field])
                values[field] = new Date(
                  `${values[field]}T${field === "from" ? "00:00:00" : "23:59:59"}`,
                ).toISOString();
            setFilters(values);
            query.setPage(1);
          }}
        >
          <Input label="Action" name="action" />
          <Input label="Entity type" name="entityType" />
          <Input label="Actor UUID" name="actorId" />
          <Input label="Entity UUID" name="entityId" />
          <Input label="From date" name="from" type="date" />
          <Input label="To date" name="to" type="date" />
          <Button type="submit">Search audit log</Button>
          {!platform && (
            <Button
              variant="secondary"
              disabled={!filters.from || !filters.to}
              onClick={async () => {
                try {
                  await download(
                    api,
                    `${path}/export?${new URLSearchParams({ from: filters.from, to: filters.to })}`,
                    "CareLink-audit.csv",
                  );
                  setError("");
                } catch (e) {
                  setError(errorMessage(e));
                }
              }}
            >
              Export date range
            </Button>
          )}
        </form>
        {error && <ErrorState message={error} />}
      </Card>
      <ResourcePage query={query}>
        {(rows) => (
          <DataTable
            caption="Audit events"
            rows={rows}
            columns={[
              {
                key: "time",
                label: "Time",
                value: (row) => date(row.occurredAt),
              },
              {
                key: "action",
                label: "Action",
                value: (row) => row.action ?? "",
              },
              { key: "role", label: "Role", value: (row) => row.role ?? "" },
              {
                key: "entity",
                label: "Entity type",
                value: (row) => row.entityType ?? "",
              },
              {
                key: "actor",
                label: "Actor",
                value: (row) => row.actorId ?? "",
              },
              {
                key: "entityId",
                label: "Entity ID",
                value: (row) => row.entityId ?? "",
              },
            ]}
            rowKey={(row) => row.id ?? ""}
          />
        )}
      </ResourcePage>
    </>
  );
}
export function PlatformMetrics({ api }: { api: Api }) {
  const query = useCareQuery(["workspace", "platform-metrics"], (signal) =>
    api<Schemas["Dashboard"]>("/api/v1/platform/metrics", { signal }),
  );
  const health = useCareQuery(["workspace", "health"], (signal) =>
    api<{ status: string }>("/actuator/health/readiness", { signal }),
  );
  return (
    <>
      <ScreenHeading title="Platform metrics" />
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {query.data && (
          <div className="metrics">
            <StatCard
              label="Patients consulted"
              value={query.data.patientsConsulted}
            />
            <StatCard
              label="Completed visits"
              value={query.data.completedVisits}
            />
            <StatCard
              label="Pending appointments"
              value={query.data.pendingAppointments}
            />
            <StatCard
              label="Outstanding payments"
              value={money(query.data.outstanding)}
            />
          </div>
        )}
      </ScreenState>
      <Card>
        <h2>System health</h2>
        <ScreenState
          loading={health.isLoading}
          error={health.error}
          retry={health.refresh}
        >
          {health.data && (
            <StatusPill
              status={health.data.status === "UP" ? "APPROVED" : "DANGER"}
            >
              {health.data.status}
            </StatusPill>
          )}
        </ScreenState>
      </Card>
    </>
  );
}
export function WalkIn({ api, profile }: { api: Api; profile: Profile }) {
  const [email, setEmail] = useState(""),
    [patient, setPatient] = useState<{ id: string; fullName: string } | null>(
      null,
    ),
    [doctor, setDoctor] = useState(""),
    [slot, setSlot] = useState(""),
    [reason, setReason] = useState("");
  const action = useAction(api);
  const directory = useResourcePage<Schemas["PublicDoctorSummary"]>(
    api,
    "/api/v1/doctors",
    ["directory", "staff"],
    { hospital: profile.hospitalId ?? "" },
    !!profile.hospitalId,
    20,
  );
  const slots = useResourcePage<PublicSlot>(
    api,
    "/api/v1/staff/slots",
    ["slots", "staff", doctor],
    { doctorId: doctor },
    !!doctor,
    20,
  );
  return (
    <>
      <ScreenHeading
        title="Front desk walk-in booking"
        description="Find a verified patient by email and select an available appointment at your hospital."
      />
      <Card>
        <ActionFeedback {...action} />
        <Input
          type="email"
          label="Patient email"
          value={email}
          onChange={(e) => {
            setEmail(e.target.value);
            setPatient(null);
          }}
        />
        <Button
          loading={action.busy}
          disabled={!email.includes("@")}
          onClick={async () => {
            try {
              setPatient(
                await action.run("/api/v1/staff/patient-lookup", "POST", {
                  email,
                }),
              );
            } catch {
              /* feedback */
            }
          }}
        >
          Find patient
        </Button>
        {patient && (
          <>
            <h3>{patient.fullName}</h3>
            <ResourcePage query={directory}>
              {(rows) => (
                <Select
                  label="Doctor"
                  value={doctor}
                  onChange={(e) => {
                    setDoctor(e.target.value);
                    setSlot("");
                    slots.setPage(1);
                  }}
                >
                  <option value="">Choose doctor</option>
                  {rows.map((row) => (
                    <option value={row.id} key={row.membershipId ?? row.id}>
                      {row.name} · {row.specialty}
                    </option>
                  ))}
                </Select>
              )}
            </ResourcePage>
            {doctor && (
              <ResourcePage
                query={slots}
                empty="No free slots for this doctor."
              >
                {(rows) => (
                  <SlotPicker slots={rows} value={slot} onChange={setSlot} />
                )}
              </ResourcePage>
            )}
            <Textarea
              label="Reason for visit"
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              maxLength={255}
            />
            <Button
              loading={action.busy}
              disabled={!slot || !reason.trim()}
              onClick={async () => {
                try {
                  await action.run("/api/v1/staff/walk-in", "POST", {
                    patientId: patient.id,
                    slotId: slot,
                    reason,
                  });
                  setPatient(null);
                  setSlot("");
                  setReason("");
                  await slots.refresh();
                } catch {
                  /* feedback */
                }
              }}
            >
              Book walk-in appointment
            </Button>
          </>
        )}
      </Card>
    </>
  );
}
