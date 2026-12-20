# CareLink

CareLink is a full-stack healthcare management application connecting patients, doctors, hospitals and administrators. It supports the healthcare journey from account creation and appointment booking through consultation, prescription, invoice review and follow-up.

The project is a functional demonstration using React, Java 21, Spring Boot and PostgreSQL. Billing and medicine fulfilment are simulated. The hospital directory includes sample facilities and the landing page uses illustrative images.

## Features by user role

| Role | Features |
| --- | --- |
| Visitor | Explore CareLink, view public hospital and doctor directories and aggregate consultation statistics, register as a patient or apply as a doctor |
| Patient | Verify email, sign in with a password, email code or Google, edit profile and emergency contact, find available appointments, book and cancel eligible visits, review diagnoses and prescriptions, accept invoices, simulate payment and download PDFs |
| Doctor awaiting approval | Verify email, sign in, view application status, edit professional details and upload a medical certificate |
| Approved doctor | Manage availability, see pending appointment counts, confirm and start assigned consultations, record diagnoses and outcomes, prescribe medicines or refer a patient for in-person assessment, review invoices |
| Hospital administrator | View pending application counts for the assigned hospital, review applicants and certificates, approve eligible doctors, edit own profile |
| Unassigned clinic administrator | Manage the legacy unassigned approval queue, provision staff, manage patient and doctor accounts and view shared clinic activity |
| Master administrator | Manage hospitals, create and assign hospital administrators, deactivate or reactivate administrators and view the platform-wide pending approval count |

Hospital-specific application approval and certificate access are enforced by the backend. Appointment and clinical-data services currently use a shared directory and patient/doctor ownership checks. Comprehensive hospital-level isolation for clinical records remains a development requirement.

## Technology stack and design choices

| Technology | Why CareLink uses it |
| --- | --- |
| React | Reusable components for dashboards, profiles, authentication and clinical forms |
| Vite and Node.js 22 | Frontend development server, module bundling and production builds |
| Java 21 | Typed backend language with an established runtime, concurrency support and Java ecosystem |
| Spring Boot 3.5.16 | Embedded HTTP server, dependency injection, application configuration and REST APIs |
| Spring Security | Authentication, role authorization and protected clinical and administrative routes |
| JJWT 0.12.7 | JWT signing and verification |
| Spring OAuth2 Client | Google OpenID Connect integration with state, nonce and PKCE |
| Spring Data JPA and Hibernate | Entity mapping, repository queries, transactions and pessimistic locking |
| PostgreSQL 18 | Persistent relational data, constraints, indexes and transactional updates |
| HikariCP | Reuses database connections through Spring Boot's JDBC connection pool |
| BCrypt | Salted password hashing that deliberately makes password verification computationally expensive |
| Spring Mail and Gmail SMTP | Registration OTPs, sign-in and reset codes, and event notifications using authenticated STARTTLS |
| Asciify Engine | Interactive ASCII sign-in artwork with a static fallback |
| jsPDF | Generates printable consultation invoices in the browser |
| Lombok and Jakarta Validation | Routine Java accessor and constructor generation, and request field validation |
| Maven Wrapper | Repeatable dependency resolution, compilation, tests and executable JAR packaging |
| JUnit, Mockito, H2 and Playwright | Test application logic, email flows and browser interactions independently of production data |
| Docker and Compose | Package React and Spring Boot in a single application image with a separate PostgreSQL service and persistent volume |
| GitHub Actions and Render | Repository build workflow and optional hosted demonstration configuration |

The dependency versions are defined in [pom.xml](carelink/pom.xml) and [package-lock.json](carelink/Frontend/package-lock.json).

## Architecture and request lifecycle

```mermaid
flowchart TD
    U["Browser / mobile browser"] --> F["React frontend"]
    F --> A["Spring Boot HTTP API"]
    A --> S["Spring Security / JWT filter"]
    S --> C["REST controllers"]
    C --> B["Business services"]
    B --> R["Spring Data JPA repositories"]
    R --> D[("PostgreSQL")]
    B --> Q["Email notification queue"]
    Q --> M["Gmail SMTP"]
    S --> G["Google OpenID Connect"]
```

