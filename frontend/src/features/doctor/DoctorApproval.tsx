import { ProfessionalDetails, Memberships } from "./DoctorWorkspace";
import { useEffect } from "react";
import type { Api } from "../../lib/api";
import { useCareQuery } from "../../lib/query";
import type { Profile, Hospital } from "../../lib/types";
import { ErrorMessage } from "../../components/ui/Feedback";
import AccountProfile from "../account/AccountProfile";

export function DoctorApproval({
  profile,
  hospital,
  hospitals,
  api,
  approved,
}: {
  profile: Profile;
  hospital: Hospital | null;
  hospitals: Hospital[];
  api: Api;
  approved: (profile: Profile) => void;
}) {
  const live = useCareQuery(["profile", profile.email], (signal) =>
    api<Profile>("/api/auth/me", { signal }),
  );
  const details = live.data || profile;
  useEffect(() => {
    if (live.data?.doctorApproved) approved(live.data);
  }, [live.data, approved]);

  return (
    <main id="main-content" tabIndex={-1} className="page">
      <section className="approval-status-card">
        <h1>
          {details.doctorApplicationStatus === "REJECTED"
            ? "Application reviewed"
            : details.doctorApplicationStatus === "SUSPENDED"
              ? "Workspace suspended"
              : "Waiting for approval"}
        </h1>
        <p role="status">
          {details.doctorApplicationStatus === "REJECTED" ||
          details.doctorApplicationStatus === "SUSPENDED"
            ? details.rejectionReason ||
              "Contact your hospital administrator about your application."
            : "Your email is verified. A clinic administrator will review your application before opening your doctor workspace."}
        </p>
        <ErrorMessage message={live.error} retry={live.refresh} />
      </section>
      <div id="submitted-profile" tabIndex={-1}>
        <AccountProfile
          profile={details}
          roleLabel="Doctor applicant"
          hospital={hospital}
          api={api}
          refresh={live.refresh}
        />
      </div>
      <div className="resource-list">
        <ProfessionalDetails api={api} profile={details} />
        <Memberships api={api} hospitals={hospitals} />
      </div>
    </main>
  );
}
