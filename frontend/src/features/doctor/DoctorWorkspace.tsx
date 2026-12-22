import { useState } from "react";
import { Link } from "react-router-dom";
import type { Api } from "../../lib/api";
import type { Hospital, Profile, Schemas } from "../../lib/types";
import { useCareQuery } from "../../lib/query";
import { Button, Select, Checkbox } from "../../components/ui/Controls";
import {
  Card,
  ConfirmDialog,
  StatusPill,
  StatCard,
  EmptyState,
  ErrorState,
} from "../../components/ui/Surfaces";
import {
  ActionFeedback,
  RecordForm,
  ResourcePage,
  ScreenHeading,
  ScreenState,
  useAction,
  useResourcePage,
  type FieldSpec,
} from "../../components/ui/ResourceScreen";
import { date, money } from "../../components/ui/WorkspaceDetails";
export function TodayQueue({ api }: { api: Api }) {
  const query = useResourcePage<Schemas["QueueItem"]>(
    api,
    "/api/v1/doctor/today-queue",
    ["appointments", "today"],
  );
  return (
    <section>
      <h2>Today's queue</h2>
      <ResourcePage query={query} empty="No appointments in today's queue.">
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <Card key={row.id}>
                <div className="section-head">
                  <div>
                    <h3>{row.dependentName ?? row.patientName}</h3>
                    <p>
                      {date(row.startsAt)} ? {row.mode?.replaceAll("_", " ")}
                    </p>
                  </div>
                  <StatusPill status={row.status ?? "REQUESTED"} />
                </div>
                <Link className="button" to={`/workspace/bookings/${row.id}`}>
                  {row.status === "IN_PROGRESS"
                    ? "Continue consultation"
                    : "Open appointment"}
                </Link>
              </Card>
            ))}
          </div>
        )}
      </ResourcePage>
    </section>
  );
}
const professionalFields: FieldSpec[] = [
  { name: "name", label: "Professional name", required: true, maxLength: 100 },
  { name: "specialty", label: "Specialty", required: true, maxLength: 120 },
  {
    name: "registrationNumber",
    label: "Medical registration number",
    maxLength: 100,
  },
  {
    name: "qualifications",
    label: "Qualifications",
    type: "textarea",
    maxLength: 1000,
  },
  {
    name: "languages",
    label: "Languages (separated by commas)",
    maxLength: 800,
  },
  {
    name: "bio",
    label: "Professional biography",
    type: "textarea",
    maxLength: 3000,
  },
  {
    name: "experience",
    label: "Years of experience",
    type: "number",
    required: true,
    min: 0,
    max: 100,
  },
  {
    name: "fee",
    label: "Consultation fee (INR)",
    type: "number",
    step: "0.01",
    required: true,
    min: 0.01,
    max: 100000,
  },
  { name: "phone", label: "Phone", type: "tel", maxLength: 32 },
];
export function ProfessionalDetails({
  api,
  profile,
}: {
  api: Api;
  profile: Profile;
}) {
  const query = useCareQuery(["profile", "professional"], (signal) =>
    api<Schemas["ProfessionalProfile"]>("/api/v1/doctor/profile", { signal }),
  );
  const action = useAction(api, query.refresh);
  return (
    <Card>
      <h2>Professional details</h2>
      <ActionFeedback {...action} />
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {query.data && (
          <RecordForm
            fields={professionalFields}
            initial={{
              ...query.data,
              languages: query.data.languages?.join(", ") ?? "",
              phone: profile.contactNumber,
            }}
            busy={action.busy}
            onSubmit={(values) =>
              action.run("/api/v1/doctor/profile", "PUT", {
                ...values,
                languages: String(values.languages ?? "")
                  .split(",")
                  .map((value) => value.trim())
                  .filter(Boolean),
                photo: query.data?.photo ?? null,
              })
            }
          />
        )}
      </ScreenState>
    </Card>
  );
}
export function Memberships({
  api,
  hospitals,
}: {
  api: Api;
  hospitals: Hospital[];
}) {
  const query = useResourcePage<Schemas["Membership"]>(
    api,
    "/api/v1/doctor/memberships",
    ["profile", "memberships"],
  );
  const action = useAction(api, query.refresh);
  const [hospital, setHospital] = useState(""),
    [show, setShow] = useState(false),
    [video, setVideo] = useState(false),
    [inPerson, setInPerson] = useState(true);
  const departments = useCareQuery(
    ["directory", "departments", hospital],
    (signal) =>
      api<Schemas["HospitalDetail"]>(`/api/v1/hospitals/${hospital}`, {
        signal,
      }),
    !!hospital,
  );
  return (
    <Card>
      <div className="section-head">
        <h2>Hospital memberships</h2>
        <Button variant="secondary" onClick={() => setShow(!show)}>
          Apply to a hospital
        </Button>
      </div>
      <ActionFeedback {...action} />
      {show && (
        <div className="resource-form">
          <Select
            label="Hospital"
            value={hospital}
            onChange={(e) => setHospital(e.target.value)}
          >
            <option value="">Choose hospital</option>
            {hospitals.map((h) => (
              <option key={h.id} value={h.publicId}>
                {h.name}
              </option>
            ))}
          </Select>
          {departments.error && (
            <ErrorState
              message={departments.error}
              retry={departments.refresh}
            />
          )}
          <Checkbox
            label="In person"
            checked={inPerson}
            onChange={(e) => setInPerson(e.target.checked)}
          />
          <Checkbox
            label="Video"
            checked={video}
            onChange={(e) => setVideo(e.target.checked)}
          />
          {hospital && (
            <RecordForm
              key={hospital}
              fields={[
                {
                  name: "departmentId",
                  label: "Department",
                  type: "select",
                  nullable: true,
                  options: (departments.data?.departments ?? [])
                    .filter((row) => row.id && row.name)
                    .map((row) => ({ value: row.id!, label: row.name! })),
                },
                {
                  name: "fee",
                  label: "Consultation fee (INR)",
                  type: "number",
                  required: true,
                  min: 0.01,
                  max: 100000,
                  step: "0.01",
                },
              ]}
              busy={action.busy}
              submitLabel="Submit application"
              onSubmit={async (values) => {
                if (!inPerson && !video)
                  throw new Error("Choose at least one visit mode.");
                await action.run("/api/v1/doctor/memberships", "POST", {
                  ...values,
                  hospitalId: hospital,
                  modes: [
                    ...(inPerson ? ["IN_PERSON"] : []),
                    ...(video ? ["VIDEO"] : []),
                  ],
                });
                setShow(false);
              }}
            />
          )}
        </div>
      )}
      <ResourcePage query={query} empty="No hospital memberships yet.">
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <article className="resource-row" key={row.id}>
                <div>
                  <h3>{row.hospital}</h3>
                  <p>{money(row.fee)}</p>
                </div>
                <StatusPill status={row.status ?? "PENDING"} />
              </article>
            ))}
          </div>
        )}
      </ResourcePage>
    </Card>
  );
}
const weekdays = [
  "Monday",
  "Tuesday",
  "Wednesday",
  "Thursday",
  "Friday",
  "Saturday",
  "Sunday",
].map((label, index) => ({ label, value: String(index + 1) }));
export function WeeklyAvailability({ api }: { api: Api }) {
  const memberships = useResourcePage<Schemas["Membership"]>(
    api,
    "/api/v1/doctor/memberships",
    ["profile", "memberships"],
    {},
    true,
    20,
  );
  const [chosen, setChosen] = useState("");
  const approved = memberships.items.filter(
    (row) => row.status === "APPROVED" && row.id,
  );
  const membership = chosen || approved[0]?.id || "";
  return (
    <Card>
      <h2>Weekly availability and leave</h2>
      <ResourcePage query={memberships} empty="No hospital memberships.">
        {() =>
          approved.length ? (
            <Select
              label="Hospital membership"
              value={membership}
              onChange={(event) => setChosen(event.target.value)}
            >
              {approved.map((row) => (
                <option value={row.id} key={row.id}>
                  {row.hospital}
                </option>
              ))}
            </Select>
          ) : (
            <EmptyState
              title="No approved hospital memberships"
              detail="You can set single availability slots using the existing schedule below."
            />
          )
        }
      </ResourcePage>
      {membership && (
        <MembershipSchedule
          key={membership}
          membership={membership}
          api={api}
        />
      )}
    </Card>
  );
}
const availabilityFields: FieldSpec[] = [
  {
    name: "weekday",
    label: "Day of week",
    type: "select",
    options: weekdays,
    required: true,
  },
  { name: "start", label: "Start time", type: "time", required: true },
  { name: "end", label: "End time", type: "time", required: true },
  {
    name: "slotMinutes",
    label: "Duration (minutes)",
    type: "number",
    min: 5,
    max: 120,
    required: true,
  },
  { name: "validFrom", label: "Valid from", type: "date", required: true },
  {
    name: "validTo",
    label: "Valid until (optional)",
    type: "date",
    nullable: true,
  },
];
const exceptionFields: FieldSpec[] = [
  { name: "startsAt", label: "Starts", type: "datetime-local", required: true },
  { name: "endsAt", label: "Ends", type: "datetime-local", required: true },
  {
    name: "type",
    label: "Exception type",
    type: "select",
    required: true,
    options: [
      { value: "LEAVE", label: "Leave" },
      { value: "EXTRA_HOURS", label: "Extra hours" },
    ],
  },
  { name: "note", label: "Note (optional)", type: "textarea", maxLength: 500 },
];
function MembershipSchedule({
  api,
  membership,
}: {
  api: Api;
  membership: string;
}) {
  const base = `/api/v1/doctor/memberships/${membership}`;
  const rules = useResourcePage<Schemas["Rule"]>(
    api,
    base + "/availability-rules",
    ["schedule", membership, "rules"],
  );
  const exceptions = useResourcePage<Schemas["ExceptionSummary"]>(
    api,
    base + "/availability-exceptions",
    ["schedule", membership, "exceptions"],
  );
  const action = useAction(api, async () => {
    await Promise.all([rules.refresh(), exceptions.refresh()]);
  });
  return (
    <div className="resource-grid">
      <section>
        <h3>Weekly rules</h3>
        <RecordForm
          fields={availabilityFields}
          initial={{
            slotMinutes: 30,
            validFrom: new Date().toISOString().slice(0, 10),
          }}
          busy={action.busy}
          submitLabel="Add rule"
          onSubmit={(values) =>
            action.run(base + "/availability-rules", "POST", {
              ...values,
              weekday: Number(values.weekday),
            })
          }
        />
        <ActionFeedback {...action} />
        <ResourcePage query={rules}>
          {(rows) => (
            <div className="resource-list">
              {rows.map((row) => (
                <article key={row.id} className="resource-row">
                  <div>
                    <strong>
                      {
                        weekdays.find(
                          (day) => Number(day.value) === row.weekday,
                        )?.label
                      }{" "}
                      {row.start} - {row.end}
                    </strong>
                    <p>
                      {row.slotMinutes} minute slots ? from {row.validFrom}
                    </p>
                  </div>
                  <ConfirmDialog
                    title="Remove availability rule?"
                    description="Remove this recurring schedule for future slots."
                    trigger={<Button variant="danger">Remove</Button>}
                    onConfirm={() =>
                      action.run(
                        `${base}/availability-rules/${row.id}`,
                        "DELETE",
                      )
                    }
                  />
                </article>
              ))}
            </div>
          )}
        </ResourcePage>
      </section>
      <section>
        <h3>Leave and extra hours</h3>
        <RecordForm
          fields={exceptionFields}
          busy={action.busy}
          submitLabel="Add exception"
          onSubmit={(values) =>
            action.run(base + "/availability-exceptions", "POST", {
              ...values,
              startsAt: new Date(String(values.startsAt)).toISOString(),
              endsAt: new Date(String(values.endsAt)).toISOString(),
            })
          }
        />
        <ResourcePage query={exceptions}>
          {(rows) => (
            <div className="resource-list">
              {rows.map((row) => (
                <article className="resource-row" key={row.id}>
                  <div>
                    <h3>{row.type?.replaceAll("_", " ")}</h3>
                    <p>
                      {date(row.startsAt)} - {date(row.endsAt)}
                    </p>
                    {row.note && <p>{row.note}</p>}
                  </div>
                  <ConfirmDialog
                    title="Remove exception?"
                    description="Remove this schedule exception."
                    trigger={<Button variant="danger">Remove</Button>}
                    onConfirm={() =>
                      action.run(
                        `${base}/availability-exceptions/${row.id}`,
                        "DELETE",
                      )
                    }
                  />
                </article>
              ))}
            </div>
          )}
        </ResourcePage>
      </section>
    </div>
  );
}
export function DoctorPatients({ api }: { api: Api }) {
  const query = useResourcePage<Schemas["Patient"]>(
    api,
    "/api/v1/doctor/patients",
    ["appointments", "doctor-patients"],
  );
  const [patient, setPatient] = useState<Schemas["Patient"] | null>(null);
  return (
    <>
      <ScreenHeading
        title="Patients seen"
        description="Review consultations for patients treated by you."
      />
      {patient ? (
        <PatientHistory
          api={api}
          patient={patient}
          close={() => setPatient(null)}
        />
      ) : (
        <ResourcePage query={query} empty="No completed patient visits.">
          {(rows) => (
            <div className="resource-list">
              {rows.map((row) => (
                <Card key={row.id}>
                  <h3>{row.fullName}</h3>
                  <p>Last visit: {date(row.lastVisit)}</p>
                  <Button variant="secondary" onClick={() => setPatient(row)}>
                    View history
                  </Button>
                </Card>
              ))}
            </div>
          )}
        </ResourcePage>
      )}
    </>
  );
}
function PatientHistory({
  api,
  patient,
  close,
}: {
  api: Api;
  patient: Schemas["Patient"];
  close: () => void;
}) {
  const query = useResourcePage<Schemas["Visit"]>(
    api,
    `/api/v1/doctor/patients/${patient.id}/history`,
    ["appointments", "history", patient.id],
  );
  return (
    <Card>
      <div className="section-head">
        <h2>{patient.fullName}</h2>
        <Button variant="ghost" onClick={close}>
          Back to patients
        </Button>
      </div>
      <ResourcePage query={query}>
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <article key={row.id} className="resource-row">
                <div>
                  <p>{date(row.startsAt)}</p>
                  <p>{row.diagnosis}</p>
                  <StatusPill status={row.status ?? "COMPLETED"} />
                </div>
                <Link className="outline" to={`/workspace/bookings/${row.id}`}>
                  Open visit
                </Link>
              </article>
            ))}
          </div>
        )}
      </ResourcePage>
    </Card>
  );
}
export function Earnings({ api }: { api: Api }) {
  const query = useCareQuery(["billing", "earnings"], (signal) =>
    api<Schemas["Dashboard"]>("/api/v1/doctor/earnings", { signal }),
  );
  return (
    <>
      <ScreenHeading
        title="Earnings"
        description="Consultation and invoice totals for your account."
      />
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {query.data && (
          <div className="metrics">
            <StatCard
              label="Recorded doctor fees"
              value={money(query.data.demoDoctorEarnings)}
            />
            <StatCard
              label="Outstanding invoices"
              value={money(query.data.outstanding)}
            />
            <StatCard
              label="Completed visits"
              value={query.data.completedVisits ?? 0}
            />
          </div>
        )}
      </ScreenState>
    </>
  );
}
