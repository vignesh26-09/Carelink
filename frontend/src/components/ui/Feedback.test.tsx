import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import "../../i18n";
import { FormErrorSummary } from "./Feedback";

describe("FormErrorSummary", () => {
  it("renders linked errors inside an alert region", () => {
    render(
      <FormErrorSummary
        errors={[
          { fieldId: "email", message: "Enter a valid email address." },
          { fieldId: "password", message: "Enter your password." },
        ]}
      />,
    );
    expect(screen.getByRole("alert")).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "Enter a valid email address." }),
    ).toHaveAttribute("href", "#email");
    expect(
      screen.getByRole("link", { name: "Enter your password." }),
    ).toHaveAttribute("href", "#password");
  });

  it("renders nothing when there are no errors", () => {
    const { container } = render(<FormErrorSummary errors={[]} />);
    expect(container.firstChild).toBeNull();
  });
});
