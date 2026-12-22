import { test, expect } from "@playwright/test";
import { randomBytes, createHmac } from "node:crypto";
const mailbox =
  process.env.CARELINK_TEST_MAILBOX_URL ?? "http://127.0.0.1:8026";
const ownerEmail =
  process.env.CARELINK_TEST_OWNER_EMAIL ?? "owner@e2e.carelink.invalid";
function password() {
  return randomBytes(20).toString("base64") + "!Aa8";
}
async function codeFor(email, subject) {
  const message = new URL("/view/latest.txt", mailbox);
  message.searchParams.set("query", `to:"${email}" subject:"${subject}"`);
  let code;
  await expect
    .poll(
      async () => {
        const result = await fetch(message, {
          signal: AbortSignal.timeout(2500),
        });
        if (result.ok)
          code = (await result.text()).match(/\b([0-9]{6})\b/)?.[1];
        return Boolean(code);
      },
      { timeout: 30000 },
    )
    .toBe(true);
  return code;
}
function totp(secret) {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  let bits = "";
  for (const char of secret.toUpperCase().replace(/[^A-Z2-7]/g, ""))
    bits += alphabet.indexOf(char).toString(2).padStart(5, "0");
  const key = Buffer.from(bits.match(/.{8}/g).map((part) => parseInt(part, 2)));
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(Date.now() / 30000)));
  const hash = createHmac("sha1", key).update(counter).digest();
  const offset = hash.at(-1) & 15;
  return String((hash.readUInt32BE(offset) & 0x7fffffff) % 1000000).padStart(
    6,
    "0",
  );
}
async function finishMfa(page) {
  if (new URL(page.url()).pathname === "/mfa") {
    await expect(
      page.getByRole("heading", { name: "Set up your authenticator" }),
    ).toBeVisible();
    const secret = await page.locator("main code").innerText();
    await page.getByLabel("Six-digit authenticator code").fill(totp(secret));
    await page.getByRole("button", { name: "Verify", exact: true }).click();
    await expect(
      page.getByRole("heading", { name: "Save your recovery codes" }),
    ).toBeVisible();
    await page.getByRole("button", { name: "I have saved my codes" }).click();
  }
}
async function passwordLogin(page, email, pass) {
  await page.goto("/signin/password");
  await page.getByLabel("Email address").fill(email);
  await page.getByLabel("Password", { exact: true }).fill(pass);
  await page
    .locator("form")
    .getByRole("button", { name: "Sign in", exact: true })
    .click();
  await expect
    .poll(() => new URL(page.url()).pathname, { timeout: 20000 })
    .not.toBe("/signin/password");
  await finishMfa(page);
}
async function patientRegistration(page, email, pass) {
  await page.goto("/register");
  await page.getByLabel("Full name").fill("Synthetic Patient");
  await page.getByLabel("Email address").fill(email);
  await page.getByLabel("Password", { exact: true }).fill(pass);
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel("Blood group").selectOption("O+");
  await page.getByLabel("Emergency contact").fill("1234567890");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel("I accept the terms of use").check();
  await page.getByLabel("I accept the privacy notice").check();
  await page.getByRole("button", { name: "Create my account" }).click();
  await expect(
    page.getByRole("heading", { name: "Verify your email" }),
  ).toBeVisible();
  await page
    .getByLabel("Verification code")
    .fill(await codeFor(email, "Your CareLink registration code"));
  await page.getByRole("button", { name: "Verify email", exact: true }).click();
  await page.getByLabel("Password", { exact: true }).fill(pass);
  await page
    .locator("form")
    .getByRole("button", { name: "Sign in", exact: true })
    .click();
  await page.waitForURL("**/hospitals");
  await page
    .getByRole("button", { name: "Choose hospital", exact: true })
    .first()
    .click();
  await expect(
    page.getByRole("heading", { name: /Welcome, Synthetic Patient/ }),
  ).toBeVisible();
}
async function doctorRegistration(page, email, pass, hospital) {
  await page.goto("/doctor/apply");
  await page.getByLabel("Full name").fill("Synthetic Doctor");
  await page.getByLabel("Email address").fill(email);
  await page.getByLabel("Password", { exact: true }).fill(pass);
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page
    .getByLabel("Hospital", { exact: true })
    .selectOption({ label: hospital });
  await page.getByLabel("Specialization").fill("General medicine");
  await page.getByLabel("Consultation fee (INR)").fill("550");
  await page.getByLabel("Years of experience").fill("8");
  await page.getByLabel("Medical registration number").fill("SYNTHETIC-REG");
  await page.getByLabel("Qualifications").fill("Synthetic degree");
  await page
    .getByLabel("Languages (separated by commas)")
    .fill("English, Tamil");
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page
    .getByLabel("I confirm that my professional details are accurate")
    .check();
  await page.getByRole("button", { name: "Submit application" }).click();
  await expect(
    page.getByRole("heading", { name: "Verify your email" }),
  ).toBeVisible();
  await page
    .getByLabel("Verification code")
    .fill(await codeFor(email, "Your CareLink registration code"));
  await page.getByRole("button", { name: "Verify email", exact: true }).click();
  await page.getByLabel("Password", { exact: true }).fill(pass);
  await page
    .locator("form")
    .getByRole("button", { name: "Sign in", exact: true })
    .click();
  await expect
    .poll(() => new URL(page.url()).pathname)
    .not.toBe("/signin/password");
  await finishMfa(page);
  await expect(
    page.getByRole("heading", { name: "Waiting for approval" }),
  ).toBeVisible();
  await page.getByLabel("Certificate file").setInputFiles({
    name: "certificate.pdf",
    mimeType: "application/pdf",
    buffer: Buffer.from("%PDF-1.4 synthetic certificate"),
  });
  await page.getByRole("button", { name: "Upload", exact: true }).click();
  await expect(page.getByText("Upload complete.")).toBeVisible();
}
async function newPage(browser) {
  const context = await browser.newContext({
    reducedMotion: "reduce",
    viewport: { width: 1360, height: 900 },
  });
  return context.newPage();
}
test("J1-J8: patient, approved doctor and hospital administration on PostgreSQL", async ({
  browser,
}) => {
  const stamp = Date.now();
  const patientEmail = `patient-${stamp}@e2e.carelink.invalid`,
    doctorEmail = `doctor-${stamp}@e2e.carelink.invalid`,
    adminEmail = `admin-${stamp}@e2e.carelink.invalid`,
    staffEmail = `staff-${stamp}@e2e.carelink.invalid`;
  const pp = password(),
    dp = password(),
    ap = password(),
    sp = password();
  const patient = await newPage(browser),
    doctor = await newPage(browser),
    owner = await newPage(browser),
    admin = await newPage(browser),
    staff = await newPage(browser);
  const hospital = "Harbor Health Centre";
  await test.step("J1 Patient registration, OTP and family profile", async () => {
    await patientRegistration(patient, patientEmail, pp);
    await patient.goto("/workspace/family");
    await patient
      .getByRole("button", { name: "Add", exact: true })
      .first()
      .click();
    await patient.getByLabel("Family member name").fill("Synthetic Dependent");
    await patient.getByLabel("Relationship").fill("Child");
    await patient.getByLabel("Date of birth").fill("2018-01-01");
    await patient.getByRole("button", { name: "Save", exact: true }).click();
    await expect(
      patient.getByText("Synthetic Dependent", { exact: true }),
    ).toBeVisible();
  });
  await test.step("J8 Platform administrator creates hospital administrator", async () => {
    await owner.goto("/signin");
    await owner.getByLabel("Email address").fill(ownerEmail);
    await owner.getByRole("button", { name: "Continue", exact: true }).click();
    await owner
      .getByLabel("Six-digit code")
      .fill(await codeFor(ownerEmail, "Your CareLink sign-in"));
    await owner.getByRole("button", { name: "Continue", exact: true }).click();
    await expect.poll(() => new URL(owner.url()).pathname).not.toBe("/signin");
    await finishMfa(owner);
    await owner.goto("/workspace/administrators");
    await owner.getByRole("button", { name: "Create administrator" }).click();
    await owner.getByLabel("Email", { exact: true }).fill(adminEmail);
    await owner.getByLabel(/Initial password/).fill(ap);
    await owner
      .getByLabel("Hospital", { exact: true })
      .selectOption({ label: hospital });
    await owner.getByRole("button", { name: "Save", exact: true }).click();
    await expect(owner.getByText(adminEmail, { exact: true })).toBeVisible();
    await passwordLogin(admin, adminEmail, ap);
    await admin.waitForURL("**/workspace/overview");
  });
  await test.step("J2 Doctor registration, certificate and hospital approval", async () => {
    await doctorRegistration(doctor, doctorEmail, dp, hospital);
    await admin.goto("/workspace/applications");
    const application = admin
      .locator("section.ui-card")
      .filter({ hasText: "Dr. Synthetic Doctor" })
      .first();
    await expect(application).toBeVisible();
    await application
      .getByRole("button", { name: "Approve", exact: true })
      .click();
    await admin.getByRole("button", { name: "Confirm", exact: true }).click();
    await expect(application).toHaveCount(0);
    await doctor.reload();
    await doctor.waitForURL("**/workspace/overview");
    await doctor.goto("/workspace/schedule");
    for (const [index, hour] of [10, 11, 12].entries()) {
      const day = new Date(Date.now() + 2 * 86400000)
          .toISOString()
          .slice(0, 10),
        start = `${day}T${hour}:00`,
        end = `${day}T${hour}:30`;
      await expect(
        doctor.getByRole("button", { name: "Add availability", exact: true }),
      ).toBeEnabled();
      await doctor.getByLabel("Starts", { exact: true }).last().fill(start);
      await doctor.getByLabel("Ends", { exact: true }).last().fill(end);
      await doctor
        .getByRole("button", { name: "Add availability", exact: true })
        .click();
      await expect(
        doctor.getByText("Availability added.", { exact: true }),
      ).toBeVisible();
      await expect(doctor.locator(".slot-item")).toHaveCount(index + 1);
    }
  });
  let visitUrl;
  await test.step("J3 Search doctors, book a slot with optional attachment", async () => {
    await patient.goto("/workspace/doctors");
    await patient
      .getByLabel("Specialty", { exact: true })
      .fill("General medicine");
    await patient
      .getByLabel("Hospital", { exact: true })
      .selectOption({ label: hospital });
    await patient.getByRole("button", { name: "Search doctors" }).click();
    const card = patient
      .locator("article.doctor")
      .filter({ hasText: "Dr. Synthetic Doctor" })
      .first();
    await expect(card).toBeVisible();
    await card.getByRole("button", { name: "Book appointment" }).click();
    await patient.waitForURL("**/book/**");
    await patient.getByRole("radio").first().check();
    await patient
      .getByLabel("What would you like help with?")
      .fill("Synthetic visit");
    await patient.getByLabel("Upload an attachment").setInputFiles({
      name: "attachment.pdf",
      mimeType: "application/pdf",
      buffer: Buffer.from("%PDF-1.4 synthetic attachment"),
    });
    await patient.getByRole("button", { name: "Upload", exact: true }).click();
    await expect(patient.getByText("Upload complete.")).toBeVisible();
    await patient.getByRole("button", { name: "Review appointment" }).click();
    await patient.getByRole("button", { name: "Confirm appointment" }).click();
    await expect(
      patient.getByRole("heading", { name: "Appointment requested" }),
    ).toBeVisible();
    await patient.getByRole("button", { name: "View appointment" }).click();
    await patient.waitForURL("**/workspace/bookings/**");
    visitUrl = new URL(patient.url()).pathname;
  });
  await test.step("J4 Consultation and structured care plan", async () => {
    await doctor.goto(visitUrl);
    await doctor.getByRole("button", { name: "Confirm appointment" }).click();
    await patient.reload();
    await patient
      .getByRole("button", { name: "Check in", exact: true })
      .click();
    await doctor.reload();
    await doctor.getByRole("button", { name: "Start consultation" }).click();
    await doctor
      .getByLabel("Diagnosis", { exact: true })
      .fill("Synthetic diagnosis");
    await doctor.getByLabel("Clinical notes").fill("Synthetic notes");
    await doctor.getByRole("button", { name: "Add medicine" }).click();
    await doctor.getByLabel("Medicine name 1").fill("Synthetic medicine");
    await doctor.getByLabel("Instructions 1").fill("Synthetic instructions");
    await doctor.getByLabel("Morning dose 1").fill("1 tablet");
    await doctor.getByLabel("Meal timing 1").selectOption("AFTER_MEAL");
    await doctor.getByLabel("Quantity 1").fill("3");
    await doctor.getByLabel("Unit price 1").fill("10");
    await doctor.getByRole("button", { name: "Complete consultation" }).click();
    await expect(
      doctor.getByRole("heading", { name: "Consultation and prescription" }),
    ).toBeVisible();
  });
  await test.step("J5 Invoice acceptance, simulated payment and PDF", async () => {
    await patient.goto(visitUrl);
    await patient.getByRole("button", { name: "Accept invoice" }).click();
    await patient.getByRole("button", { name: /Pay .*demo/ }).click();
    await patient.getByRole("button", { name: "Confirm", exact: true }).click();
    await expect(
      patient.getByRole("button", { name: "Download receipt PDF" }),
    ).toBeVisible();
    const download = patient.waitForEvent("download");
    await patient.getByRole("button", { name: "Download receipt PDF" }).click();
    expect((await download).suggestedFilename()).toContain("receipt");
  });
  await test.step("J6 Staff walk-in, reschedule and cancellation", async () => {
    await admin.goto("/workspace/staff");
    await admin.getByRole("button", { name: "Create staff account" }).click();
    await admin.getByLabel("Staff name").fill("Synthetic Staff");
    await admin.getByLabel("Email", { exact: true }).fill(staffEmail);
    await admin.getByLabel(/Initial password/).fill(sp);
    await admin.getByRole("button", { name: "Save", exact: true }).click();
    await expect(admin.getByText(staffEmail, { exact: true })).toBeVisible();
    await passwordLogin(staff, staffEmail, sp);
    await staff.goto("/workspace/walk-in");
    await staff.getByLabel("Patient email").fill(patientEmail);
    await staff.getByRole("button", { name: "Find patient" }).click();
    await staff
      .getByLabel("Doctor", { exact: true })
      .selectOption({ label: "Synthetic Doctor ? General medicine" });
    await staff.getByRole("radio").first().check();
    await staff.getByLabel("Reason for visit").fill("Synthetic walk-in");
    await staff
      .getByRole("button", { name: "Book walk-in appointment" })
      .click();
    await expect(staff.getByText("Changes saved.")).toBeVisible();
    await patient.goto("/workspace/bookings");
    const pending = patient
      .locator("section.ui-card")
      .filter({ hasText: "requested" })
      .first();
    await pending.getByRole("button", { name: "View appointment" }).click();
    await patient
      .getByRole("button", { name: "Reschedule", exact: true })
      .click();
    await patient.getByRole("radio").first().check();
    await patient.getByRole("button", { name: "Confirm new time" }).click();
    await patient.getByRole("button", { name: "Cancel appointment" }).click();
    await patient.getByRole("button", { name: "Confirm cancellation" }).click();
    await expect(
      patient.locator(".ui-badge").filter({ hasText: "cancelled" }),
    ).toBeVisible();
  });
  await test.step("J7 records and data request", async () => {
    await patient.goto("/workspace/records");
    await patient.getByRole("button", { name: "Add", exact: true }).click();
    await patient.getByLabel("Date", { exact: true }).fill("2026-01-01");
    await patient.getByLabel("Category").selectOption("OTHER");
    await patient.getByLabel("Medical history entry").fill("Synthetic history");
    await patient.getByRole("button", { name: "Save", exact: true }).click();
    await expect(
      patient.getByText("Synthetic history", { exact: true }),
    ).toBeVisible();
    await patient.goto("/workspace/profile");
    await patient.getByRole("button", { name: "Request data export" }).click();
    await patient.getByRole("button", { name: "Confirm", exact: true }).click();
    await expect(patient.getByText("EXPORT", { exact: true })).toBeVisible();
    await admin.goto("/workspace/reports");
    await expect(
      admin.getByRole("heading", { name: "Hospital reports" }),
    ).toBeVisible();
    await admin.goto("/workspace/audit");
    await expect(
      admin.getByRole("heading", { name: "Audit log" }),
    ).toBeVisible();
  });
  for (const page of [patient, doctor, owner, admin, staff])
    await page.context().close();
});
