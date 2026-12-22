import { useState } from "react";
import type { Api } from "../../lib/api";
import type { Schemas } from "../../lib/types";
import { errorMessage } from "../../lib/types";
import { useCareQuery } from "../../lib/query";
import {
  Button,
  Checkbox,
  Select,
  FileUpload,
} from "../../components/ui/Controls";
import {
  Card,
  ConfirmDialog,
  ErrorState,
  EmptyState,
  StatusPill,
  Timeline,
} from "../../components/ui/Surfaces";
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
import { Link } from "react-router-dom";
export const policyVersion = "2026-12-21";
const genders = ["Female", "Male", "Other", "Prefer not to say"].map(
  (value) => ({ value, label: value }),
);
const bloodGroups = [
  "A+",
  "A-",
  "B+",
  "B-",
  "AB+",
  "AB-",
  "O+",
  "O-",
  "Unknown",
].map((value) => ({ value, label: value }));
const profileFields: FieldSpec[] = [
  { name: "fullName", label: "Full name", required: true, maxLength: 100 },
  {
    name: "dateOfBirth",
    label: "Date of birth",
    type: "date",
    max: new Date().toISOString().slice(0, 10),
    nullable: true,
  },
  {
    name: "gender",
    label: "Gender",
    type: "select",
    options: genders,
    nullable: true,
  },
  {
    name: "bloodGroup",
    label: "Blood group",
    type: "select",
    options: bloodGroups,
    required: true,
  },
  { name: "phone", label: "Phone number", type: "tel", maxLength: 32 },
  { name: "address", label: "Address", type: "textarea", maxLength: 500 },
  {
    name: "allergies",
    label: "Allergies (optional)",
    type: "textarea",
    maxLength: 2000,
  },
  {
    name: "conditions",
    label: "Chronic conditions (optional)",
    type: "textarea",
    maxLength: 2000,
  },
];
export function PatientHealth({ api }: { api: Api }) {
  const query = useCareQuery(["profile", "health"], (signal) =>
    api<Schemas["Profile"]>("/api/v1/patient/profile", { signal }),
  );
  const action = useAction(api, query.refresh);
  return (
    <Card>
      <h2>Health and contact details</h2>
      <p className="muted">
        Keep your care team informed. Sensitive health information is optional.
      </p>
      <ActionFeedback {...action} />
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {query.data && (
          <RecordForm
            fields={profileFields}
            initial={query.data}
            onSubmit={(values) =>
              action.run("/api/v1/patient/profile", "PUT", values)
            }
            busy={action.busy}
          />
        )}
      </ScreenState>
      <ConsentPanel api={api} />
    </Card>
  );
}
type Consent = { type: string; version: string; acceptedAt: string };
export function ConsentPanel({
  api,
  onComplete,
}: {
  api: Api;
  onComplete?: () => void;
}) {
  const query = useCareQuery(["profile", "consents"], (signal) =>
    api<{ content: Consent[] }>("/api/v1/patient/consents?size=100", {
      signal,
    }),
  );
  const action = useAction(api, query.refresh);
  const [terms, setTerms] = useState(false),
    [privacy, setPrivacy] = useState(false);
  const accepted = (type: string) =>
    query.data?.content.some(
      (item) => item.type === type && item.version === policyVersion,
    ) ?? false;
  async function save() {
    try {
      if (!accepted("TERMS") && terms)
        await action.run("/api/v1/patient/consents", "POST", {
          type: "TERMS",
          version: policyVersion,
        });
      if (!accepted("PRIVACY") && privacy)
        await action.run("/api/v1/patient/consents", "POST", {
          type: "PRIVACY",
          version: policyVersion,
        });
      onComplete?.();
    } catch {
      /* ActionFeedback displays errors. */
    }
  }
  return (
    <section className="consent-panel">
      <h2>Terms and privacy</h2>
      <p>
        Review{" "}
        <Link to="/terms" target="_blank" rel="noopener">
          the terms
        </Link>{" "}
        and{" "}
        <Link to="/privacy" target="_blank" rel="noopener">
          privacy information
        </Link>{" "}
        (version {policyVersion}).
      </p>
      <ScreenState
        loading={query.isLoading}
        error={query.error}
        retry={query.refresh}
      >
        {query.data && (
          <>
            {accepted("TERMS") ? (
              <p>
                <StatusPill status="APPROVED">Terms accepted</StatusPill>
              </p>
            ) : (
              <Checkbox
                label="I accept the terms of use"
                checked={terms}
                onChange={(event) => setTerms(event.target.checked)}
              />
            )}
            {accepted("PRIVACY") ? (
              <p>
                <StatusPill status="APPROVED">Privacy accepted</StatusPill>
              </p>
            ) : (
              <Checkbox
                label="I accept the privacy notice"
                checked={privacy}
                onChange={(event) => setPrivacy(event.target.checked)}
              />
            )}
            <Button
              loading={action.busy}
              disabled={
                (!accepted("TERMS") && !terms) ||
                (!accepted("PRIVACY") && !privacy)
              }
              onClick={save}
            >
              {onComplete ? "Continue" : "Save consent"}
            </Button>
          </>
        )}
      </ScreenState>
      <ActionFeedback {...action} />
    </section>
  );
}
const dependentFields: FieldSpec[] = [
  {
    name: "fullName",
    label: "Family member name",
    required: true,
    maxLength: 100,
  },
  { name: "relation", label: "Relationship", required: true, maxLength: 32 },
  {
    name: "dateOfBirth",
    label: "Date of birth",
    type: "date",
    required: true,
    max: new Date().toISOString().slice(0, 10),
  },
  {
    name: "gender",
    label: "Gender",
    type: "select",
    options: genders,
    nullable: true,
  },
];
const contactFields: FieldSpec[] = [
  { name: "fullName", label: "Contact name", required: true, maxLength: 100 },
  { name: "relation", label: "Relationship", required: true, maxLength: 32 },
  {
    name: "phone",
    label: "Phone number",
    type: "tel",
    required: true,
    maxLength: 32,
  },
];
export function Family({ api }: { api: Api }) {
  return (
    <>
      <ScreenHeading
        title="Family and emergency contacts"
        description="Manage dependents for appointments and your emergency contacts."
      />
      <div className="resource-grid">
        <CrudRecords<Schemas["Dependent"]>
          api={api}
          path="/api/v1/patient/dependents"
          queryKey="dependents"
          title="Family members"
          fields={dependentFields}
          summary={(row) => (
            <>
              <h3>{row.fullName}</h3>
              <p>
                {row.relation} ? {row.dateOfBirth}
              </p>
            </>
          )}
        />
        <CrudRecords<Schemas["EmergencyContact"]>
          api={api}
          path="/api/v1/patient/emergency-contacts"
          queryKey="emergency-contacts"
          title="Emergency contacts"
          fields={contactFields}
          summary={(row) => (
            <>
              <h3>{row.fullName}</h3>
              <p>
                {row.relation} ? {row.phone}
              </p>
            </>
          )}
        />
      </div>
    </>
  );
}
const historyFields: FieldSpec[] = [
  {
    name: "date",
    label: "Date",
    type: "date",
    required: true,
    max: new Date().toISOString().slice(0, 10),
  },
  {
    name: "category",
    label: "Category",
    type: "select",
    required: true,
    options: ["ALLERGY", "CONDITION", "MEDICATION", "OTHER"].map((value) => ({
      value,
      label: value.toLowerCase(),
    })),
  },
  {
    name: "description",
    label: "Medical history entry",
    type: "textarea",
    required: true,
    maxLength: 2000,
  },
];
export function MedicalRecords({ api }: { api: Api }) {
  const timeline = useResourcePage<Schemas["TimelineItem"]>(
    api,
    "/api/v1/patient/medical-records",
    ["records", "timeline"],
  );
  return (
    <>
      <ScreenHeading
        title="Medical records"
        description="Review your care timeline and record your own medical history."
      />
      <div className="resource-grid">
        <Card>
          <h2>Timeline</h2>
          <ResourcePage query={timeline}>
            {(rows) => (
              <Timeline
                items={rows
                  .filter((row) => row.date && row.title)
                  .map((row) => ({
                    title: row.title!,
                    time: row.date!,
                    detail: row.type?.replaceAll("_", " "),
                  }))}
              />
            )}
          </ResourcePage>
        </Card>
        <CrudRecords<Schemas["History"]>
          api={api}
          path="/api/v1/patient/medical-history"
          queryKey="records"
          title="Personal health history"
          fields={historyFields}
          summary={(row) => (
            <>
              <h3>{row.category}</h3>
              <p>{row.date}</p>
              <p>{row.description}</p>
            </>
          )}
        />
      </div>
      <Documents api={api} />
    </>
  );
}
export function Documents({ api }: { api: Api }) {
  const [kind, setKind] = useState("LAB_REPORT"),
    [downloadError, setDownloadError] = useState("");
  const query = useResourcePage<Schemas["Document"]>(
    api,
    "/api/v1/patient/documents",
    ["records", "documents"],
  );
  const action = useAction(api, query.refresh);
  return (
    <Card>
      <h2>Documents</h2>
      <div className="resource-form">
        <Select
          label="Document type"
          value={kind}
          onChange={(event) => setKind(event.target.value)}
        >
          <option value="LAB_REPORT">Lab report</option>
          <option value="ATTACHMENT">Other attachment</option>
        </Select>
        <FileUpload
          label="Upload document"
          accept=".pdf,.jpg,.jpeg,.png"
          onUpload={async (file, progress) => {
            const form = new FormData();
            form.append("kind", kind);
            form.append("file", file);
            await api("/api/v1/patient/documents", {
              method: "POST",
              body: form,
            });
            progress(100);
            await query.refresh();
          }}
        />
      </div>
      <ActionFeedback {...action} />
      {downloadError && <ErrorState message={downloadError} />}
      <ResourcePage query={query} empty="No uploaded documents.">
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <article className="resource-row" key={row.id}>
                <div>
                  <h3>{row.kind?.replaceAll("_", " ")}</h3>
                  <p>
                    {row.contentType} ? {Math.ceil((row.size ?? 0) / 1024)} KB
                  </p>
                </div>
                <div className="actions">
                  <Button
                    variant="secondary"
                    onClick={async () => {
                      try {
                        await download(
                          api,
                          `/api/v1/patient/documents/${row.id}`,
                          `carelink-document.${row.contentType === "application/pdf" ? "pdf" : row.contentType === "image/png" ? "png" : "jpg"}`,
                        );
                        setDownloadError("");
                      } catch (error) {
                        setDownloadError(errorMessage(error));
                      }
                    }}
                  >
                    Download
                  </Button>
                  <ConfirmDialog
                    title="Delete document?"
                    description="Remove this uploaded document from your account."
                    danger
                    trigger={<Button variant="danger">Delete</Button>}
                    onConfirm={() =>
                      action.run(
                        `/api/v1/patient/documents/${row.id}`,
                        "DELETE",
                      )
                    }
                  />
                </div>
              </article>
            ))}
          </div>
        )}
      </ResourcePage>
    </Card>
  );
}
export function DataRequests({ api }: { api: Api }) {
  const query = useResourcePage<Schemas["DataRequest"]>(
    api,
    "/api/v1/patient/data-requests",
    ["data-requests"],
  );
  const action = useAction(api, query.refresh);
  return (
    <Card>
      <h2>Data and privacy requests</h2>
      <p>
        Submit a request for a copy of your information or account deletion. You
        can track its status here.
      </p>
      <div className="actions">
        <ConfirmDialog
          title="Request data export?"
          description="CareLink will record your request for review."
          trigger={<Button variant="secondary">Request data export</Button>}
          onConfirm={() =>
            action.run("/api/v1/patient/data-export-requests", "POST")
          }
        />
        <ConfirmDialog
          title="Request account deletion?"
          description="This submits a deletion request for review. Your account is not immediately removed."
          danger
          trigger={<Button variant="danger">Request deletion</Button>}
          onConfirm={() =>
            action.run("/api/v1/patient/deletion-requests", "POST")
          }
        />
      </div>
      <ActionFeedback {...action} />
      <ResourcePage query={query}>
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <article className="resource-row" key={row.id}>
                <div>
                  <strong>{row.kind}</strong>
                  <p>
                    {row.requestedAt
                      ? new Date(row.requestedAt).toLocaleString()
                      : ""}
                  </p>
                </div>
                <StatusPill status={row.status ?? "REQUESTED"} />
              </article>
            ))}
          </div>
        )}
      </ResourcePage>
    </Card>
  );
}
