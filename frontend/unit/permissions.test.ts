import { describe, expect, it } from "vitest";
import {
  canAccessTab,
  canBook,
  homeFor,
  safeReturnTo,
} from "../src/lib/permissions";
import type { Profile } from "../src/lib/types";
const patient: Profile = {
  email: "patient@example.invalid",
  fullName: "Patient",
  role: "PATIENT",
  doctorApproved: false,
  masterAdmin: false,
};
describe("role navigation", () => {
  it("guards booking and admin pages", () => {
    expect(canBook(patient)).toBe(true);
    expect(canBook(null)).toBe(false);
    expect(canAccessTab(patient, "applications")).toBe(false);
    expect(
      canAccessTab(
        { ...patient, role: "CLINIC_ADMIN", hospitalId: "hospital" },
        "applications",
      ),
    ).toBe(true);
    expect(canAccessTab({ ...patient, role: "STAFF" }, "administrators")).toBe(
      false,
    );
  });
  it("routes pending doctors to approval and rejects external return targets", () => {
    expect(homeFor({ ...patient, role: "DOCTOR" })).toBe("/doctor/approval");
    expect(safeReturnTo("//example.org", patient)).toBeNull();
    expect(safeReturnTo("/workspace/accounts", patient)).toBeNull();
    expect(safeReturnTo("/workspace/profile?edit=true", patient)).toBe(
      "/workspace/profile?edit=true",
    );
  });
});
