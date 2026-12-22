import http from "k6/http";
import { check, sleep } from "k6";
import { Counter, Rate, Trend } from "k6/metrics";

// CareLink mixed read/write k6 load test (booking contention + public directory).
// Usage:
//   BASE_URL=http://127.0.0.1:10001 k6 run deploy/loadtest/booking-loadtest.js
// Optional authenticated booking contention:
//   PATIENT_TOKEN=<jwt> SLOT_ID=<uuid> BASE_URL=http://127.0.0.1:10001 k6 run deploy/loadtest/booking-loadtest.js

const baseUrl = (__ENV.BASE_URL || "http://127.0.0.1:10000").replace(/\/$/, "");
const patientToken = __ENV.PATIENT_TOKEN || "";
const targetSlotId = __ENV.SLOT_ID || "";

const bookingSuccess = new Counter("carelink_booking_success");
const bookingConflict = new Counter("carelink_booking_conflict");
const readFailureRate = new Rate("carelink_read_failure_rate");
const directoryLatency = new Trend("carelink_directory_latency_ms");

export const options = {
  scenarios: {
    public_directory_reads: {
      executor: "ramping-vus",
      exec: "browseDirectory",
      startVUs: 1,
      stages: [
        { duration: "15s", target: 10 },
        { duration: "30s", target: 25 },
        { duration: "15s", target: 0 },
      ],
      gracefulRampDown: "5s",
    },
    ...(patientToken && targetSlotId
      ? {
          booking_contention: {
            executor: "per-vu-iterations",
            exec: "attemptContendedBooking",
            vus: 20,
            iterations: 1,
            maxDuration: "30s",
          },
        }
      : {}),
  },
  thresholds: {
    carelink_read_failure_rate: ["rate<0.01"],
    carelink_directory_latency_ms: ["p(95)<250", "p(99)<500"],
    http_req_failed: ["rate<0.05"],
  },
};

export function browseDirectory() {
  const endpoints = [
    "/api/v1/public/impact",
    "/api/v1/hospitals?size=20",
    "/api/v1/doctors?size=20&sort=name",
  ];
  for (const path of endpoints) {
    const res = http.get(`${baseUrl}${path}`, {
      tags: { endpoint: path.split("?")[0] },
    });
    directoryLatency.add(res.timings.duration);
    const ok = check(res, {
      "status is 200": (r) => r.status === 200,
      "no account fields leaked": (r) =>
        !path.startsWith("/api/v1/doctors") ||
        (!r.body.includes('"passwordHash"') &&
          !r.body.includes('"masterAdmin"')),
    });
    readFailureRate.add(!ok);
  }
  sleep(0.2);
}

export function attemptContendedBooking() {
  const idempotencyKey = `k6-${__VU}-${__ITER}-${Date.now()}`;
  const res = http.post(
    `${baseUrl}/api/v1/appointments`,
    JSON.stringify({
      slotId: targetSlotId,
      reason: "k6 concurrency contention check",
      mode: "IN_PERSON",
    }),
    {
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${patientToken}`,
        "Idempotency-Key": idempotencyKey,
      },
      tags: { endpoint: "/api/v1/appointments" },
    },
  );
  if (res.status === 200 || res.status === 201) {
    bookingSuccess.add(1);
  } else if (res.status === 409) {
    bookingConflict.add(1);
  }
  check(res, {
    "booking returns created or clean conflict": (r) =>
      [200, 201, 409].includes(r.status),
  });
}