1. React sends an HTTP request to the relevant API endpoint.
2. Spring Security authenticates protected requests using the bearer token and current account state.
3. The controller validates inputs and delegates the operation to a service.
4. The service checks business rules, such as booking limits, role permissions and appointment state transitions.
5. A repository reads or updates the corresponding entity in PostgreSQL. Transactions and row locks protect critical state changes.
6. The API returns JSON and the frontend refreshes related views.

The combined Docker image builds React and embeds the production assets in the Spring Boot JAR. The browser and API use one origin, with PostgreSQL running separately.

## Repository structure

```text
Carelink/
├── .github/workflows/       # CI build workflow
├── README.md
├── render.yaml              # Optional hosted demo blueprint
└── carelink/
    ├── Frontend/
    │   ├── src/
    │   │   ├── App.jsx               # Navigation and session management
    │   │   ├── Dashboard.jsx         # Role-based workspaces
    │   │   ├── components/           # Profile, prescription and admin views
    │   │   ├── assets/               # Images and sign-in artwork
    │   │   └── live.js               # Live-query polling and refresh
    │   ├── tests/
    │   └── package.json
    ├── src/
    │   ├── main/
    │   │   ├── java/com/learning/carelink/
    │   │   │   ├── controller/       # REST endpoints
    │   │   │   ├── service/          # Business logic and implementations
    │   │   │   ├── entity/           # Persistent data models
    │   │   │   ├── repository/       # Database access
    │   │   │   ├── dto/              # Request and response validation
    │   │   │   ├── security/         # JWT and account authorization
    │   │   │   └── config/           # Application configuration
    │   │   └── resources/            # Development, test and production settings
    │   └── test/                     # Backend automated tests
    ├── scripts/                      # Database migrations and launch scripts
    ├── docs/                         # API and user guide
    ├── requirements/
    ├── sample-test-runs/
    ├── compose.postgres.yaml
    ├── Dockerfile
    └── pom.xml
```

## Database design

| Table | Information |
| --- | --- |
| `accounts` | Email, role, BCrypt hash, verification and approval flags, hospital assignment, session revision and private profile details |
| `account_email_codes` | Single-use sign-in and reset code digests, timestamps and attempt counters |
| `patient_profiles` | Patient name, blood group and emergency contact |
| `doctor_profiles` | Professional details, consultation fee, registration number and approval audit |
| `doctor_certificates` | Private certificate contents |
| `hospitals` | Facility names, locations and care focus |
| `availability_slots` | Doctor schedules and booking state |
| `appointments` | Patient, doctor, availability slot, reason, status and consultation notes |
| `prescriptions` | Prescription records |
| `care_invoices` | Medicine items and instructions, fee snapshots, outcomes and simulated billing state |
| `pending_emails` | Durable email queue with delivery attempts and next retry time |

Accounts link to their own patient or doctor profile. An appointment links the patient, doctor and availability slot. Completing a consultation can issue an invoice containing medicine quantities, unit prices, morning/afternoon/night doses and meal timing.

## API endpoints

The combined app serves the REST API at `http://127.0.0.1:10000`. Protected routes require `Authorization: Bearer <JWT>`. JSON request bodies use `Content-Type: application/json`. Certificate uploads use multipart form data with the field `file`.

### Authentication and profiles

| Method | Endpoint | Access and purpose |
| --- | --- | --- |
| POST | `/api/auth/register` | Public. Register a patient using email, password, name, blood group and emergency contact |
| POST | `/api/auth/register-doctor` | Public. Submit doctor details, specialty, fee, experience and hospital assignment |
| POST | `/api/auth/verify-otp` | Public. Verify registration using email and OTP |
| POST | `/api/auth/resend-otp` | Public. Request a replacement registration code |
| POST | `/api/auth/login` | Public. Authenticate using email and password and return a JWT |
| GET | `/api/auth/me` | Signed-in user. Read own profile, role and approval status |
| POST | `/api/auth/email-code/login/request` | Public. Request a sign-in code or link for a verified account |
| POST | `/api/auth/email-code/login/verify` | Public. Exchange email and code for a JWT |
| POST | `/api/auth/email-code/login/link` | Public. Exchange an emailed link token for a JWT |
| POST | `/api/auth/email-code/reset/request` | Public. Request a password reset code |
| POST | `/api/auth/email-code/reset/verify` | Public. Reset credentials with email, code and new password |
| GET | `/oauth2/authorization/google` | Start Google OAuth authorization |
| GET | `/login/oauth2/code/google` | Google callback handled by Spring Security |
| POST | `/api/auth/google/exchange` | Verified Google browser session. Exchange proof for a JWT or request patient details |
| POST | `/api/auth/google/complete-profile` | Verified Google browser session. Save first-time patient details and issue a JWT |
| PUT | `/api/profile/patient` | Patient. Update own name, contact number, blood group and emergency contact |
| PUT | `/api/profile/doctor` | Doctor, including pending applicants. Update own professional and contact details |
| PUT | `/api/profile/administrator` | Admin. Update own name, contact number and qualification |
| PUT | `/api/profile/doctor/certificate` | Doctor, including pending applicants. Upload or replace own certificate |
| GET | `/api/profile/doctor/certificate` | Doctor. Download own certificate |

