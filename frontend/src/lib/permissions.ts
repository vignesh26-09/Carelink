import type { Profile } from "./types";
export type WorkspaceTab =
  | "overview"
  | "profile"
  | "doctors"
  | "bookings"
  | "invoices"
  | "schedule"
  | "applications"
  | "accounts"
  | "administrators"
  | "network"
  | "family"
  | "records"
  | "notifications"
  | "patients"
  | "memberships"
  | "departments"
  | "staff"
  | "hospital"
  | "reports"
  | "audit"
  | "walk-in"
  | "clinic-doctors"
  | "metrics";
export type Scope =
  | "visitor"
  | "patient"
  | "pendingDoctor"
  | "doctor"
  | "hospitalAdmin"
  | "platformAdmin"
  | "legacyAdmin"
  | "staff";
export function scope(profile: Profile | null): Scope {
  if (!profile) return "visitor";
  if (profile.role === "PATIENT") return "patient";
  if (profile.role === "DOCTOR")
    return profile.doctorApproved ? "doctor" : "pendingDoctor";
  if (profile.role === "STAFF") return "staff";
  if (profile.masterAdmin) return "platformAdmin";
  return profile.hospitalId ? "hospitalAdmin" : "legacyAdmin";
}
export const pendingDoctor = (profile: Profile | null) =>
  scope(profile) === "pendingDoctor";
export const canBook = (profile: Profile | null) =>
  scope(profile) === "patient";
const tabs: Record<Scope, WorkspaceTab[]> = {
  visitor: [],
  pendingDoctor: [],
  patient: [
    "overview",
    "bookings",
    "profile",
    "doctors",
    "invoices",
    "family",
    "records",
    "notifications",
  ],
  doctor: [
    "overview",
    "bookings",
    "profile",
    "schedule",
    "patients",
    "memberships",
    "invoices",
    "notifications",
  ],
  hospitalAdmin: [
    "overview",
    "applications",
    "profile",
    "clinic-doctors",
    "departments",
    "staff",
    "bookings",
    "reports",
    "audit",
    "hospital",
    "notifications",
  ],
  platformAdmin: [
    "overview",
    "network",
    "profile",
    "administrators",
    "applications",
    "metrics",
    "audit",
    "notifications",
  ],
  legacyAdmin: [
    "overview",
    "applications",
    "profile",
    "accounts",
    "bookings",
    "invoices",
    "notifications",
  ],
  staff: ["overview", "walk-in", "profile", "bookings", "notifications"],
};
export function workspaceTabs(profile: Profile | null) {
  return tabs[scope(profile)];
}
export function canAccessTab(
  profile: Profile | null,
  tab: string,
): tab is WorkspaceTab {
  return workspaceTabs(profile).includes(tab as WorkspaceTab);
}
export function homeFor(profile: Profile | null) {
  return pendingDoctor(profile) ? "/doctor/approval" : "/workspace/overview";
}
export function safeReturnTo(
  value: string | null,
  profile: Profile,
): string | null {
  if (
    !value ||
    !value.startsWith("/") ||
    value.startsWith("//") ||
    value.includes("\\")
  )
    return null;
  const path = value.split(/[?#]/)[0];
  if (path.startsWith("/workspace/"))
    return canAccessTab(profile, path.split("/")[2]) ? value : null;
  if (path.startsWith("/book/")) return canBook(profile) ? value : null;
  if (path === "/doctor/approval") return pendingDoctor(profile) ? value : null;
  if (
    (["/hospitals", "/doctors"].includes(path) ||
      path.startsWith("/hospitals/") ||
      path.startsWith("/doctors/")) &&
    canBook(profile)
  )
    return value;
  return null;
}
