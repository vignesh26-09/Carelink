# Running CareLink locally

## New isolated Compose stack

From the repository root use `./deploy/scripts/start-stack.ps1` (Windows) or `make up` (Linux/macOS). The combined image uses PostgreSQL 16, Mailpit and persistent private uploads. The launcher generates gitignored local keys and seed passwords; Mailpit is available on port 8025 and CareLink on port 10000. Stop with `./deploy/scripts/stop-stack.ps1` or `make down`. The older PostgreSQL 18 stack below remains available for existing local data. See [RUNBOOK.md](RUNBOOK.md) for backup, isolated E2E startup and metrics.

## Configuration

Use the local profile with PostgreSQL. Docker Desktop provides PostgreSQL without a native installation. Copy the root .env.example to .env.local and fill private settings for manual launches. Generate two independent 32-byte cryptographic keys. The Windows launchers manage these in their encrypted local credential store. Tests use disposable PostgreSQL containers.

## Run with Docker PostgreSQL

Start Docker Desktop with the Linux engine. From the project directory, run:

```powershell
.\deploy\scripts\start-local.ps1 -Docker
```

The launcher starts the official `postgres:18` image, waits for PostgreSQL, and starts the API and frontend. The database is `carelink_database`, the local user is `carelink`, and the JDBC URL is `jdbc:postgresql://127.0.0.1:5433/carelink_database`. The named volume `carelink_pg18_data` keeps data across restarts. Flyway creates and versions the schema on first boot; Hibernate validates it.

The launcher generates the database password and JWT secret and saves them in the Git-ignored, Windows-encrypted `.local-docker-secrets.xml` file. Keep it with the local volume. Docker receives the database password through a Compose secret. Set Gmail settings in the PowerShell session launching CareLink to enable registration email.

Check or stop the database with `docker compose -f deploy/compose.postgres.yaml ps` or `docker compose -f deploy/compose.postgres.yaml stop db`. Stopping it preserves the volume.

## Upgrade the existing unversioned database

Phase 3 introduces Flyway. An empty PostgreSQL database requires no special flag. For the complete schema from Phase 2, stop the application first and create a database backup. With the local database container running, copy a custom-format backup to an ignored private directory:

```powershell
docker exec carelink-local-db-1 pg_dump -U carelink -d carelink_database -Fc -f /tmp/carelink-before-phase3.dump
New-Item -ItemType Directory -Force .local-legacy-artifacts | Out-Null
docker cp carelink-local-db-1:/tmp/carelink-before-phase3.dump .local-legacy-artifacts/carelink-before-phase3.dump
docker exec carelink-local-db-1 rm /tmp/carelink-before-phase3.dump
$env:CARELINK_ADOPT_LEGACY_SCHEMA = "true"
```

Rebuild and launch the app using the commands below. The bootstrap compares the legacy table and column layout before recording baseline version 1. Flyway applies all pending versions and validates migration checksums on later starts. Remove the adoption variable after the first successful upgrade. If the layout differs, review it before proceeding. Restore backups into a separate database for verification. The backup contains private data and must remain protected.

## Build the combined application image

From the project directory, run `docker build -f deploy/Dockerfile -t carelink:local .`. The Dockerfile bundles React into the Spring Boot JAR. The resulting image serves `/` and `/api` from port `10000` by default. Run PostgreSQL as a separate service.