### Hospitals, directory and availability

| Method | Endpoint | Access and purpose |
| --- | --- | --- |
| GET | `/api/hospitals` | Public. List hospitals |
| POST | `/api/hospitals` | Master admin. Add a hospital using name, place and care focus |
| GET | `/api/doctors` | Public. List active, verified, approved doctors |
| POST | `/api/doctors` | Clinic admin. Provision an approved staff account |
| DELETE | `/api/doctors/{id}` | Clinic admin. Deactivate a doctor profile |
| GET | `/api/patients` | Clinic admin. List patient profiles |
| DELETE | `/api/patients/{id}` | Clinic admin. Deactivate a patient profile |
| POST | `/api/schedule/slots` | Approved doctor. Add availability using `start` and `end` query parameters |
| GET | `/api/schedule/slots/{doctorId}` | Patient. Read bookable future slots |
| GET | `/api/schedule/my` | Approved doctor. Read own schedule |
| DELETE | `/api/schedule/slots/{id}` | Approved doctor. Withdraw an eligible unused slot |

### Appointments, consultations and billing

| Method | Endpoint | Access and purpose |
| --- | --- | --- |
| POST | `/api/appointments/book` | Patient. Book using `slotId` and `reasonForVisit` |
| GET | `/api/appointments/my` | Patient or approved doctor. List own appointments |
| GET | `/api/appointments` | Clinic admin. List shared clinic appointments |
| PUT | `/api/appointments/cancel/{id}` | Booking patient or assigned doctor. Cancel an eligible visit |
| POST | `/api/consultations/{id}/approve` | Assigned doctor. Confirm a pending appointment |
| POST | `/api/consultations/{id}/start` | Assigned doctor. Start a confirmed consultation |
| POST | `/api/consultations/{id}/care-plan` | Assigned doctor. Record diagnosis, medicines, outcome and optional referral, then issue an invoice |
| POST | `/api/consultations/{id}/finalize` | Assigned doctor. Compatibility route using `diagnosis` and `medicationsJson` |
| POST | `/api/appointments/{id}/accept` | Booking patient. Accept the care plan and invoice |
| POST | `/api/appointments/{id}/demo-pay` | Booking patient. Record a simulated invoice payment |

### Administration and reporting

| Method | Endpoint | Access and purpose |
| --- | --- | --- |
| GET | `/api/admin/doctor-applications` | Hospital or unassigned clinic admin. List applications in the caller's queue |
| GET | `/api/admin/doctor-applications/count` | Admin. Count eligible pending applications in the caller's queue, or across the platform for the master admin |
| GET | `/api/admin/doctor-applications/{profileId}/certificate` | Assigned reviewer. Download an eligible pending applicant's certificate |
| POST | `/api/admin/doctor-applications/{profileId}/approve` | Assigned reviewer. Approve an eligible application and record the reviewer and time |
| GET | `/api/admin/accounts` | Master admin. List managed administrators |
| POST | `/api/admin/accounts` | Master admin. Create an administrator using email, password and hospital assignment |
| PATCH | `/api/admin/accounts/{id}/hospital` | Master admin. Assign an administrator to a hospital |
| PATCH | `/api/admin/accounts/{id}` | Master admin. Set the administrator's active status |
| GET | `/api/dashboard` | Patient, approved doctor or clinic admin. Read role-scoped visit and demo billing statistics |
| GET | `/api/public/impact` | Public. Count completed consultations and unique patients consulted |

