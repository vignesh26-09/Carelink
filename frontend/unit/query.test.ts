import { afterEach, expect, it } from "vitest";
import { invalidateEvent, queryClient } from "../src/lib/query";
afterEach(() => queryClient.clear());
it("invalidates appointment and slot queries without invalidating unrelated account data", () => {
  const appointment = ["appointments", "test"];
  const slots = ["slots", "test"];
  const accounts = ["accounts", "test"];
  for (const key of [appointment, slots, accounts])
    queryClient.setQueryData(key, []);
  invalidateEvent("appointment.updated");
  expect(queryClient.getQueryState(appointment)?.isInvalidated).toBe(true);
  expect(queryClient.getQueryState(slots)?.isInvalidated).toBe(true);
  expect(queryClient.getQueryState(accounts)?.isInvalidated).toBe(false);
});
