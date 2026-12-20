# CareLink application guide

CareLink connects a patient booking flow, a doctor workspace, clinic administration, and an owner workspace. The combined Docker image serves React and Spring Boot at one address. PostgreSQL runs separately and stores accounts, slots, appointments, care plans, invoices, email codes, and pending notices.

## 1. Start the app

Run commands from the repository root. See the [requirements](REQUIREMENTS.md) for software and environment variables.

| Mode | Start command | Open |
| --- | --- | --- |
| Temporary H2 database | `.\deploy\scripts\start-local.ps1 -InMemory` | `http://127.0.0.1:5173` |
| Local frontend and backend with Docker PostgreSQL | `.\deploy\scripts\start-local.ps1 -Docker` | `http://127.0.0.1:5173` |
| Local frontend and backend with native PostgreSQL | `.\deploy\scripts\start-local.ps1` | `http://127.0.0.1:5173` |
| Combined Docker app with PostgreSQL already set up | Build the image, then run the Docker launcher below | `http://127.0.0.1:10000` |

For the first three modes, install the frontend dependencies first with `npm --prefix frontend ci`. The local API listens on port `1327`. Add `-ConfigureGmail` to the local launcher to enter missing mail settings privately. H2 data clears when the backend shuts down.

### Combined Docker app

1. Start Docker Desktop with Linux containers. For first-time Windows setup, run the local launcher with `-Docker` once to create the local Docker PostgreSQL database, its schema, and the encrypted launcher settings. Wait for the API to start. For an existing CareLink Docker database, reuse its PostgreSQL container and volume.
2. Set `GMAIL_USER` to the dedicated sender address and supply `GMAIL_APP_PASSWORD` through your private environment. The Docker launch script reads the current process and Windows user environment.
3. To create the initial owner, set `CARELINK_MASTER_ADMIN_EMAIL` to an unused address you control. Set `CARELINK_DEMO_DOCTORS_ENABLED=true` to populate local demo availability. Omit it for a real directory.
4. For an older PostgreSQL database, apply the missing migrations in order before launching the production-profile image.

   | Order | Migration | Adds |
   | --- | --- | --- |
   | 1 | [Registration verification](../deploy/scripts/add-registration-verification.sql) | Verification and registration OTP state |
   | 2 | [Email codes](../deploy/scripts/add-email-codes.sql) | Sign-in and reset codes and session revision data |
   | 3 | [Administration and notifications](../deploy/scripts/add-admin-and-notifications.sql) | Doctor approval, owner access, and the email queue |
   | 4 | [Google sign-in](../deploy/scripts/add-google-sign-in.sql) | Google account linkage |
   | 5 | [Hospital workspaces](../deploy/scripts/add-hospital-workspaces.sql) | Hospital assignments, approval audit, and private doctor certificates |
   | 6 | [Profile details](../deploy/scripts/add-profile-details.sql) | Administrator names and private contact and qualification details |

   For the default local Docker database, use this form and substitute the appropriate filename for each migration.

   ```powershell
   Get-Content .\deploy\scripts\add-admin-and-notifications.sql -Raw |
     docker exec -i carelink-local-db-1 psql -X -v ON_ERROR_STOP=1 -U carelink -d carelink_database
   ```

5. Build and launch.

   ```powershell
   docker build -f deploy/Dockerfile -t carelink:local .
   .\deploy\scripts\start-docker-app.ps1
   ```

6. Open `http://127.0.0.1:10000`. Run the [smoke test](../deploy/sample-test-runs/README.md) to check the homepage, API, and directory.

The database volume is `carelink_pg18_data`. Use `docker stop carelink-app` to stop the combined app and `docker stop carelink-local-db-1` to stop the local database. Start the database before restarting the app. See [local setup details](LOCAL-RUN.md) for native PostgreSQL and transport settings, and [deployment notes](RENDER-DEPLOY.md) for the repository's hosted demo.

## 2. Use the application

Visitors can preview three sample hospitals on the landing page and see aggregate counts of unique patients consulted and completed visits. The photos illustrate the sample facilities. Availability opens after patient sign-in.

