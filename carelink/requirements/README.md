# CareLink requirements

## Software and services

| Requirement | Use |
| --- | --- |
| Git | Clone and maintain the repository |
| Windows PowerShell | Run the supplied launch and smoke scripts |
| Docker Desktop with Linux containers and Compose | Run PostgreSQL and build the combined application image |
| Java 21 JDK | Run Spring Boot and the Maven tests on the host |
| Node.js 22 and npm | Run or build React on the host |
| PostgreSQL 18 | Persist application data using Docker or a native instance |
| Gmail with 2-Step Verification and an App Password | Send registration codes, sign-in links or codes, resets, and notices |
| Chrome and a local SMTP inbox such as Mailpit | Run the existing Playwright journeys |

The combined image builds Java and React inside Docker. The Maven Wrapper pins Maven tooling. Backend dependencies are in [pom.xml](../pom.xml) and frontend dependencies are locked by [package-lock.json](../Frontend/package-lock.json).

## Runtime settings

| Setting | Purpose |
| --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Production JDBC URL and database credentials |
| `JWT_SECRET` | Signs sessions and protects verification-code digests |
| `CORS_ALLOWED_ORIGINS` | Comma-separated browser origins allowed by the API |
| `GMAIL_USER`, `GMAIL_APP_PASSWORD` | Authenticated Gmail SMTP at `smtp.gmail.com:587` with required STARTTLS. Aliases are `MAIL_USERNAME` and `MAIL_PASSWORD`. |
| `CARELINK_SIGN_IN_URL` | Browser URL embedded in sign-in emails |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | OAuth Web application credentials for **Continue with Google** |
| `CARELINK_SESSION_COOKIE_SECURE` | Set to `true` for the OAuth session cookie on an HTTPS deployment |
| `CARELINK_MASTER_ADMIN_EMAIL` | Optional bootstrap for a single owner, using an unused inbox controlled by the operator |
| `CARELINK_DEMO_DOCTORS_ENABLED` | Optional demo directory and availability |
| `CARELINK_MAIL_ENABLED`, `MAIL_FROM`, `RESEND_API_KEY` | Optional account email fallback when Gmail is absent. Registration codes use Gmail. |

Supply secrets at runtime or through the local launcher's encrypted settings. Keep them out of source control and Docker build arguments.

## Functional requirements

| Area | Expected behavior |
| --- | --- |
| Registration | Patient and doctor applicants verify a six-digit code before signing in. Passwords are stored as BCrypt hashes. |
| Sign-in | Verified, active users can use a password, email code, or single-use link. Password reset invalidates previous sessions. |
| Doctor onboarding | Clinic admins provision doctors or approve verified applicants. Pending doctors can view their own details while they wait. The clinical workspace and bookings require approval. |
| Scheduling | Approved doctors publish availability. Patients can book a future open slot and view or cancel their own visits. |
| Consultation | The assigned doctor confirms and starts a visit, then records the diagnosis, medicines, outcome, or in-person referral. |
| Billing demo | Patients review invoices, accept the care plan, record a simulated payment, and download a receipt. |
| Administration | Clinic admins manage patient and doctor accounts. Only the owner manages other clinic admins. |
| Email | Sign-in, account, and appointment notices queue for delivery with retry. Appointment notices go to both account holders. |

See the [application guide](../docs/APPLICATION-GUIDE.md) for setup and workflows.
