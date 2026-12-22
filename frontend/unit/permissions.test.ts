import { describe, expect, it } from "vitest";
import {
  canAccessTab,
  canBook,
  homeFor,
  pendingDoctor,
  safeReturnTo,
  scope,
  workspaceTabs,
} from "../src/lib/permissions";
import type { Profile } from "../src/lib/types";

const base: Profile = {
  email: "user@example.invalid",
  fullName: "Test User",
  role: "PATIENT",
  doctorApproved: false,
  masterAdmin: false,
};

const doctor: Profile = { ...base, role: "DOCTOR", doctorApproved: true };
const unapprovedDoctor: Profile = {
  ...base,
  role: "DOCTOR",
  doctorApproved: false,
};
const staff: Profile = { ...base, role: "STAFF", hospitalId: "harbor" };
const hospitalAdmin: Profile = {
  ...base,
  role: "CLINIC_ADMIN",
  hospitalId: "harbor",
};
const platformAdmin: Profile = {
  ...base,
  role: "CLINIC_ADMIN",
  masterAdmin: true,
};
const legacyAdmin: Profile = {
  ...base,
  role: "CLINIC_ADMIN",
  hospitalId: null,
  masterAdmin: false,
};

describe("role scopes and navigation matrix", () => {
  it("classifies all eight access scopes", () => {
    expect(scope(null)).toBe("visitor");
    expect(scope(base)).toBe("patient");
    expect(scope(unapprovedDoctor)).toBe("pendingDoctor");
    expect(scope(doctor)).toBe("doctor");
    expect(scope(staff)).toBe("staff");
    expect(scope(hospitalAdmin)).toBe("hospitalAdmin");
    expect(scope(platformAdmin)).toBe("platformAdmin");
    expect(scope(legacyAdmin)).toBe("legacyAdmin");
  });

  it("guards booking and workspace tabs per role", () => {
    expect(canBook(base)).toBe(true);
    expect(canBook(null)).toBe(false);
    expect(canBook(doctor)).toBe(false);
    expect(canBook(staff)).toBe(false);
    expect(canBook(hospitalAdmin)).toBe(false);
    expect(canBook(platformAdmin)).toBe(false);

    expect(pendingDoctor(unapprovedDoctor)).toBe(true);
    expect(pendingDoctor(doctor)).toBe(false);
    expect(workspaceTabs(unapprovedDoctor)).toEqual([]);

    expect(canAccessTab(base, "applications")).toBe(false);
    expect(canAccessTab(base, "family")).toBe(true);
    expect(canAccessTab(doctor, "schedule")).toBe(true);
    expect(canAccessTab(doctor, "staff")).toBe(false);
    expect(canAccessTab(staff, "walk-in")).toBe(true);
    expect(canAccessTab(staff, "administrators")).toBe(false);
    expect(canAccessTab(hospitalAdmin, "departments")).toBe(true);
    expect(canAccessTab(hospitalAdmin, "network")).toBe(false);
    expect(canAccessTab(platformAdmin, "network")).toBe(true);
    expect(canAccessTab(platformAdmin, "metrics")).toBe(true);
  });

  it("routes home paths and blocks unsafe or unauthorized returnTo URLs", () => {
    expect(homeFor(unapprovedDoctor)).toBe("/doctor/approval");
    expect(homeFor(doctor)).toBe("/workspace/overview");
    expect(homeFor(base)).toBe("/workspace/overview");

    expect(safeReturnTo("//example.org", base)).toBeNull();
    expect(safeReturnTo("/\\example.org", base)).toBeNull();
    expect(safeReturnTo("https://example.org", base)).toBeNull();
    expect(safeReturnTo("/workspace/accounts", base)).toBeNull();
    expect(safeReturnTo("/book/abc", doctor)).toBeNull();
    expect(safeReturnTo("/book/abc", base)).toBe("/book/abc");
    expect(safeReturnTo("/doctor/approval", unapprovedDoctor)).toBe(
      "/doctor/approval",
    );
    expect(safeReturnTo("/doctor/approval", doctor)).toBeNull();
    expect(safeReturnTo("/hospitals/harbor", base)).toBe("/hospitals/harbor");
    expect(safeReturnTo("/workspace/profile?edit=true", base)).toBe(
      "/workspace/profile?edit=true",
    );
  });
});
