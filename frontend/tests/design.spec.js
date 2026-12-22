import { expect, test } from "@playwright/test";
import { AxeBuilder } from "@axe-core/playwright";
const tags = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"];
async function expectAccessible(page) {
  const result = await new AxeBuilder({ page }).withTags(tags).analyze();
  expect(
    result.violations.filter(
      ({ impact }) => impact === "serious" || impact === "critical",
    ),
  ).toEqual([]);
}
for (const width of [320, 1440])
  for (const theme of ["light", "dark"]) {
    test(`design catalogue: ${theme}, ${width}px`, async ({ page }) => {
      await page.setViewportSize({ width, height: 900 });
      await page.emulateMedia({ colorScheme: theme, reducedMotion: "reduce" });
      await page.goto("/design");
      await expect(
        page.getByRole("heading", { name: "CareLink design system" }),
      ).toBeVisible();
      await expect(page.locator("html")).toHaveAttribute("data-theme", theme);
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
      ).toBe(true);
      await expectAccessible(page);
      await page.getByRole("button", { name: "Open dialog" }).click();
      await expect(
        page.getByRole("dialog", { name: "Review appointment" }),
      ).toBeVisible();
      await expectAccessible(page);
      await page.keyboard.press("Escape");
      await expect(page.getByRole("dialog")).toHaveCount(0);
      await page.getByRole("button", { name: "Open drawer" }).click();
      await expect(
        page.getByRole("dialog", { name: "Notifications" }),
      ).toBeVisible();
      await expectAccessible(page);
      await page.keyboard.press("Escape");
      await page.getByRole("button", { name: "Profile menu" }).click();
      await expect(page.getByRole("menu")).toBeVisible();
      await expectAccessible(page);
      await page.keyboard.press("Escape");
      await page.getByRole("button", { name: "Show error toast" }).click();
      await expect(
        page.getByRole("alert").filter({ hasText: "Unable to save changes." }),
      ).toBeVisible();
      await expectAccessible(page);
      await page.getByRole("button", { name: "Dismiss notification" }).click();
      await page
        .locator("summary", { hasText: "Example visits by day" })
        .click();
      await expect(
        page.getByRole("rowheader", { name: "Monday" }),
      ).toBeVisible();
    });
  }
