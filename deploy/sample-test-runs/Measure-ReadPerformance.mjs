// Local read-only benchmark using the Node.js built-in HTTP client.
const baseUrl = process.env.CARELINK_BENCHMARK_URL || "http://127.0.0.1:10000";
const token = process.env.CARELINK_BENCHMARK_TOKEN;
const requests = [
  { path: "/api/public/impact" },
  { path: "/api/doctors" },
  { path: "/api/hospitals" },
  ...(token ? [
    { path: "/api/auth/me", authenticated: true },
    { path: "/api/dashboard", authenticated: true },
  ] : []),
];

async function measure(concurrency, seconds) {
  const started = performance.now();
  const deadline = started + seconds * 1000;
  const latency = [];
  const failures = {};
  await Promise.all(Array.from({ length: concurrency }, async (_, worker) => {
    let requestIndex = worker;
    while (performance.now() < deadline) {
      const request = requests[requestIndex++ % requests.length];
      const before = performance.now();
      try {
        const response = await fetch(new URL(request.path, baseUrl), {
          headers: request.authenticated ? { Authorization: `Bearer ${token}` } : {},
          signal: AbortSignal.timeout(10000),
        });
        await response.arrayBuffer();
        if (!response.ok) {
          failures[response.status] = (failures[response.status] || 0) + 1;
          continue;
        }
        latency.push(performance.now() - before);
      } catch {
        failures.network = (failures.network || 0) + 1;
      }
    }
  }));
  const elapsed = (performance.now() - started) / 1000;
  latency.sort((a, b) => a - b);
  const percentile = fraction => latency.length
    ? Number(latency[Math.ceil(fraction * latency.length) - 1].toFixed(1)) : null;
  return {
    concurrency, elapsed: Number(elapsed.toFixed(2)), successfulRequests: latency.length,
    requestsPerSecond: Number((latency.length / elapsed).toFixed(1)),
    p50ms: percentile(0.5), p95ms: percentile(0.95), failures,
  };
}

for (const request of requests) {
  const response = await fetch(new URL(request.path, baseUrl), {
    headers: request.authenticated ? { Authorization: `Bearer ${token}` } : {},
    signal: AbortSignal.timeout(10000),
  });
  await response.arrayBuffer();
  if (!response.ok) throw new Error(`Preflight ${request.path} returned HTTP ${response.status}`);
}

console.log("Read endpoints:", requests.map(request => request.path).join(", "));
await measure(5, 3); // Warm up the JVM and database connection pool.
for (const concurrency of [1, 5, 20, 40]) {
  console.log(JSON.stringify(await measure(concurrency, 5)));
}
