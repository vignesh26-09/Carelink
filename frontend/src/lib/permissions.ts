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
  | "network";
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
  patient: ["overview", "profile", "doctors", "bookings", "invoices"],
  doctor: ["overview", "profile", "bookings", "schedule", "invoices"],
  hospitalAdmin: ["overview", "profile", "applications"],
  platformAdmin: [
    "overview",
    "profile",
    "network",
    "applications",
    "administrators",
  ],
  legacyAdmin: [
    "overview",
    "profile",
    "applications",
    "accounts",
    "bookings",
    "invoices",
  ],
  staff: ["overview", "profile"],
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
  if (["/hospitals", "/doctors"].includes(path) && canBook(profile))
    return value;
  return null;
}
