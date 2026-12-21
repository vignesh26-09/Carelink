import { render, screen, cleanup } from "@testing-library/react";
import { afterEach, expect, it } from "vitest";
import PatientDetailsFields from "./PatientDetailsFields";
afterEach(cleanup);
it("renders labelled patient health fields with existing values", () => {
  render(<PatientDetailsFields bloodGroup="O+" emergencyContact="123456789" />);
  expect(screen.getByLabelText("Blood group")).toHaveValue("O+");
  expect(screen.getByLabelText("Emergency contact")).toHaveValue("123456789");
});