### Example request

Patient registration

```http
POST /api/auth/register
Content-Type: application/json
```

```json
{
  "email": "patient@example.test",
  "password": "<user-chosen-password>",
  "fullName": "Example Patient",
  "bloodGroup": "O+",
  "emergencyContact": "5551234567"
}
```

| HTTP status | Meaning |
| --- | --- |
| 200 | Successful read or action |
| 201 | Administrator created |
| 202 | Verification or email-code request accepted |
| 204 | Successful update or action with no response body |
| 400 | Invalid input or disallowed workflow state |
| 401 | Authentication required or credentials invalid |
| 403 | Account or role does not permit the action |
| 404 | Resource unavailable |
| 409 | Data conflict |
| 413 | Upload exceeds the configured limit |
| 429 | Request limit reached |
| 503 | Email verification service unavailable |

See the [complete API reference](carelink/docs/API.md) for Java handler names, exact input fields and response behavior.

## Request handling and performance

| Mechanism | Effect |
| --- | --- |
| JDBC connection pooling | Reuses database connections between requests |
| Stateless JWT authentication | Validates signed tokens and current account state on protected requests |
| Transactions and pessimistic locks | Coordinate concurrent bookings and appointment state changes |
| Database indexes and unique constraints | Support account, approval and email queue operations |
| Asynchronous email-code executor | Delivers sign-in and reset codes off the HTTP request thread with 2 core workers, up to 4 workers and a queue of 32 tasks |
| Durable notification queue | Defers event notifications and retries failed sends. The scheduled worker handles up to 10 items per cycle |
| Controlled frontend polling | Each live query waits for the preceding request to complete before polling again, usually after 3 seconds |
| Lazy-loaded frontend modules | Loads sign-in artwork and PDF generation on demand |

Registration sends its initial verification email synchronously, while BCrypt verification consumes CPU. These paths have different costs from directory and dashboard reads.

### Measured local read performance

On 20 December 2026, a short read-only benchmark ran against the combined Docker application and PostgreSQL on a Windows laptop with 12 logical processors and 7.7 GiB host memory. Docker reported 12 logical CPUs and approximately 1.92 GiB engine memory. The database contained 7 accounts, 4 doctor profiles, 1 appointment and 3 hospitals.

The workload rotated through five GET endpoints over the local loopback connection. Public reads included `/api/public/impact`, `/api/doctors` and `/api/hospitals`. Authenticated reads included `/api/auth/me` and `/api/dashboard` using a demo administrator JWT.

After a three-second warm-up with five workers, each concurrency level ran for five seconds. Workers made one request at a time without a think-time delay. Latency includes reading the full response body.

| Concurrent request workers | Successful requests | Successful req/s | Median latency | p95 latency | Failed requests |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 978 | 195.5 | 4.7 ms | 8.9 ms | 0 |
| 5 | 2,780 | 554.7 | 8.7 ms | 15.9 ms | 0 |
| 20 | 3,207 | 640.6 | 28.7 ms | 49.9 ms | 0 |
| 40 | 5,335 | 1,059.3 | 36.0 ms | 54.9 ms | 0 |

The four measured stages completed **12,300 successful HTTP requests with zero failures**. At 40 concurrent workers, 95% of successful requests completed within 54.9 ms.

### Capacity and scaling considerations

The benchmark demonstrates short-duration read throughput at 40 concurrent request workers on a small dataset. Maximum supported concurrent users, sustained throughput and mixed read/write capacity remain unmeasured.

A clinic-admin dashboard currently performs six recurring requests per polling cycle, including the directory and hospital queries, appointment list, dashboard metrics, profile and application count. At a three-second polling interval, 100 open dashboards could generate approximately 200 reads per second before focus refreshes, user actions and other traffic. This is a workload estimate.

Capacity depends on database size, index selectivity, CPU, memory, database connection pool, network latency, email throughput and the workload. Several clinic list and dashboard queries retrieve collections and aggregate results in Java, so larger histories can increase response size and query costs. Pagination and database-side aggregates are relevant scaling work.

