import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { formatDateTime } from "../../lib/format";
import type { Api } from "../../lib/api";
import type { Doctor, Hospital, Schemas } from "../../lib/types";
import { toDoctor } from "../../lib/doctors";
import { hospitalImageSources } from "../../lib/hospitals";
import { useCareQuery } from "../../lib/query";
import {
  Button,
  Input,
  Select,
  DatePicker,
} from "../../components/ui/Controls";
import {
  Card,
  Avatar,
  EmptyState,
  StatusPill,
} from "../../components/ui/Surfaces";
import {
  ScreenHeading,
  ResourcePage,
  ScreenState,
  useResourcePage,
} from "../../components/ui/ResourceScreen";
import { money } from "../../components/ui/WorkspaceDetails";
import { SpecialtyVisual } from "../booking/Booking";
function doctorLink(doctor: Doctor) {
  return `/doctors/${doctor.publicId ?? doctor.id}${doctor.membershipId ? `?membershipId=${doctor.membershipId}` : ""}`;
}
export function DoctorSearch({
  api,
  hospitals,
  book,
  patient,
  visitor,
}: {
  api: Api;
  hospitals: Hospital[];
  book: (doctor: Doctor) => void;
  patient: boolean;
  visitor: boolean;
}) {
  const [search, setSearch] = useSearchParams();
  const [filters, setFilters] = useState(() => Object.fromEntries(search));
  const params = Object.fromEntries(
    Object.entries(filters).filter(([, value]) => value),
  );
  const query = useResourcePage<Schemas["PublicDoctorSummary"]>(
    api,
    "/api/v1/doctors",
    ["directory", "doctor-search"],
    params,
    true,
    12,
  );
  function apply(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = Object.fromEntries(
      Array.from(new FormData(event.currentTarget), ([key, value]) => [
        key,
        String(value),
      ]).filter(([, value]) => value.trim()),
    );
    query.setPage(1);
    setFilters(values);
    setSearch(values, { replace: true });
  }
  return (
    <section>
      <ScreenHeading
        title="Find a doctor"
        description="Search by specialty, hospital, language and consultation preferences."
      />
      <Card>
        <form
          className="directory-filters"
          onSubmit={apply}
          key={JSON.stringify(search.toString())}
        >
          <Input
            name="specialty"
            label="Specialty"
            defaultValue={filters.specialty}
          />
          <Select
            name="hospital"
            label="Hospital"
            defaultValue={filters.hospital ?? ""}
          >
            <option value="">All hospitals</option>
            {hospitals.map((h) => (
              <option value={h.publicId} key={h.id}>
                {h.name}
              </option>
            ))}
          </Select>
          <Input
            name="language"
            label="Language"
            defaultValue={filters.language}
          />
          <Input
            type="number"
            name="minFee"
            label="Minimum fee"
            min={0}
            defaultValue={filters.minFee}
          />
          <Input
            type="number"
            name="maxFee"
            label="Maximum fee"
            min={0}
            defaultValue={filters.maxFee}
          />
          <Select
            name="mode"
            label="Visit mode"
            defaultValue={filters.mode ?? ""}
          >
            <option value="">Any mode</option>
            <option value="IN_PERSON">In person</option>
            <option value="VIDEO">Video</option>
          </Select>
          {patient && (
            <DatePicker
              name="availableBy"
              label="Available by"
              min={new Date().toISOString().slice(0, 10)}
              defaultValue={filters.availableBy}
            />
          )}
          <Select
            name="sort"
            label="Sort by"
            defaultValue={filters.sort ?? "name"}
          >
            <option value="name">Name</option>
            <option value="fee">Fee</option>
            <option value="experience">Experience</option>
            {patient && <option value="availability">Availability</option>}
          </Select>
          <div className="ui-actions">
            <Button type="submit">Search doctors</Button>
            <Button
              variant="secondary"
              onClick={() => {
                setFilters({});
                setSearch({}, { replace: true });
                query.setPage(1);
              }}
            >
              Clear filters
            </Button>
          </div>
        </form>
      </Card>
      <ResourcePage query={query} empty="No doctors match your filters.">
        {(rows) => (
          <div className="doctor-grid">
            {rows.flatMap((row) => {
              const doctor = toDoctor(row);
              return doctor
                ? [
                    <article className="doctor" key={doctor.id}>
                      <SpecialtyVisual specialty={doctor.specialization} />
                      <p className="specialty">{doctor.specialization}</p>
                      <h2>Dr. {doctor.fullName}</h2>
                      <p>{doctor.hospitalName ?? "CareLink"}</p>
                      <p>
                        {doctor.yearsOfExperience ?? 0} years of experience ·{" "}
                        {money(doctor.consultationFee)}
                      </p>
                      {doctor.languages?.length ? (
                        <p>{doctor.languages.join(", ")}</p>
                      ) : null}
                      {patient && doctor.nextAvailableDate && (
                        <p>Next available: {doctor.nextAvailableDate}</p>
                      )}
                      <div className="actions">
                        <Link className="outline" to={doctorLink(doctor)}>
                          View profile
                        </Link>
                        {(patient || visitor) && (
                          <Button onClick={() => book(doctor)}>
                            {patient ? "Book appointment" : "Sign in to book"}
                          </Button>
                        )}
                      </div>
                    </article>,
                  ]
                : [];
            })}
          </div>
        )}
      </ResourcePage>
    </section>
  );
}
export function DoctorDetail({
  api,
  id,
  membershipId,
  book,
  patient,
  visitor,
}: {
  api: Api;
  id: string;
  membershipId?: string;
  book: (doctor: Doctor) => void;
  patient: boolean;
  visitor: boolean;
}) {
  const query = useCareQuery(
    ["directory", "doctor", id, membershipId],
    (signal) =>
      api<Schemas["PublicDoctorSummary"]>(
        `/api/v1/doctors/${id}${membershipId ? `?membershipId=${membershipId}` : ""}`,
        { signal },
      ),
  );
  const doctor = query.data ? toDoctor(query.data) : null;
  const slots = useCareQuery(
    ["slots", id, membershipId, "preview"],
    (signal) =>
      api<{ content: Schemas["Slot"][] }>(
        `/api/v1/doctors/${id}/slots?size=3${membershipId ? `&membershipId=${membershipId}` : ""}`,
        { signal },
      ),
    patient && !!doctor,
  );
  return (
    <main className="page" id="main-content" tabIndex={-1}>
      <Link className="text-button" to="/doctors">
        Browse doctors
      </Link>
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {doctor && (
          <Card>
            <div className="section-head">
              <Avatar name={doctor.fullName} />
              <div>
                <h1>Dr. {doctor.fullName}</h1>
                <p>
                  {doctor.specialization} · {doctor.hospitalName}
                </p>
              </div>
            </div>
            <div className="resource-grid">
              <Card>
                <h2>About your doctor</h2>
                <p>{doctor.yearsOfExperience ?? 0} years of experience</p>
                <p>
                  Languages:{" "}
                  {doctor.languages?.join(", ") ||
                    "Contact the hospital for language preferences."}
                </p>
                <p>Consultation fee: {money(doctor.consultationFee)}</p>
                <p>
                  Visit modes:{" "}
                  {(doctor.modes ?? ["IN_PERSON"])
                    .map((mode) => mode.replaceAll("_", " "))
                    .join(", ")}
                </p>
              </Card>
              {patient && (
                <Card>
                  <h2>Next available times</h2>
                  <ScreenState
                    loading={slots.isLoading}
                    error={slots.error}
                    retry={slots.refresh}
                  >
                    {slots.data?.content.length ? (
                      slots.data.content.map((slot) => (
                        <p key={slot.id}>
                          {slot.startsAt ? formatDateTime(slot.startsAt) : ""}
                        </p>
                      ))
                    ) : (
                      <EmptyState title="No available times" />
                    )}
                  </ScreenState>
                </Card>
              )}
            </div>
            {(patient || visitor) && (
              <Button onClick={() => book(doctor)}>
                {patient ? "Book appointment" : "Sign in to book"}
              </Button>
            )}
          </Card>
        )}
      </ScreenState>
    </main>
  );
}
export function HospitalsDirectory({
  api,
  choose,
}: {
  api: Api;
  choose?: (id: string) => void;
}) {
  const query = useResourcePage<Schemas["PublicHospitalSummary"]>(
    api,
    "/api/v1/hospitals",
    ["directory", "hospital-list"],
  );
  return (
    <main id="main-content" tabIndex={-1} className="page">
      <ScreenHeading
        title="Explore hospitals"
        description="Find the hospital and care team that suit you."
      />
      <ResourcePage query={query} empty="No hospitals currently listed.">
        {(rows) => (
          <div className="hospital-grid">
            {rows.map((row) => {
              const sources = hospitalImageSources(row.imageUrl);
              return (
                <Card key={row.id}>
                  <picture>
                    {sources.avif && (
                      <source
                        type="image/avif"
                        srcSet={sources.avif}
                        sizes="(max-width: 540px) 100vw, 360px"
                      />
                    )}
                    {sources.webp && (
                      <source
                        type="image/webp"
                        srcSet={sources.webp}
                        sizes="(max-width: 540px) 100vw, 360px"
                      />
                    )}
                    <img
                      className="hospital-card-image"
                      src={sources.fallback}
                      alt=""
                      loading="lazy"
                      decoding="async"
                      width={768}
                      height={512}
                    />
                  </picture>
                  <h2>{row.name}</h2>
                  <p>{row.address}</p>
                  <p>{row.focus}</p>
                  <div className="actions">
                    <Link className="outline" to={`/hospitals/${row.id}`}>
                      View hospital
                    </Link>
                    {choose && row.slug && (
                      <Button onClick={() => choose(row.slug!)}>
                        Choose hospital
                      </Button>
                    )}
                  </div>
                </Card>
              );
            })}
          </div>
        )}
      </ResourcePage>
    </main>
  );
}
export function HospitalDetail({
  api,
  id,
  choose,
}: {
  api: Api;
  id: string;
  choose?: (id: string) => void;
}) {
  const query = useCareQuery(["directory", "hospital", id], (signal) =>
    api<Schemas["HospitalDetail"]>(`/api/v1/hospitals/${id}`, { signal }),
  );
  const hospital = query.data?.hospital;
  return (
    <main id="main-content" tabIndex={-1} className="page">
      <Link className="text-button" to="/hospitals">
        All hospitals
      </Link>
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {hospital && (
          <>
            <ScreenHeading
              title={hospital.name ?? "Hospital"}
              description={hospital.address}
            />
            <Card>
              <p>{hospital.focus}</p>
              {hospital.phone && (
                <p>
                  Contact:{" "}
                  <a href={`tel:${hospital.phone}`}>{hospital.phone}</a>
                </p>
              )}
              <p>Timezone: {hospital.timezone}</p>
              {Object.entries(hospital.hours ?? {}).map(([day, hours]) => (
                <p key={day}>
                  {day}: {String(hours)}
                </p>
              ))}
              <h2>Departments</h2>
              {query.data?.departments?.length ? (
                query.data.departments.map((department) => (
                  <div key={department.id}>
                    <h3>{department.name}</h3>
                    <p>{department.description}</p>
                  </div>
                ))
              ) : (
                <EmptyState title="No departments listed" />
              )}
              <div className="actions">
                <Link className="button" to={`/doctors?hospital=${id}`}>
                  Explore doctors
                </Link>
                {choose && hospital.slug && (
                  <Button
                    variant="secondary"
                    onClick={() => choose(hospital.slug!)}
                  >
                    Choose hospital
                  </Button>
                )}
              </div>
            </Card>
          </>
        )}
      </ScreenState>
    </main>
  );
}
export function LegalPage({ kind }: { kind: "terms" | "privacy" }) {
  return (
    <main className="page" id="main-content" tabIndex={-1}>
      <Card>
        <h1>{kind === "terms" ? "Terms of use" : "Privacy information"}</h1>
        <p>Version 2026-12-21 · CareLink pilot</p>
        {kind === "terms" ? (
          <>
            <h2>Using CareLink</h2>
            <p>
              CareLink connects patients and hospital care teams for appointment
              management and follow-up. Provide accurate information, keep your
              account secure, and use the service for its intended care
              workflow.
            </p>
            <h2>Appointments and payments</h2>
            <p>
              Availability and cancellation policies are shown during booking.
              Simulated payments are labelled and do not collect real money.
            </p>
            <h2>Urgent care</h2>
            <p>
              For emergencies, contact the appropriate local emergency service
              or hospital directly.
            </p>
          </>
        ) : (
          <>
            <h2>Your information</h2>
            <p>
              CareLink stores the account, profile, appointments and care
              records needed to provide the service. Access is restricted to
              authorized care team members and account holders according to
              their roles.
            </p>
            <h2>Account controls</h2>
            <p>
              Patients can manage their information and request an export or
              account deletion from their profile. Requests are recorded for
              review.
            </p>
            <h2>Notifications</h2>
            <p>
              CareLink sends account and appointment messages to your verified
              address.
            </p>
          </>
        )}
        <p className="muted">
          These pilot terms and privacy information require operator review
          before public deployment.
        </p>
        <Link to="/">Return to CareLink</Link>
      </Card>
    </main>
  );
}
