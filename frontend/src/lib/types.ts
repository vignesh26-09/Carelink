import type { components } from "./generated/api";

export type Schemas = components["schemas"];
export type Role = "PATIENT" | "DOCTOR" | "CLINIC_ADMIN" | "STAFF";
export type AuthResult = Schemas["AuthResponseDto"] & {
  profileRequired?: boolean;
  email?: string;
};
export type SignInLink = {
  provider?: "google";
  token?: string;
  email?: string;
  error?: string;
};
export type Profile = {
  email: string;
  role: Role;
  fullName: string;
  doctorApproved: boolean;
  masterAdmin: boolean;
  hospitalId?: string | null;
  emailVerified?: boolean;
  contactNumber?: string;
  qualification?: string;
  bloodGroup?: string;
  emergencyContact?: string;
  specialization?: string;
  consultationFee?: number;
  yearsOfExperience?: number;
  registrationNumber?: string;
  certificateUploaded?: boolean;
  doctorApplicationStatus?: string;
  rejectionReason?: string;
};
export type Hospital = {
  id: string;
  publicId: string;
  name: string;
  place: string;
  focus: string;
  address: string;
  phone?: string;
  timezone?: string;
  imageUrl?: string;
  hours: Record<string, string>;
};
export type Doctor = {
  id: string | number;
  publicId?: string;
  membershipId?: string;
  hospitalName?: string;
  languages?: string[];
  photo?: string;
  modes?: string[];
  nextAvailableDate?: string;
  fullName: string;
  specialization: string;
  consultationFee: number;
  yearsOfExperience?: number;
  hospitalId?: string | null;
  demo?: boolean;
  account?: { email?: string };
};
export type Slot = Required<Schemas["SlotSummary"]>;
export type Account = {
  id: number;
  email: string;
  active: boolean;
  verified: boolean;
  role?: Role;
  hospitalId?: string | null;
  doctorApproved?: boolean;
  masterAdmin?: boolean;
};
export type DoctorApplication = Doctor & {
  id: number;
  account: Account;
  registrationNumber?: string;
  certificateUploaded: boolean;
  membershipId?: string | null;
};
export type Patient = { id: number; fullName: string; account: Account };
export type Medicine = {
  name: string;
  instructions?: string;
  morningDose?: string | null;
  afternoonDose?: string | null;
  nightDose?: string | null;
  mealTiming?: string | null;
  quantity: number;
  unitPrice: number;
};
export type MedicineRow = {
  id: number;
  name: string;
  instructions: string;
  morningDose: string;
  afternoonDose: string;
  nightDose: string;
  mealTiming: string;
  quantity: number | string;
  unitPrice: number | string;
};
export type Invoice = {
  id: number;
  doctorFee: number;
  medicineTotal: number;
  total: number;
  itemsJson: string;
  status: string;
  inPersonRequired: boolean;
  referralNote?: string;
  outcome: string;
  issuedAt: string;
  acceptedAt?: string;
  paidAt?: string;
  deliveryStatus?: string;
};
export type Appointment = {
  id: number;
  publicId: string;
  patient: { id: number; fullName: string; account?: { email?: string } };
  doctor: Doctor;
  slot: Slot;
  status: string;
  reasonForVisit?: string;
  diagnosis?: string;
  medications?: string;
  consultationFeeSnapshot?: number;
  invoice?: Invoice | null;
};
export type DashboardStats = Required<Schemas["Dashboard"]>;
export type NotificationItem = Required<Schemas["Item"]>;
export type ActiveSession = Required<Schemas["Session"]>;
export type Page<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};
export type Refresh = () => void | Promise<unknown>;
export type FormEvent = React.FormEvent<HTMLFormElement>;
export function errorMessage(error: unknown): string {
  return error instanceof Error
    ? error.message
    : "Something went wrong. Please try again.";
}
export function errorStatus(error: unknown): number | undefined {
  return error instanceof Error &&
    "status" in error &&
    typeof error.status === "number"
    ? error.status
    : undefined;
}
export function formValues(
  form: HTMLFormElement,
): Record<string, string | number> {
  return Object.fromEntries(
    Array.from(new FormData(form), ([key, value]) => [
      key,
      typeof value === "string" ? value : value.name,
    ]),
  );
}

export type PublicSlot = Required<Schemas["Slot"]>;
