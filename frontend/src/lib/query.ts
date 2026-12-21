import { QueryClient, useQuery } from "@tanstack/react-query";
import { useSyncExternalStore, useCallback } from "react";
import { errorMessage } from "./types";

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 30000,
      gcTime: 300000,
      retry: (_, error) =>
        !(
          error instanceof Error &&
          "status" in error &&
          Number(error.status) < 500
        ) && _ < 1,
      refetchOnWindowFocus: true,
      refetchIntervalInBackground: false,
    },
    mutations: { retry: false },
  },
});
const channel =
  typeof BroadcastChannel !== "undefined"
    ? new BroadcastChannel("carelink-updates")
    : null;
let connected = false;
const listeners = new Set<() => void>();
export function setStreamConnected(state: boolean) {
  if (connected === state) return;
  connected = state;
  for (const listener of listeners) listener();
}
function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}
const families: Record<string, string[]> = {
  "appointment.updated": [
    "appointments",
    "workspace",
    "slots",
    "schedule",
    "directory",
  ],
  "slot.changed": ["slots", "schedule", "directory"],
  "invoice.updated": ["appointments", "workspace", "billing"],
  "notification.created": [
    "notifications",
    "profile",
    "workspace",
    "applications",
  ],
  "notification.updated": ["notifications"],
  "profile.updated": ["profile", "workspace", "directory"],
  "admin.updated": [
    "accounts",
    "applications",
    "workspace",
    "directory",
    "profile",
  ],
  "directory.updated": ["directory", "applications", "workspace"],
};
export function invalidateEvent(event: string) {
  const keys = families[event];
  if (keys)
    for (const key of keys)
      void queryClient.invalidateQueries({ queryKey: [key] });
  else void queryClient.invalidateQueries();
}
channel?.addEventListener("message", (event) => {
  if (typeof event.data === "string") invalidateEvent(event.data);
});
export function announceChange(event = "all") {
  invalidateEvent(event);
  channel?.postMessage(event);
}
export function mutationEvent(path: string) {
  if (path.includes("/notifications")) return "notification.updated";
  if (path.includes("/appointments") || path.includes("/consultations"))
    return "appointment.updated";
  if (path.includes("/schedule") || path.includes("/slots"))
    return "slot.changed";
  if (path.includes("/admin/")) return "admin.updated";
  if (path.includes("/profile")) return "profile.updated";
  if (path.includes("/hospitals") || path.includes("/doctors"))
    return "directory.updated";
  return "all";
}
export function useCareQuery<T>(
  key: readonly unknown[],
  loader: (signal: AbortSignal) => Promise<T>,
  enabled = true,
) {
  const streaming = useSyncExternalStore(
    subscribe,
    () => connected,
    () => false,
  );
  const query = useQuery({
    queryKey: key,
    queryFn: ({ signal }) => loader(signal),
    enabled,
    refetchInterval: streaming && key[0] !== "directory" ? false : 30000,
  });
  const { refetch } = query;
  const refresh = useCallback(() => refetch(), [refetch]);
  return {
    data: query.data ?? null,
    error: query.error ? errorMessage(query.error) : "",
    updatedAt: query.dataUpdatedAt || null,
    refresh,
    isLoading: query.isLoading,
  };
}
