# CareLink API reference

The combined Docker app serves these routes at `http://127.0.0.1:10000`. The Vite development server proxies the same paths to Spring Boot. Send JSON with `Content-Type: application/json` and use `Authorization: Bearer <token>` for protected requests. Keep six-digit codes as strings to preserve leading zeros.

**Public** means no token is required. **Signed in** includes a verified doctor awaiting approval. **Workspace** means an active patient, approved doctor, clinic admin, or owner. Platform owners manage administrators and hospitals. Clinical lists use the hospital scope of the administrator; owners receive aggregate metrics. Appointment actions also check that the patient or doctor belongs to the appointment.

## Version 1 API

The initial versioned routes use UUID identifiers, explicit response records and page envelopes with content, page, size, totalElements and totalPages. The maximum page size is 100. The classic routes below remain available to transitional frontend screens. The public directory, booking mutations and generated PDF downloads use versioned routes. Run `npm run generate:api` from `frontend/` to regenerate TypeScript types from `docs/openapi.json`.

| HTTP method and path | Access | Operation |
| --- | --- | --- |
| GET /api/v1/hospitals | Public | Paginated directory |
| GET /api/v1/hospitals/{id} | Public | Hospital and departments |
| GET /api/v1/doctors | Public | Search specialty, hospital, language, fee range, mode and next date; sort by name, fee, experience or availability |
| GET /api/v1/doctors/{id} | Public | Public doctor summary |
| GET /api/v1/doctors/{id}/slots | Patient | Exact appointment slots |
| GET /api/v1/public/impact | Public | Aggregate impact |
| GET /api/v1/appointments | Patient, doctor, scoped admin or staff | Paginated appointments |
| GET /api/v1/appointments/{id} | Owner or scoped administrator or staff | Appointment metadata within actor scope |
| POST /api/v1/appointments | Patient | JSON slotId (UUID), reason, optional mode, owned dependentId (UUID) and up to five owned documentIds |
| POST /api/v1/appointments/{id}/cancel | Patient or attending doctor | Cancel eligible appointment with optional reason |
| GET /api/v1/appointments/{id}/reschedule-slots | Booking patient | Paginated alternative times for the original doctor membership |
| GET /api/v1/appointments/{id}/attachments | Booking patient or attending doctor | Attached document metadata |
| GET /api/v1/appointments/{id}/attachments/{documentId} | Booking patient or attending doctor | Authorized file download |
| POST /api/v1/appointments/{id}/reschedule | Patient | Atomically switch eligible visit to another slot |
| POST /api/v1/appointments/{id}/confirm | Attending doctor | Confirm appointment |
| POST /api/v1/appointments/{id}/check-in | Patient or scoped staff | Check in a confirmed appointment |
| POST /api/v1/appointments/{id}/start | Attending doctor | Start consultation |
| POST /api/v1/appointments/{id}/complete | Attending doctor | Complete with care plan and invoice |
| GET /api/v1/appointments/{id}/consultation | Patient or attending doctor | Clinical details and structured prescription |
| GET /api/v1/appointments/{id}/invoice | Patient or attending doctor | Normalized invoice details |
| GET /api/v1/patient/invoices | Patient | Paginated own invoices |
| POST /api/v1/appointments/{id}/accept | Patient | Accept issued invoice |
| POST /api/v1/appointments/{id}/demo-pay | Patient | Simulated payment in local profile |
| GET, PUT /api/v1/patient/profile | Patient | Read or update own health basics |
| GET /api/v1/patient/consents | Patient | Paginated accepted consent versions and timestamps |
| POST /api/v1/patient/consents | Patient | Record a versioned consent |
| GET, POST /api/v1/patient/dependents | Patient | List or add family members |
| PUT, DELETE /api/v1/patient/dependents/{id} | Patient | Manage an owned family member |
| GET, POST /api/v1/patient/emergency-contacts | Patient | List or add emergency contacts |
| PUT, DELETE /api/v1/patient/emergency-contacts/{id} | Patient | Manage an owned contact |
| GET /api/v1/doctor/memberships | Doctor | List hospital memberships |
| GET, POST /api/v1/doctor/memberships/{id}/availability-rules | Doctor | Read or add recurring availability |
| DELETE /api/v1/doctor/memberships/{id}/availability-rules/{id} | Doctor | Remove a recurring rule |
| GET, POST /api/v1/doctor/memberships/{id}/availability-exceptions | Doctor | List or add leave and extra hours |
| DELETE /api/v1/doctor/memberships/{id}/availability-exceptions/{id} | Doctor | Remove an exception |
| GET, POST /api/v1/admin/staff | Assigned hospital admin | List or create hospital staff accounts |
| PATCH /api/v1/admin/staff/{id} | Assigned hospital admin | Activate or deactivate a staff account |
| POST /api/v1/staff/patient-lookup | Staff | Exact verified patient email lookup returning only public ID and name |
| GET /api/v1/staff/slots | Staff | Open slots scoped to the staff member?s hospital |
| POST /api/v1/staff/walk-in | Hospital staff | Book for a verified patient at the staff member's hospital |
| GET /api/v1/admin/doctor-applications | Assigned hospital admin | Paginated pending membership reviews |
| GET /api/v1/admin/doctor-applications/{id}/certificate | Assigned hospital admin | Authorized certificate download |
| POST /api/v1/admin/doctor-applications/{id}/approve | Assigned hospital admin | Approve a verified application with a certificate |
| POST /api/v1/admin/doctor-applications/{id}/reject | Assigned hospital admin | Reject with a reason |
| GET /api/v1/admin/doctors | Assigned hospital admin | Paginated reviewed memberships for this hospital |
| POST /api/v1/admin/doctors/{id}/suspend | Assigned hospital admin | Suspend membership with reason |
| POST /api/v1/admin/doctors/{id}/reinstate | Assigned hospital admin | Reinstate suspended membership |
| POST, DELETE /api/v1/slots/{id}/hold | Patient | Hold or release an appointment slot |
| GET /api/v1/appointments/cancellation-policy | Patient or doctor | Current cancellation window and charge policy |
| GET, POST /api/v1/platform/hospitals | Platform owner | List or create hospitals |
| GET, PUT, DELETE /api/v1/platform/hospitals/{id} | Platform owner | Read, edit or deactivate hospital |
| PATCH /api/v1/platform/hospitals/{id}/status | Platform owner | Set hospital status |
| GET, POST /api/v1/platform/administrators | Platform owner | List or create assigned administrators |
| PATCH /api/v1/platform/administrators/{id}/hospital | Platform owner | Assign hospital |
| PATCH /api/v1/platform/administrators/{id}/status | Platform owner | Activate or deactivate administrator |
| GET, PUT /api/v1/admin/hospital | Hospital admin | Read or edit own hospital profile |
| GET, POST /api/v1/admin/departments | Hospital admin | List or create departments |
| PUT, DELETE /api/v1/admin/departments/{id} | Hospital admin | Update or remove own department |
| GET /api/v1/admin/reports | Hospital admin | Daily hospital metrics by date range |
| GET /api/v1/admin/reports/export | Hospital admin | Aggregate CSV report |
| GET /api/v1/admin/audit | Hospital admin | Search own hospital audit records |
| GET /api/v1/platform/audit | Platform owner | Search platform audit records |
| GET /api/v1/platform/metrics | Platform owner | Aggregate platform metrics |
| GET, PUT /api/v1/doctor/profile | Doctor including verified pending | Own professional details |
| POST /api/v1/doctor/memberships | Verified doctor | Apply to another hospital |
| GET /api/v1/doctor/earnings | Doctor | Own earnings summary |
| GET /api/v1/doctor/patients | Doctor | Patients seen by that doctor |
| GET /api/v1/doctor/patients/{id}/history | Doctor | Own consultations with patient |
| GET /api/v1/doctor/today-queue | Doctor | Today's appointment queue |
| GET /api/v1/patient/medical-records | Patient | Personal medical timeline |
| GET, POST /api/v1/patient/medical-history | Patient | List/add self-reported history |
| PUT, DELETE /api/v1/patient/medical-history/{id} | Patient | Update/delete own history entry |
| GET, POST /api/v1/patient/documents | Patient | List or upload own documents |
| GET, DELETE /api/v1/patient/documents/{id} | Patient | Authorized download or delete |
| POST /api/v1/patient/data-export-requests | Patient | Record export request |
| POST /api/v1/patient/deletion-requests | Patient | Record deletion request |
| GET /api/v1/patient/data-requests | Patient | View request statuses |
| /api/v1/auth/... | As below | Versioned aliases for the existing account and email authentication routes |

