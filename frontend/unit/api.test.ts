import { afterAll, afterEach, beforeAll, expect, it } from "vitest";
import { http, HttpResponse } from "msw";
import { setupServer } from "msw/node";
import { ApiClient } from "../src/lib/api";
const server = setupServer();
beforeAll(() => server.listen({ onUnhandledRequest: "error" }));
afterEach(() => server.resetHandlers());
afterAll(() => server.close());
it("reuses cached data after an ETag response", async () => {
  let checks = 0;
  server.use(
    http.get("*/api/v1/hospitals", ({ request }) => {
      checks++;
      if (request.headers.get("If-None-Match") === '"one"')
        return new HttpResponse(null, { status: 304 });
      return HttpResponse.json({ content: [] }, { headers: { ETag: '"one"' } });
    }),
  );
  const client = new ApiClient();
  expect(await client.request("/api/v1/hospitals")).toEqual({ content: [] });
  expect(await client.request("/api/v1/hospitals")).toEqual({ content: [] });
  expect(checks).toBe(2);
});
it("refreshes once when concurrent authenticated requests expire", async () => {
  let renewals = 0;
  server.use(
    http.get("*/api/auth/me", ({ request }) =>
      request.headers.get("Authorization") === "Bearer renewed"
        ? HttpResponse.json({ role: "PATIENT" })
        : new HttpResponse(null, { status: 401 }),
    ),
    http.post("*/api/v1/auth/refresh", async () => {
      renewals++;
      return HttpResponse.json({ token: "renewed" });
    }),
  );
  const client = new ApiClient();
  client.establish("expired");
  expect(
    await Promise.all([
      client.request("/api/auth/me"),
      client.request("/api/auth/me"),
    ]),
  ).toEqual([{ role: "PATIENT" }, { role: "PATIENT" }]);
  expect(renewals).toBe(1);
  client.clear();
  expect(client.accessToken).toBeNull();
});

it("retains the booking idempotency key when replaying a request", async () => {
  const keys: (string | null)[] = [];
  server.use(
    http.post("*/api/v1/appointments", ({ request }) => {
      keys.push(request.headers.get("Idempotency-Key"));
      return request.headers.get("Authorization") === "Bearer renewed"
        ? HttpResponse.json({ status: "REQUESTED" }, { status: 201 })
        : new HttpResponse(null, { status: 401 });
    }),
    http.post("*/api/v1/auth/refresh", () =>
      HttpResponse.json({ token: "renewed" }),
    ),
  );
  const client = new ApiClient();
  client.establish("expired");
  await client.request("/api/v1/appointments", {
    method: "POST",
    body: JSON.stringify({ slotId: "test" }),
  });
  expect(keys).toHaveLength(2);
  expect(keys[0]).toMatch(/^[a-f0-9]{32}$/);
  expect(keys[0]).toBe(keys[1]);
});
