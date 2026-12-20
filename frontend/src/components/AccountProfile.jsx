import ProfileEditor from "./ProfileEditor.jsx";

function InfoCard({ label, value }) {
  return <div className="profile-info">
    <dt>{label}</dt><dd>{value || "Not added"}</dd>
  </div>;
}

export default function AccountProfile({ profile, roleLabel, hospital, api, refresh, signOut }) {
  const patient = profile.role === "PATIENT";
  const doctor = profile.role === "DOCTOR";
  const administrator = profile.role === "CLINIC_ADMIN";
  const fullName = administrator && profile.fullName === "Clinic administrator" ? "" : profile.fullName;
  const name = fullName || "Name not added";
  const heading = administrator ? "Administrator details" : doctor ? "Doctor details" : "Patient details";
  const initials = fullName?.trim() ? fullName.trim().split(/\s+/).slice(0, 2).map(word => word[0].toUpperCase()).join("") : "CL";
  const assignedHospital = profile.hospitalId ? hospital?.name : administrator && profile.masterAdmin ? "All hospitals" : "Unassigned";
  return <section className="profile-card account-profile">
    <div className="account-profile-heading">
      <h1>My profile</h1>
      <span className="account-profile-role">{roleLabel}</span>
    </div>
    <div className="account-profile-identity">
      <span className="account-profile-avatar" aria-hidden="true">{initials}</span>
      <div>
        <p>{heading}</p>
        <h2>{name}</h2>
        <span>{profile.emailVerified === true ? "Verified account" : profile.emailVerified === false ? "Email verification pending" : "Account details"}</span>
      </div>
    </div>
    <dl className="account-profile-grid">
      <InfoCard label="Email address" value={profile.email}/>
      <InfoCard label="Contact number" value={profile.contactNumber}/>
      {(doctor || administrator) && <InfoCard label="Qualification" value={profile.qualification}/>}
      {(doctor || administrator) && <InfoCard label={administrator && profile.masterAdmin ? "Access" : "Assigned hospital"} value={assignedHospital}/>}
      {patient && <>
        <InfoCard label="Blood group" value={profile.bloodGroup}/>
        <InfoCard label="Emergency contact" value={profile.emergencyContact}/>
      </>}
      {doctor && <>
        <InfoCard label="Specialization" value={profile.specialization}/>
        <InfoCard label="Experience" value={profile.yearsOfExperience == null ? "" : `${profile.yearsOfExperience} years`}/>
        <InfoCard label="Consultation fee" value={profile.consultationFee == null ? "" : new Intl.NumberFormat("en-IN", {style:"currency",currency:"INR"}).format(profile.consultationFee)}/>
        <InfoCard label="Medical registration number" value={profile.registrationNumber}/>
      </>}
    </dl>
    <div className="account-profile-footer">
      <ProfileEditor profile={profile} api={api} refresh={refresh}/>
      {signOut && <button className="outline workspace-sign-out" type="button" onClick={signOut}>Sign out</button>}
    </div>
  </section>;
}