The recurring scheduling job runs with a distributed database lock, creates upcoming slots within the booking horizon, and releases expired requests. Booking, walk-in booking, cancellation, rescheduling and simulated payment accept an optional Idempotency-Key header. A matching repeat returns the original mutation response for 24 hours; reusing a key for a different request returns 409. Error responses use ProblemDetail with a stable code, traceId, and compatibility error field. Versioned page reads and dashboards emit ETags and honor If-None-Match. The public doctor response contains UUID, name, specialty, hospital, languages, fee, currency, experience, photo and a next-available date; exact times require patient authentication. Select a membershipId UUID for a hospital-specific doctor detail or slot list. Checkout holds are honored by both API versions.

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
| `POST /api/doctors` | `DoctorController.addDoctor` | Clinic admin | Uses the doctor registration fields to create a verified, approved staff account. |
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

Here, `{id}` is the appointment ID. Each care-plan medicine has `name`, `instructions`, `quantity`, and `unitPrice`. Optional directions are `morningDose`, `afternoonDose`, `nightDose`, and `mealTiming` (`BEFORE_MEAL`, `WITH_MEAL`, or `AFTER_MEAL`). Outcomes are `NOT_RECORDED`, `FOLLOW_UP`, `IMPROVED`, and `RECOVERED`. Invoice, receipt and prescription PDFs are generated by the server. Care plans may include clinical notes, an optional ICD-10 code and a follow-up date.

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

