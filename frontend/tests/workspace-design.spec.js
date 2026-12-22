import { expect, test } from "@playwright/test";
import { AxeBuilder } from "@axe-core/playwright";
const tags = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];
for (const role of ["PATIENT", "DOCTOR", "CLINIC_ADMIN", "PLATFORM_ADMIN"]) {
  test(`mobile workspace and profile for ${role}`, async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 850 });
    await page.emulateMedia({ colorScheme: "dark", reducedMotion: "reduce" });
    const profile = {
      email: "sample@example.test",
      fullName: "Sample CareLink User",
      role: role === "PLATFORM_ADMIN" ? "CLINIC_ADMIN" : role,
      doctorApproved: true,
      masterAdmin: role === "PLATFORM_ADMIN",
      hospitalId: role === "CLINIC_ADMIN" ? "test-hospital" : null,
      emailVerified: true,
    };
    await page.route("**/api/**", async (route) => {
      const path = new URL(route.request().url()).pathname;
      let body = { content: [] };
      if (path.endsWith("/refresh")) body = { token: "synthetic-token" };
      else if (path.endsWith("/me")) body = profile;
      else if (path.endsWith("/my")) body = [];
      else if (path === "/api/v1/patient/profile")
        body = {
          id: "synthetic-patient",
          fullName: profile.fullName,
          bloodGroup: "O+",
          phone: "1234567890",
        };
      else if (path === "/api/v1/doctor/profile")
        body = {
          id: "synthetic-doctor",
          name: profile.fullName,
          specialty: "General medicine",
          experience: 8,
          fee: "500.00",
          languages: ["English"],
        };
      else if (path.endsWith("/consents"))
        body = {
          content: [
            { type: "TERMS", version: "2026-12-21" },
            { type: "PRIVACY", version: "2026-12-21" },
          ],
        };
      else if (path.endsWith("/dashboard"))
        body = { pendingAppointments: 0, inProgress: 0, completedVisits: 0 };
      else if (path.endsWith("/unread-count")) body = { unread: 0 };
      else if (path.endsWith("/count")) body = { pendingApprovals: 0 };
      else if (path.endsWith("/hospitals"))
        body = {
          content: [
            {
              id: "test",
              slug: "test-hospital",
              name: "Harbor Health Centre",
              address: "Chennai",
              hours: {},
            },
          ],
        };
      else if (path.endsWith("/events")) {
        await route.fulfill({
          status: 200,
          contentType: "text/event-stream",
          body: "event: ready\n\n",
        });
        return;
      }
      await route.fulfill({
        status: 200,
        contentType: "application/json",
        body: JSON.stringify(body),
      });
    });
    for (const path of ["/workspace/overview", "/workspace/profile"]) {
      await page.goto(path);
      await expect(page.locator("main h1").first()).toBeVisible();
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
      ).toBe(true);
      const result = await new AxeBuilder({ page }).withTags(tags).analyze();
      expect(
        result.violations
          .filter((v) => v.impact === "serious" || v.impact === "critical")
          .map((v) => ({ id: v.id, nodes: v.nodes.map((n) => n.target) })),
      ).toEqual([]);
    }
  });
}
