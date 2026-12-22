import { expect, test } from "@playwright/test";
import { AxeBuilder } from "@axe-core/playwright";

const tags = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];

async function mockPublicApi(page) {
  await page.route("**/assets/hospitals/**", async (route) => {
    await route.fulfill({
      status: 200,
      contentType: "image/svg+xml",
      body: '<svg xmlns="http://www.w3.org/2000/svg" width="768" height="512"></svg>',
    });
  });
  await page.route("**/api/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    let body = { content: [], totalElements: 0, totalPages: 0 };
    if (path.endsWith("/refresh")) {
      await route.fulfill({
        status: 401,
        contentType: "application/json",
        body: JSON.stringify({ error: "No session" }),
      });
      return;
    }
    if (path.endsWith("/hospitals")) {
      body = {
        content: [
          {
            id: "11111111-1111-1111-1111-111111111111",
            slug: "harbor",
            name: "Harbor Health Centre",
            address: "Chennai",
            focus: "Family & heart care",
            imageUrl: "/assets/hospitals/harbor.jpg",
            hours: {},
          },
        ],
        totalElements: 1,
        totalPages: 1,
      };
    } else if (path.endsWith("/doctors")) {
      body = {
        content: [
          {
            id: "22222222-2222-2222-2222-222222222222",
            membershipId: "33333333-3333-3333-3333-333333333333",
            name: "Ananya Rao",
            specialty: "General medicine",
            hospital: "Harbor Health Centre",
            languages: ["English", "Tamil"],
            experience: 10,
            fee: "500.00",
            modes: ["IN_PERSON", "VIDEO"],
          },
        ],
        totalElements: 1,
        totalPages: 1,
      };
    } else if (path.endsWith("/public/impact")) {
      body = { patientsConsulted: 120, completedConsultations: 250 };
    }
    await route.fulfill({
      status: 200,
      contentType: "application/json",
      body: JSON.stringify(body),
    });
  });
}

const publicRoutes = [
  "/",
  "/signin",
  "/signin/password",
  "/register",
  "/doctor/apply",
  "/hospitals",
  "/doctors",
  "/terms",
  "/privacy",
];

for (const routePath of publicRoutes) {
  test(`public route a11y: ${routePath}`, async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 800 });
    await page.emulateMedia({ reducedMotion: "reduce" });
    await mockPublicApi(page);
    await page.goto(routePath);
    await expect(page.locator("main h1").first()).toBeVisible();
    expect(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= window.innerWidth,
      ),
    ).toBe(true);
    const result = await new AxeBuilder({ page }).withTags(tags).analyze();
    expect(
      result.violations
        .filter((v) => v.impact === "serious" || v.impact === "critical")
        .map((v) => ({ id: v.id, nodes: v.nodes.map((n) => n.target) })),
    ).toEqual([]);
  });
}

test("language switcher updates html lang and translates UI", async ({
  page,
}) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  await mockPublicApi(page);
  await page.goto("/");
  await expect(page.locator("html")).toHaveAttribute("lang", "en");
  await page.getByLabel(/Change language/i).selectOption("ta");
  await expect(page.locator("html")).toHaveAttribute("lang", "ta");
  await expect(page.getByRole("button", { name: "உள்நுழைக" })).toBeVisible();
  const result = await new AxeBuilder({ page }).withTags(tags).analyze();
  expect(
    result.violations.filter(
      (v) => v.impact === "serious" || v.impact === "critical",
    ),
  ).toEqual([]);
});

test("mobile public landing has no horizontal overflow", async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 740 });
  await page.emulateMedia({ reducedMotion: "reduce" });
  await mockPublicApi(page);
  await page.goto("/");
  await expect(page.locator("main h1").first()).toBeVisible();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= window.innerWidth,
    ),
  ).toBe(true);
});