Supply `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `DATA_ENCRYPTION_KEY`, `APP_BASE_URL`, `SPRING_PROFILES_ACTIVE`, and `CORS_ALLOWED_ORIGINS` at container runtime. Provide Gmail settings at runtime when testing email. The Docker build excludes local secret files and does not take credentials as build arguments.

If local PostgreSQL is running in Docker, run `.\deploy\scripts\start-docker-app.ps1` from the PowerShell window where the Gmail variables are set. It starts or replaces the combined app on port `10000`, keeps the PostgreSQL volume, and passes existing Gmail settings to the app container without printing them.

## Run with native PostgreSQL

PostgreSQL 18 must be running on port 5433 with the existing carelink user and carelink_database.

Run deploy/scripts/start-local.ps1 in Windows PowerShell. The first run asks for the existing carelink database password (not the postgres administrator password). It validates the connection and saves the password and a stable JWT signing key with Windows user encryption in .local-secrets.xml, which Git ignores. Later runs reuse them. Do not share this file; another Windows account cannot decrypt it.

The launcher starts the backend at http://127.0.0.1:1327 and frontend at http://127.0.0.1:5173. Startup logs are backend-out.log, backend-err.log, and frontend/frontend-*.log. It does not stop an existing listener or change database passwords.

The older setup-local-postgres.ps1 is only for initial database provisioning; it changes the carelink database password. Use start-local.ps1 for normal restarts.

## Demo accounts

The three doctors are cardiologist@carelink.com, dermatologist@carelink.com, and physician@carelink.com. Administrator: admin@carelink.com.
Generated local passwords are in the ignored .local-carelink.properties file. This file is not a production configuration.
The temporary carelink.seed.reset-passwords flag should be false after credential verification.

## Local email capture

With Docker Desktop running, start Mailpit using `docker compose -f deploy/compose.postgres.yaml --profile mailpit up -d mailpit`. The compose file also requires its existing database secret environment variable when parsing the configuration. From the local backend process, set MAIL_HOST=localhost, MAIL_PORT=1025, MAIL_USERNAME=carelink@example.test, MAIL_SMTP_AUTH=false and MAIL_STARTTLS_ENABLED=false. Clear the Gmail credential aliases for this test. View captured messages at http://127.0.0.1:8025.

## Registration email verification

Set `GMAIL_USER` to the full Gmail sender address and set `GMAIL_APP_PASSWORD` privately to its Google App Password. The backend also accepts `MAIL_USERNAME` and `MAIL_PASSWORD` when the corresponding Gmail variables are unset. Restart it from the PowerShell session that has the credentials. CareLink connects to `smtp.gmail.com:587` with authenticated SMTP and required STARTTLS.

If the registration endpoint returns `503` and says registration email is unavailable, stop the backend and run `.\deploy\scripts\start-local.ps1 -Docker -ConfigureGmail`. Omit `-Docker` for native PostgreSQL. The launcher uses existing mail variables and prompts privately for missing values. It passes credentials entered at the prompt to the backend for that launch.

New patients get a six-digit verification code after registering. A code expires after 10 minutes. Each account allows five code requests per hour and five incorrect attempts per code. Registration and verification do not issue a session. After verification, sign in with the password used at registration.

Flyway preserves existing verification flags and password hashes. Newly self-registered accounts require verification, while staff accounts provisioned by an administrator are enabled by that administrator.

## Email notifications

CareLink uses Gmail SMTP for email notifications when the Gmail settings above are present. Successful sign-ins, appointment and consultation updates, invoice acceptance, demo payments, password changes, doctor approval, and account changes generate email. Appointment updates go to the patient and doctor. Messages contain no clinical details or passwords.

Notifications are saved with the event in PostgreSQL. The app retries failed deliveries in the background.

The master admin can add hospitals and assign administrators. New doctor applications go to the selected hospital’s approval queue. Previously submitted applications without a hospital remain in the unassigned platform-admin queue.

If Gmail is absent, you can configure a Resend sender for account notifications and email sign-in/reset. Supply these backend settings in the ignored .local-carelink.properties file:

    carelink.mail.enabled=true
    carelink.mail.from=CareLink <your-verified-sender@your-domain>
    carelink.mail.api-key=YOUR_PRIVATE_RESEND_KEY

Alternatively set CARELINK_MAIL_ENABLED, MAIL_FROM, and RESEND_API_KEY in the environment used to launch the backend. Restart the backend after configuration. Never commit a real key.

API reference: https://resend.com/docs/api-reference/emails/send-email

Synthetic `.test` addresses and local demo accounts are excluded from account notifications.

## Doctor onboarding and administrator setup

Applicants choose **Create account → Apply as a doctor**, verify their email, then sign in to track their application and view their submitted details. A clinic administrator opens **Doctors & patients** to review and approve applications or create a doctor account directly.

For the owner's first start, set `CARELINK_MASTER_ADMIN_EMAIL` to an unused, controlled email address before running `deploy/scripts/start-docker-app.ps1` or starting the backend. Then sign in by email and open **Administrators** to create, deactivate, or reactivate clinic admins. Keep the bootstrap address private to the operator and use the same address on future starts.

On the local Docker stack, set `CARELINK_DEMO_DOCTORS_ENABLED=true` before launching to seed three sample doctors with appointment availability. The next three days of sample slots are seeded on startup.

## Verification

Backend: mvn -f backend/pom.xml verify (uses disposable PostgreSQL via Testcontainers; requires Docker).
frontend build: cd frontend; npm run build.
Browser flows: cd frontend; npx playwright test.

Browser tests require both services, local Chrome, and the seeded credentials in .local-carelink.properties. The registration journeys use Mailpit to read synthetic verification messages. Use a local Mailpit SMTP listener on port 1025 and its HTTP UI on port 8025 (override the latter with CARELINK_TEST_MAILBOX_URL). Start the development backend with test-only SMTP settings:

```powershell
$env:GMAIL_USER = 'carelink@example.test'
$env:GMAIL_APP_PASSWORD = 'mailpit-test-only'
$env:SPRING_APPLICATION_JSON = '{"spring":{"mail":{"host":"127.0.0.1","port":1025,"properties":{"mail.smtp.auth":"false","mail.smtp.starttls.enable":"false","mail.smtp.starttls.required":"false"}}}}'
```

The tests create synthetic browser-<timestamp>@carelink.test patients, appointments, and a future slot in the local PostgreSQL database. They deactivate their synthetic patient at the end; they do not remove clinical history. An interrupted run can leave test fixtures active. Use only a development database.

The GitHub workflow runs backend tests and the frontend build. Browser flows are local and require the configured database and demo accounts.

## Email sign-in and password reset

Enter your email on the sign-in screen and choose **Continue**. To reset a password, choose **Use password** and then **Forgot password?**. Both flows use the same Gmail sender as registration if Gmail is configured. They require an active, verified account with a real inbox.

Each code is specific to its action, expires after 10 minutes, and can be used once. Wait at least one minute before requesting a replacement. Each action allows up to five sends per hour and five guesses per code. A password reset signs out existing sessions and requires signing in again.

Flyway manages the schema in every profile.

Sign-in emails include a single-use link and the six-digit code. Set CARELINK_SIGN_IN_URL to the public HTTPS frontend URL when deploying. Local links default to http://127.0.0.1:5173/.

## Google sign-in

1. Create an OAuth client of type **Web application** in Google Auth Platform. Set up its consent screen and add the accounts that will test it if the project is in testing mode.
2. Register the callback for the frontend address you use. For the combined Docker app, enter `http://127.0.0.1:10000/login/oauth2/code/google` and open CareLink using `http://127.0.0.1:10000`. For Vite, use `http://127.0.0.1:5173/login/oauth2/code/google`. On a hosted domain replace the scheme, host, and port with the app's public HTTPS origin. Set `CARELINK_SIGN_IN_URL` to that origin with a trailing slash and `CARELINK_SESSION_COOKIE_SECURE=true` on HTTPS.
3. Ensure the database is at the current Flyway version.
4. With Docker PostgreSQL running, launch CareLink using `.\deploy\scripts\start-docker-app.ps1 -ConfigureGoogle`. Enter the client ID and paste the client secret into the masked prompt. The prompt supplies the credentials to the new container. For a later container replacement, run it again or supply `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in your private runtime configuration. The launcher reads those settings from the PowerShell process or Windows user environment.

Google sign-in uses a verified Gmail or Google Workspace address and saves Google's stable account identifier. Existing accounts must be active and email-verified. New users enter their full name, blood group, and emergency phone number to create a patient account. Password sign-in, email-code sign-in, and account registration are available independently of the Google OAuth settings.
