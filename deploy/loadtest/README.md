# CareLink Load Testing (k6)

Run mixed public directory reads and optional contended booking writes against a running local or Compose CareLink stack.

## Prerequisites

- [k6](https://k6.io/docs/get-started/installation/) installed locally
- CareLink running (for example via `make up` or `.\deploy\scripts\start-stack.ps1`)
- Synthetic test data only (never point at real patient records)

## Read-only baseline

```powershell
$env:BASE_URL = "http://127.0.0.1:10000"
k6 run deploy/loadtest/booking-loadtest.js
```

## Mixed reads + contended booking race

Provide a test patient JWT and an `OPEN` future slot UUID to verify that 20 parallel booking attempts produce at most one created appointment and clean `409 Conflict` responses for the rest:

```powershell
$env:BASE_URL = "http://127.0.0.1:10000"
$env:PATIENT_TOKEN = "<synthetic-patient-jwt>"
$env:SLOT_ID = "<open-slot-uuid>"
k6 run deploy/loadtest/booking-loadtest.js
```

## Metrics to capture

| Metric | Target / Expectation |
| --- | --- |
| `carelink_read_failure_rate` | `< 1%` |
| `carelink_directory_latency_ms` | `p(95) < 250 ms`, `p(99) < 500 ms` |
| `carelink_booking_success` | `1` per contended slot |
| `carelink_booking_conflict` | `VUs - 1` (`409 Conflict`, zero `500` errors) |
| Actuator Prometheus | Check `carelink_bookings_created_total`, `carelink_bookings_conflicts_total`, `carelink_outbox_*`, and Hikari pool usage |

## Pre-Phase 7 historical baseline

See the [README](../../README.md#historical-local-read-benchmark-pre-phase-7) for the short read-only baseline recorded before Caffeine caching and query optimizations (12,300 requests, 1,059.3 req/s at 40 workers, 54.9 ms p95, zero failures).
