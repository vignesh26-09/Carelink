import { ErrorState, StatCard } from "./Surfaces";
import type { Doctor } from "../../lib/types";
export const money = (n?: number | string | null) =>
  new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" }).format(
    Number(n || 0),
  );
export const date = (n?: string | null) =>
  n
    ? new Date(n).toLocaleString([], {
        dateStyle: "medium",
        timeStyle: "short",
      })
    : "—";
export const name = (d: Doctor) =>
  d.fullName || d.account?.email?.split("@")[0] || "CareLink specialist";
export const labels: Record<string, string> = {
  PENDING: "In queue · awaiting approval",
  CONFIRMED: "In queue · confirmed",
  IN_PROGRESS: "In progress",
  COMPLETED: "Completed",
  CANCELLED: "Cancelled",
};
export function ErrorBox({ error }: { error?: string }) {
  return error ? <ErrorState message={error} /> : null;
}
export function Metric({
  label,
  value,
}: {
  label: string;
  value?: React.ReactNode;
}) {
  return (
    <StatCard
      label={label}
      value={value}
      tone={
        label.toLowerCase().includes("awaiting")
          ? "warning"
          : label.toLowerCase().includes("completed")
            ? "success"
            : "info"
      }
    />
  );
}