## Phase 5 session endpoints

All successful password, email-code and Google sign-in responses either contain a 15-minute `token` with a refresh cookie or an `mfaChallenge` with an optional `mfaSetupKey`. Submit the challenge and a six-digit authenticator code or one-use recovery code to obtain a session. Recovery codes are returned only on initial enrollment.

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/v1/auth/refresh` | Rotate the refresh cookie and obtain access JWT; requires `X-CareLink-CSRF: 1` |
| POST | `/api/v1/auth/logout` | Revoke refresh family and clear cookie; requires CSRF header |
| POST | `/api/v1/auth/logout-all` | Revoke all account sessions; bearer and CSRF header required |
| GET | `/api/v1/auth/sessions` | List active session families with page and size (maximum 100) |
| DELETE | `/api/v1/auth/sessions/{id}` | Revoke an owned session family |
| POST | `/api/v1/auth/mfa/enrol` | Begin optional enrollment using `password` and bearer JWT |
| POST | `/api/v1/auth/mfa/verify` | Verify `challenge` and `code`; setup returns recovery codes |
| POST | `/api/v1/auth/change-password` | Verify `currentPassword`, set `newPassword`, revoke sessions |

Rate-limited requests return 429. Invalid, expired or revoked sessions return 401; unauthorized scope returns 403. Cookie endpoints reject unapproved origins and missing CSRF headers. The production refresh cookie is Secure, HttpOnly, SameSite=Strict. Existing sign-in and password reset URLs remain supported.

## Phase 6 notifications, billing and storage

| Method | Path | Scope and purpose |
| --- | --- | --- |
| GET | `/api/v1/notifications` | Own paginated inbox; optional `unread=true` |
| GET | `/api/v1/notifications/unread-count` | Own unread count |
| PATCH | `/api/v1/notifications/{id}/read` | Mark owned notice read |
| POST | `/api/v1/notifications/read-all` | Mark all owned notices read |
| GET | `/api/v1/events` | Bearer-authenticated SSE; optional `Last-Event-ID` |
| GET | `/api/v1/appointments/{id}/invoice.pdf` | Patient/doctor owner, PDF invoice |
| GET | `/api/v1/appointments/{id}/receipt.pdf` | Patient/doctor owner, paid receipt |
| GET | `/api/v1/appointments/{id}/prescription.pdf` | Patient/doctor owner, completed consultation prescription |
| POST | `/api/v1/admin/invoices/{id}/refund` | Assigned hospital administrator; full simulated refund with reason |
| POST | `/api/v1/payments/razorpay/webhook` | Disabled unless configured; raw-body signature verification and event-ID deduplication |
| GET | `/api/v1/patient/documents/{id}/thumbnail` | Private image thumbnail, owner only |
| GET | `/api/v1/admin/audit/export` | Hospital-scoped CSV export with `from` and `to` UTC instants, at most 31 days and 10,000 rows |

Audit list endpoints also accept `actorId`, `entityId`, `from` and `to`. Existing patient document methods stream private content. New uploads use the configured storage adapter. Older database-backed files remain readable.

SSE sends invalidation names including `notification.created`, `notification.updated`, `appointment.updated`, `slot.changed` and `invoice.updated`, with opaque event IDs and no clinical payload. Connections follow the access-token lifetime and current session state. The browser reconnects and retains a 30-second refresh fallback.
