# CareLink API reference

The combined Docker app serves these routes at `http://127.0.0.1:10000`. The Vite development server proxies the same paths to Spring Boot. Send JSON with `Content-Type: application/json` and use `Authorization: Bearer <token>` for protected requests. Keep six-digit codes as strings to preserve leading zeros.

**Public** means no token is required. **Signed in** includes a verified doctor awaiting approval. **Workspace** means an active patient, approved doctor, clinic admin, or owner. A clinic admin permission includes the owner. Appointment actions also check that the patient or doctor belongs to the appointment.

## Accounts and email

| HTTP method and path | Java handler | Access | Inputs and result |
| --- | --- | --- | --- |
| `POST /api/auth/register` | `AuthController.registerPatient` | Public | JSON `email`, `password`, `fullName`, `bloodGroup`, `emergencyContact`. Creates a pending patient and sends a verification code. |
| `POST /api/auth/register-doctor` | `AuthController.registerDoctor` | Public | JSON `email`, `password`, `fullName`, `specialization`, `consultationFee`, `yearsOfExperience`, and `hospitalId`. Older clients can omit `hospitalId` to use the unassigned queue. |
| `POST /api/auth/verify-otp` | `AuthController.verifyOtp` | Public | JSON `email`, `otp`. Verifies the registration email. |
| `POST /api/auth/resend-otp` | `AuthController.resendOtp` | Public | JSON `email`. Issues a replacement for a pending account. |
| `POST /api/auth/login` | `AuthController.login` | Public | JSON `email`, `password`. Returns a JWT on success. |
| `GET /api/auth/me` | `AuthController.me` | Signed in | Returns role, profile, hospital assignment, and approval or owner flags. |
| `PUT /api/profile/patient` | `ProfileController.updatePatient` | Patient | Updates the caller's full name, blood group, emergency contact, and optional contact number. |
| `PUT /api/profile/doctor` | `ProfileController.updateDoctor` | Doctor, including pending | Updates the caller's name, specialty, experience, fee, medical registration number, contact number, and qualification. |
| `PUT /api/profile/administrator` | `ProfileController.updateAdministrator` | Administrator | Updates the caller's name, contact number, and qualification. |
| `PUT /api/profile/doctor/certificate` | `ProfileController.uploadCertificate` | Doctor, including pending | Multipart `file` field. Replaces the caller's PDF, JPEG, or PNG certificate, up to 5 MB. |
| `GET /api/profile/doctor/certificate` | `ProfileController.ownCertificate` | Doctor, including pending | Downloads the caller's certificate. |
| `POST /api/auth/email-code/login/request` | `EmailCodeController.requestLogin` | Public | JSON `email`. Requests a sign-in link and code. |
| `POST /api/auth/email-code/login/verify` | `EmailCodeController.login` | Public | JSON `email`, `code`. Exchanges a valid code for a JWT. |
| `POST /api/auth/email-code/login/link` | `EmailCodeController.loginWithLink` | Public | JSON `email`, `token`. Exchanges the emailed link token for a JWT. |
| `POST /api/auth/email-code/reset/request` | `EmailCodeController.requestReset` | Public | JSON `email`. Requests a reset code. |
| `POST /api/auth/email-code/reset/verify` | `EmailCodeController.reset` | Public | JSON `email`, `code`, `password`. Changes the password and invalidates earlier sessions. |
| `POST /api/auth/google/exchange` | `GoogleSignInController.exchange` | Google callback session | JSON `proof`. Returns a CareLink JWT for an existing verified account, or `profileRequired` and the Google-verified email for a new patient. |
| `POST /api/auth/google/complete-profile` | `GoogleSignInController.completeProfile` | Google callback session after exchange | JSON `proof`, `fullName`, `bloodGroup`, and `emergencyContact`. Saves a patient account under the Google-verified email and returns a CareLink JWT. |

Google sign-in starts at `GET /oauth2/authorization/google`. Spring Security handles the configured Google callback at `GET /login/oauth2/code/google`.

## Directory and schedule

| HTTP method and path | Java handler | Access | Inputs and result |
| --- | --- | --- | --- |
| `GET /api/doctors` | `DoctorController.getAllDoctors` | Public | Lists active, verified, approved doctors. |
| `POST /api/doctors` | `CareWorkflowController.addDoctor` | Clinic admin | Uses the doctor registration fields to create a verified, approved staff account. |
| `DELETE /api/doctors/{id}` | `DoctorController.deleteDoctor` | Clinic admin | Deactivates the doctor by profile ID. |
| `GET /api/patients` | `PatientController.getAllPatients` | Clinic admin | Lists patient profiles. |
| `DELETE /api/patients/{id}` | `PatientController.deletePatient` | Clinic admin | Deactivates the patient by profile ID. |
| `GET /api/schedule/slots/{doctorId}` | `ScheduleController.getAvailableSlots` | Patient | Lists future open slots for the given doctor profile. |
| `POST /api/schedule/slots` | `ScheduleController.createSlot` | Approved doctor | Request parameters `start` and `end`, both ISO local date-times. |
| `GET /api/schedule/my` | `ScheduleController.getMySlots` | Approved doctor | Lists the signed-in doctor's slots. |
| `DELETE /api/schedule/slots/{id}` | `CareWorkflowController.removeSlot` | Approved doctor | Removes an eligible slot belonging to that doctor. |

