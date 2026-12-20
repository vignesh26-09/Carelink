# Sample test runs

Run these commands from the repository root. Keep test data synthetic. The smoke test only reads public information and checks that an anonymous profile request is refused.

## Live smoke test

```powershell
./deploy/sample-test-runs/Smoke-Test.ps1 -ExpectDemoDoctors
```

The default URL is `http://127.0.0.1:10000`. Pass `-BaseUrl http://127.0.0.1:5173` when using the Vite launcher. Omit `-ExpectDemoDoctors` when the dataset contains no sample accounts.

Example output with a freshly seeded demo directory

```text
PASS Frontend shell
PASS Public activity API
PASS Doctor directory (3 listed)
PASS Protected profile requires authentication (HTTP 401)
PASS Available slots require patient sign-in (HTTP 401 for visitors)
PASS Demo directory (3 doctors)
```

## Backend and frontend build

```powershell
./backend/mvnw.cmd -f backend/pom.xml verify
npm --prefix frontend ci
npm --prefix frontend run build
```

The Maven suite uses an in-memory database and mocks email delivery in registration and notification tests. It covers password hashing, OTP validation, access restrictions, booking, consultation, billing, and account approval. A successful run ends with `BUILD SUCCESS`. For Linux or macOS use `cd backend && ./mvnw verify`.

## Playwright browser journeys

Start the development app and a local SMTP inbox using the [test setup](../../docs/LOCAL-RUN.md#verification). The suite uses Chrome, the Vite URL, test-only seeded staff credentials, and PostgreSQL. Use a development database because the suite creates accounts, slots, and appointment history.

```powershell
Push-Location frontend
npx playwright test
Pop-Location
```

The suite covers stale sessions, public discovery, a patient-to-doctor-to-admin journey, doctor login, mobile layout, and a referral with a fee-only invoice.

## Read performance benchmark

With the local application running, use Node.js to measure short-duration read throughput at 1, 5, 20 and 40 concurrent request workers.

```powershell
node .\deploy\sample-test-runs\Measure-ReadPerformance.mjs
```

Set `CARELINK_BENCHMARK_TOKEN` to a valid test administrator JWT in the current process environment to include authenticated reads. The optional `CARELINK_BENCHMARK_URL` setting selects the target URL. See the [root README](../../README.md#measured-local-read-performance) for the measured workload and results.

## Manual examples

| Scenario | Run | Expected result |
| --- | --- | --- |
| Verify a patient | Register with a test inbox, try password sign-in, then enter the registration code and sign in again. | Sign-in is refused before verification and succeeds afterward. |
| Reset a password | Use **Forgot password?**, retrieve a test code, and set a new password. | The new password works and an earlier session is rejected. |
| Approve a doctor | Apply as a doctor, verify email, sign in, then approve the application from a clinic admin session. | The applicant sees **Waiting for approval** first. Approval opens the workspace and lists the doctor publicly. |
| Book and complete a visit | Use an approved test doctor who can sign in. Add a future slot, book it as a patient, then confirm, start, and complete it as the doctor. | The visit moves through pending, confirmed, in progress, and completed. Test inboxes receive the applicable notices when configured for those recipients. |
| Simulate payment | Review the completed visit as the patient, accept the invoice, and record a demo payment. | The invoice shows the simulated paid state and can be downloaded. |
| Manage clinic admins | Create a clinic admin from the owner account, sign in as the new admin, then deactivate and reactivate that account. | Owner controls appear only for the owner. Deactivation invalidates the existing admin session. |

To test live inbox delivery, use a controlled inbox and check receipt after the event. A successful build or SMTP login alone does not verify inbox receipt.