### Patient

1. Choose **Create account**, enter your details, and verify the six-digit code sent to your email. Use **Resend code** if needed.
2. Sign in through **Continue** for an email link and code, or **Use password** for password sign-in. **Forgot password?** sends a separate code so you can choose a new password.
3. Open **Doctors**, choose a doctor and an open time, enter a reason for your visit, and confirm. Exact appointment times require a signed-in patient account. **My bookings** shows status and available actions. Each patient can hold up to three pending appointments.
4. After the doctor completes the consultation, review the notes, medications or referral, and invoice. Accept the care plan, then use the demo payment option and download the PDF when available.

### Doctor

1. Choose **Create account → Apply as a doctor**, submit your details, and verify your email. If clinic staff created your account, use the sign-in instructions from your clinic.
2. After signing in as an applicant, check **Waiting for approval** and your submitted details. The workspace opens after clinic approval.
3. In **Availability**, add future slots or remove unused slots. Open **Appointments** to confirm and start a booking assigned to you.
4. Complete the consultation with a diagnosis, outcome, and optional medicines or an in-person referral. View invoices and demo earnings in **Invoices & earnings**.

### Clinic administrator and owner

1. A hospital administrator sees their assigned hospital's pending count and approval queue. Use **Doctor applications** to review verified applications and available certificates, then approve eligible doctors.
2. Unassigned clinic administrators manage the legacy unassigned approval queue and shared **Doctors & patients** account management. Account deactivation preserves appointment history.
3. As the owner, enter the configured owner inbox through **Sign in → Continue**. Use **Hospital network** to add facilities and **Administrators** to create, assign, deactivate or reactivate administrators. Assignment and deactivation revoke earlier sessions.
4. Use **My profile** to enter the administrator's name, contact number and qualifications.

## 3. Email, security, and data

- Registration codes are valid for 10 minutes. Email sign-in and reset codes are single-use and valid for 10 minutes. Repeated requests and guesses are limited.
- Passwords use BCrypt. The server stores code digests, issues JWTs at sign-in, and checks role and account status for protected actions.
- The email queue retries failed delivery. Notices cover sign-ins, verification, booking and status changes, consultation updates, invoice acceptance, demo payments, password changes, account changes, doctor application and approval events, and availability changes. Clinical details stay in the workspace. Synthetic demo addresses skip account notices.
- **Hospital network** stores hospital records and administrator assignments in PostgreSQL. Doctor application and certificate access is hospital-scoped. Bookings use the shared backend directory. Payments and medicine fulfilment are simulated, and the PDF is a demo document.
- **Continue with Google** uses a verified Gmail or Google Workspace address. First-time patients enter their name, blood group, and emergency contact before getting a CareLink account. Existing active, email-verified accounts keep their role and doctor approval status. See [Google OAuth setup](LOCAL-RUN.md#google-sign-in).

## 4. Troubleshooting and references

| Symptom | Check |
| --- | --- |
| App fails to start | Check the Docker PostgreSQL container, then confirm the JDBC URL, database settings, and schema migrations. The combined app logs are available via `docker logs --tail 80 carelink-app`. |
| Registration returns `503` | Check the Gmail sender and App Password in the backend runtime, SMTP connectivity, and Gmail's acceptance of the credentials. |
| Sign-in link opens the wrong address | Verify `CARELINK_SIGN_IN_URL` matches the browser URL. Links produced by the Docker launcher use port `10000`. |
| Doctor directory is empty | Verify the doctor is active, email-verified, and approved. For the local demo, enable demo doctors and restart. |
| Doctor appears without times | Confirm there is a future unbooked slot. Demo slots are seeded for the next three days on boot. |
| The owner tab is missing | Verify you signed in to the account configured by `CARELINK_MASTER_ADMIN_EMAIL`. Ordinary clinic admins use **Doctors & patients**. |

The [API reference](API.md) lists all HTTP methods and controller handlers. [Sample test runs](../deploy/sample-test-runs/README.md) covers automated checks and role-by-role examples.