## Appointments, consultations, and billing

| HTTP method and path | Java handler | Access | Inputs and result |
| --- | --- | --- | --- |
| `POST /api/appointments/book` | `AppointmentController.book` | Patient | JSON `slotId`, `reasonForVisit`. Creates a pending appointment. |
| `GET /api/appointments/my` | `AppointmentController.getMyAppointments` | Patient or approved doctor | Lists the caller's visits. |
| `GET /api/appointments` | `AppointmentController.getAllAppointments` | Clinic admin | Lists appointments for administration. |
| `PUT /api/appointments/cancel/{id}` | `AppointmentController.cancel` | Patient or assigned approved doctor | Cancels an eligible appointment and releases its slot. |
| `POST /api/consultations/{id}/approve` | `ConsultationController.approveAppointment` | Assigned approved doctor | Confirms a pending appointment. |
| `POST /api/consultations/{id}/start` | `ConsultationController.startConsultation` | Assigned approved doctor | Starts a confirmed appointment. |
| `POST /api/consultations/{id}/care-plan` | `CareWorkflowController.complete` | Assigned approved doctor | JSON `diagnosis`, `medicines`, `inPersonRequired`, `referralNote`, `outcome`. Completes a consultation and creates its invoice. |
| `POST /api/consultations/{id}/finalize` | `ConsultationController.finalizeConsultation` | Assigned approved doctor | Compatibility route. Takes request parameters `diagnosis` and `medicationsJson`. |
| `POST /api/appointments/{id}/accept` | `CareWorkflowController.accept` | Booking patient | Accepts the appointment's care plan and invoice. |
| `POST /api/appointments/{id}/demo-pay` | `CareWorkflowController.pay` | Booking patient | Records a simulated payment for an accepted invoice when demo payments are enabled. |

Here, `{id}` is the appointment ID. Each care-plan medicine has `name`, `instructions`, `quantity`, and `unitPrice`. Optional directions are `morningDose`, `afternoonDose`, `nightDose`, and `mealTiming` (`BEFORE_MEAL`, `WITH_MEAL`, or `AFTER_MEAL`). Outcomes are `NOT_RECORDED`, `FOLLOW_UP`, `IMPROVED`, and `RECOVERED`. PDF invoices are generated by the browser from appointment and invoice data.

## Administration and dashboards

| HTTP method and path | Java handler | Access | Inputs and result |
| --- | --- | --- | --- |
| `GET /api/hospitals` | `HospitalController.list` | Public | Lists the hospital directory used for applications and admin assignments. |
| `POST /api/hospitals` | `HospitalController.add` | Owner | JSON `name`, `place`, `focus`. Adds a hospital to the directory. |
| `GET /api/admin/doctor-applications` | `AccountAdministrationController.applications` | Hospital or unassigned platform admin | Lists applications in the caller's queue, including email verification status. |
| `GET /api/admin/doctor-applications/count` | `AccountAdministrationController.pendingCount` | Admin or owner | Counts verified pending applications in the caller’s queue. The owner receives the platform total. |
| `GET /api/admin/doctor-applications/{profileId}/certificate` | `AccountAdministrationController.applicationCertificate` | Assigned reviewer | Downloads the certificate for a verified, pending application in the caller's queue. |
| `POST /api/admin/doctor-applications/{profileId}/approve` | `AccountAdministrationController.approveDoctor` | Assigned reviewer | Approves a verified doctor in the caller's queue and records the reviewer and approval time. |
| `GET /api/admin/accounts` | `AccountAdministrationController.administrators` | Owner | Lists clinic administrators managed by the owner. |
| `POST /api/admin/accounts` | `AccountAdministrationController.createAdministrator` | Owner | JSON `email`, `password`, and `hospitalId`. Creates a hospital administrator. |
| `PATCH /api/admin/accounts/{id}/hospital` | `AccountAdministrationController.assignHospital` | Owner | JSON `hospitalId`. Assigns an existing administrator to a hospital and revokes their earlier sessions. |
| `PATCH /api/admin/accounts/{id}` | `AccountAdministrationController.setAdministratorActive` | Owner | JSON `active`. Deactivates or reactivates a clinic administrator by account ID. Status changes revoke earlier sessions. |
| `GET /api/dashboard` | `CareWorkflowController.dashboard` | Workspace | Returns role-scoped visit, consultation, and demo billing metrics. |
| `GET /api/public/impact` | `CareWorkflowController.publicImpact` | Public | Returns `patientsConsulted` (unique patients with a completed visit) and `completedConsultations` (total completed visits). |

## Response patterns

- Successful account requests generally return `202 Accepted` while sign-in and profile reads return `200 OK`. Creating a clinic administrator returns `201 Created`. Actions such as cancellation, doctor approval, and password reset return `204 No Content`.
- `400` indicates invalid input or a disallowed state, `401` requires valid authentication, `403` covers insufficient permissions or unverified password sign-in, and `404` indicates a missing resource. Registration code limits can return `429`, and registration mail outages can return `503`.
