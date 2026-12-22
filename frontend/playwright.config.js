import { defineConfig } from "@playwright/test";
export default defineConfig({
  testDir: "./tests",
  testMatch: "journey.spec.js",
  timeout: 240000,
  expect: { timeout: 15000 },
  workers: 1,
  use: {
    baseURL: process.env.CARELINK_TEST_BASE_URL ?? "http://127.0.0.1:10001",
    channel: process.env.CI ? "chromium" : "chrome",
    headless: true,
    actionTimeout: 20000,
    screenshot: "off",
    trace: "off",
  },
  reporter: "list",
});
