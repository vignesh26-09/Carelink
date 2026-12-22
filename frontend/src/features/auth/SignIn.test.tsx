import { cleanup, render, screen, fireEvent, waitFor } from "@testing-library/react";
import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import { http, HttpResponse } from "msw";
import { setupServer } from "msw/node";
import "../../i18n";
import { ThemeProvider } from "../../app/theme";
import { ApiClient } from "../../lib/api";
import SignIn from "./SignIn";

const server = setupServer();
beforeAll(() => {
  Object.defineProperty(window, "matchMedia", {
    writable: true,
    value: vi.fn().mockImplementation((query: string) => ({
      matches: false,
      media: query,
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
    })),
  });
  server.listen({ onUnhandledRequest: "error" });
});
afterEach(() => {
  cleanup();
  server.resetHandlers();
});
afterAll(() => server.close());

function renderSignIn(
  initialStage: "password" | "email" = "password",
  apiClient = new ApiClient(),
) {
  const complete = vi.fn().mockResolvedValue(undefined);
  render(
    <ThemeProvider>
      <SignIn
        api={apiClient.request}
        complete={complete}
        goHome={vi.fn()}
        createAccount={vi.fn()}
        incomingLink={null}
        clearLink={vi.fn()}
        initialEmail=""
        initialStage={initialStage}
        forgotPassword={vi.fn()}
        verifyEmail={vi.fn()}
      />
    </ThemeProvider>,
  );
  return { complete };
}

describe("SignIn form validation and auth flows", () => {
  it("validates email before submitting and toggles password visibility", async () => {
    renderSignIn("password");
    fireEvent.click(screen.getByRole("button", { name: "Sign in" }));
    expect(await screen.findByRole("alert")).toHaveTextContent(
      "Enter a valid email address.",
    );

    const passwordInput = screen.getByLabelText("Password");
    expect(passwordInput).toHaveAttribute("type", "password");
    fireEvent.click(screen.getByRole("button", { name: "Show password" }));
    expect(passwordInput).toHaveAttribute("type", "text");
    fireEvent.click(screen.getByRole("button", { name: "Hide password" }));
    expect(passwordInput).toHaveAttribute("type", "password");
  });

  it("requests an email code and transitions to the six-digit code step", async () => {
    let requestedEmail = "";
    server.use(
      http.post("*/api/auth/email-code/login/request", async ({ request }) => {
        const body = (await request.json()) as { email: string };
        requestedEmail = body.email;
        return HttpResponse.json({ sent: true });
      }),
    );

    renderSignIn("email");
    fireEvent.change(screen.getByLabelText("Email address"), {
      target: { value: "patient@example.invalid" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Continue" }));

    expect(
      await screen.findByRole("heading", { name: "Check your email" }),
    ).toBeVisible();
    expect(requestedEmail).toBe("patient@example.invalid");
  });

  it("shows rate-limit countdown when the API returns 429 with Retry-After", async () => {
    server.use(
      http.post("*/api/auth/login", () =>
        HttpResponse.json(
          { detail: "Too many attempts. Please wait before trying again." },
          { status: 429, headers: { "Retry-After": "60" } },
        ),
      ),
    );

    renderSignIn("password");
    fireEvent.change(screen.getByLabelText("Email address"), {
      target: { value: "patient@example.invalid" },
    });
    fireEvent.change(screen.getByLabelText("Password"), {
      target: { value: "wrong-password" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Sign in" }));

    await waitFor(() =>
      expect(screen.getByText(/Try again in/i)).toBeVisible(),
    );
    expect(screen.getByRole("button", { name: "Sign in" })).toBeDisabled();
  });
});