For deployment sizing, test representative account, appointment and invoice volumes over longer durations with mixed booking and consultation writes and controlled SMTP traffic. Track latency percentiles, errors, resource use, notification queue depth and database connections while increasing load.

Reproduce the local benchmark from the inner `carelink` directory with a running application and Node.js installed.

```powershell
node .\sample-test-runs\Measure-ReadPerformance.mjs
```

The default workload measures public reads. Set `CARELINK_BENCHMARK_TOKEN` in the current process environment to a valid test administrator JWT to include the authenticated endpoints used in the recorded run. The optional `CARELINK_BENCHMARK_URL` selects the target URL.

## Security and application limits

- Registration and administrator creation require a password of at least 12 characters. The database stores BCrypt hashes.
- Registration, sign-in and password-reset codes expire after 10 minutes. Registration permits five requests per hour and five invalid guesses per challenge. Sign-in and reset requests also enforce a 60-second cooldown and a five-per-hour request limit.
- JWTs expire after 24 hours. Password reset, administrative deactivation and hospital reassignment revoke earlier sessions through account state and password revision checks.
- Doctor certificate uploads accept PDF, JPEG or PNG content up to 5 MB. Doctors can retrieve their own files, and assigned reviewers can retrieve certificates for eligible pending applications.
- Patients can hold up to three pending appointments. A care plan can contain up to 30 medicine items.
- Google sign-in uses a short-lived browser handoff and the Google-verified email to create new patient accounts.
- Gmail credentials, Google OAuth credentials, JWT signing keys and database passwords are supplied through runtime configuration. Local credential files are excluded from version control.

Production use with real clinical data requires security, privacy, operational and regulatory review, including complete hospital-level data isolation, access auditing, backup and recovery, and secure deployment configuration.

## Running locally

```powershell
git clone https://github.com/vignesh26-09/Carelink.git
cd Carelink\carelink
```

### Combined Docker application

1. Start Docker Desktop with Linux containers. Follow the [local setup guide](carelink/LOCAL-RUN.md) to configure PostgreSQL and create local encrypted launcher settings.
2. Configure Gmail and optional Google OAuth credentials privately in your environment. Apply missing database migrations as described in the [application guide](carelink/docs/APPLICATION-GUIDE.md).
3. Build and start the combined application.

```powershell
docker build -t carelink:local .
.\scripts\start-docker-app.ps1
```

Open [http://localhost:10000](http://localhost:10000). For same-Wi-Fi access, the launcher accepts `-LanAddress` with the laptop's current IPv4 address. PostgreSQL uses port 5433 on the host. Google OAuth requires an authorized redirect URI for the chosen browser URL.

Stop the local containers while preserving the database volume.

```powershell
docker stop carelink-app carelink-local-db-1
```

### Development mode

The development environment runs Vite on port 5173 and Spring Boot on port 1327. For temporary development data, the in-memory option uses H2.

```powershell
npm --prefix Frontend ci
.\scripts\start-local.ps1 -InMemory
```

For persistent development data, use the PostgreSQL Docker option in the local setup guide.

## Testing

```powershell
.\mvnw.cmd test
npm --prefix Frontend run build
.\sample-test-runs\Smoke-Test.ps1
```

Backend tests cover registration, password hashing, OTP sign-in and resets, Google OAuth handoff, booking rules, consultation states, billing, profile editing and hospital-scoped approvals. Browser tests cover user journeys and responsive views. The smoke test checks the frontend, public APIs and protected routes.

## Documentation

| Guide | Contents |
| --- | --- |
| [Application guide](carelink/docs/APPLICATION-GUIDE.md) | Installation, workflows, database migrations and troubleshooting |
| [API reference](carelink/docs/API.md) | Endpoint methods, Java handlers, authorization and payloads |
| [Requirements](carelink/requirements/README.md) | Software and runtime environment settings |
| [Local setup](carelink/LOCAL-RUN.md) | Database, email, OAuth and development configuration |
| [Sample test runs](carelink/sample-test-runs/README.md) | Automated checks and manual scenarios |
| [Deployment notes](carelink/RENDER-DEPLOY.md) | Optional hosted demonstration configuration |

The application root is [carelink/](carelink/).
