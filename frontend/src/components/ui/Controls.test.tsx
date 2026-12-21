import {
  render,
  screen,
  cleanup,
  fireEvent,
  act,
  waitFor,
} from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import "../../i18n";
import {
  Button,
  IconButton,
  Input,
  PasswordInput,
  OtpInput,
  Select,
  Combobox,
  Textarea,
  Checkbox,
  Radio,
  Switch,
  DatePicker,
  SlotPicker,
  FileUpload,
} from "./Controls";
afterEach(cleanup);
it("labels controls, links validation errors and preserves OTP leading zeroes", () => {
  render(
    <>
      <Input label="Email" error="Required" />
      <PasswordInput label="Password" defaultValue="secret" />
      <OtpInput label="Code" defaultValue="012345" />
      <Select label="Specialty">
        <option>Medicine</option>
      </Select>
      <Combobox label="Drug" options={["Sample"]} />
      <Textarea label="Note" />
      <Checkbox label="Consent" />
      <Radio label="In person" />
      <Switch label="Reminders" />
      <DatePicker label="Date" />
    </>,
  );
  expect(screen.getByLabelText("Email")).toHaveAccessibleDescription(
    "Required",
  );
  expect(screen.getByLabelText("Email")).toHaveAttribute(
    "aria-invalid",
    "true",
  );
  const password = screen.getByLabelText("Password");
  expect(password).toHaveAttribute("type", "password");
  fireEvent.click(screen.getByRole("button", { name: "Show password" }));
  expect(password).toHaveAttribute("type", "text");
  expect(screen.getByLabelText("Code")).toHaveValue("012345");
  expect(screen.getByLabelText("Specialty")).toHaveValue("Medicine");
  expect(screen.getByLabelText("Drug")).toHaveAttribute("list");
  expect(screen.getByLabelText("Note")).toBeVisible();
  expect(screen.getByLabelText("Date")).toHaveAttribute("type", "date");
  fireEvent.click(screen.getByRole("checkbox", { name: "Consent" }));
  expect(screen.getByRole("checkbox", { name: "Consent" })).toBeChecked();
  fireEvent.click(screen.getByRole("radio", { name: "In person" }));
  expect(screen.getByRole("radio", { name: "In person" })).toBeChecked();
  fireEvent.click(screen.getByRole("switch", { name: "Reminders" }));
  expect(screen.getByRole("switch", { name: "Reminders" })).toBeChecked();
});
it("loading buttons prevent duplicate actions and icon buttons expose a name", () => {
  const click = vi.fn();
  render(
    <>
      <Button loading onClick={click}>
        Save
      </Button>
      <IconButton label="Close" onClick={click}>
        x
      </IconButton>
    </>,
  );
  expect(screen.getByRole("button", { name: "Save" })).toBeDisabled();
  fireEvent.click(screen.getByRole("button", { name: "Save" }));
  expect(click).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole("button", { name: "Close" }));
  expect(click).toHaveBeenCalledOnce();
});
it("slot picker selects a time through a radio group", () => {
  const change = vi.fn();
  render(
    <SlotPicker
      slots={[{ id: "slot", startsAt: "2027-01-10T12:30:00Z" }]}
      value=""
      onChange={change}
    />,
  );
  expect(screen.getByRole("group", { name: "Appointment time" })).toBeVisible();
  fireEvent.click(screen.getByRole("radio"));
  expect(change).toHaveBeenCalledWith("slot");
});
it("rejects oversized files and reports successful uploads", async () => {
  const upload = vi.fn(async (_file: File, progress: (p: number) => void) =>
    progress(100),
  );
  render(
    <FileUpload
      label="Certificate"
      accept=".pdf"
      maxBytes={5}
      onUpload={upload}
    />,
  );
  const input = screen.getByLabelText("Certificate");
  fireEvent.change(input, {
    target: { files: [new File(["oversized"], "file.pdf")] },
  });
  expect(screen.getByRole("alert")).toBeVisible();
  expect(screen.getByRole("button", { name: "Upload" })).toBeDisabled();
  fireEvent.change(input, {
    target: { files: [new File(["pdf"], "file.pdf")] },
  });
  await act(async () => {
    fireEvent.click(screen.getByRole("button", { name: "Upload" }));
  });
  await waitFor(() =>
    expect(screen.getByRole("status")).toHaveTextContent("Upload complete"),
  );
  expect(upload).toHaveBeenCalledOnce();
});
