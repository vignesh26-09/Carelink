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
  Badge,
  StatusPill,
  Card,
  Avatar,
  Skeleton,
  Banner,
  Toast,
  EmptyState,
  ErrorState,
  StatCard,
  Dialog,
  Drawer,
  ConfirmDialog,
  DropdownMenu,
  Tooltip,
  Tabs,
  Stepper,
  Timeline,
  Breadcrumbs,
  Pagination,
  DataTable,
} from "./Surfaces";
import { Button } from "./Controls";
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});
it("renders semantic feedback, statuses, metrics and landmarks", () => {
  const retry = vi.fn();
  render(
    <>
      <Card>
        <Badge>Neutral</Badge>
        <StatusPill status="PENDING" />
        <Avatar name="Alex Patient" />
        <Skeleton label="Loading records" />
        <Banner tone="danger">Failure</Banner>
        <EmptyState title="No records" />
        <ErrorState message="Try again later" retry={retry} />
        <StatCard label="Visits" value="12" />
      </Card>
      <Stepper steps={["Account", "Review"]} current={1} />
      <Timeline
        items={[{ title: "Confirmed", time: "2027-01-01T12:00:00Z" }]}
      />
      <Breadcrumbs
        items={[{ label: "Home", href: "/" }, { label: "Profile" }]}
      />
    </>,
  );
  expect(screen.getByText("pending")).toBeVisible();
  expect(screen.getByText("AP")).toBeInTheDocument();
  expect(screen.getByRole("status", { name: "Loading records" })).toBeVisible();
  expect(screen.getByText("No records")).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: "Try again" }));
  expect(retry).toHaveBeenCalledOnce();
  expect(screen.getByText("12")).toBeVisible();
  expect(screen.getByText("Review")).toHaveAttribute("aria-current", "step");
  expect(screen.getByText("Confirmed")).toBeVisible();
  expect(screen.getByRole("navigation", { name: "Breadcrumbs" })).toBeVisible();
});
it("success toasts last eight seconds and error toasts stay until dismissed", () => {
  vi.useFakeTimers();
  const dismiss = vi.fn();
  const view = render(<Toast message="Saved" onDismiss={dismiss} />);
  act(() => vi.advanceTimersByTime(7999));
  expect(dismiss).not.toHaveBeenCalled();
  act(() => vi.advanceTimersByTime(1));
  expect(dismiss).toHaveBeenCalledOnce();
  view.rerender(<Toast message="Error" tone="danger" onDismiss={dismiss} />);
  act(() => vi.advanceTimersByTime(10000));
  expect(dismiss).toHaveBeenCalledOnce();
  fireEvent.click(screen.getByRole("button", { name: "Dismiss notification" }));
  expect(dismiss).toHaveBeenCalledTimes(2);
});
it("tabs respond to keyboard navigation and data tables sort and filter", () => {
  render(
    <>
      <Tabs
        label="Visits"
        items={[
          { id: "a", label: "Upcoming", content: "Future visits" },
          { id: "b", label: "Past", content: "Past visits" },
        ]}
      />
      <DataTable
        caption="Doctors"
        rows={[
          { id: "b", name: "B" },
          { id: "a", name: "A" },
        ]}
        columns={[{ key: "name", label: "Name", value: (item) => item.name }]}
        rowKey={(item) => item.id}
        pageSize={1}
      />
    </>,
  );
  fireEvent.keyDown(screen.getByRole("tab", { name: "Upcoming" }), {
    key: "ArrowRight",
  });
  expect(screen.getByRole("tab", { name: "Past" })).toHaveAttribute(
    "aria-selected",
    "true",
  );
  expect(screen.getByText("Past visits")).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: /Name/ }));
  expect(screen.getByRole("cell", { name: "A" })).toBeVisible();
  fireEvent.change(screen.getByRole("searchbox"), { target: { value: "B" } });
  expect(screen.getByRole("cell", { name: "B" })).toBeVisible();
  expect(screen.getByRole("button", { name: "Next" })).toBeDisabled();
});
it("dialog, drawer and confirmation are keyboard-dismissable and actionable", async () => {
  const confirm = vi.fn();
  render(
    <>
      <Dialog title="Review" trigger={<Button>Open review</Button>}>
        <p>Review details</p>
      </Dialog>
      <Drawer title="Inbox" trigger={<Button>Open inbox</Button>}>
        <p>Messages</p>
      </Drawer>
      <ConfirmDialog
        title="Cancel visit"
        description="Confirm cancellation"
        trigger={<Button>Cancel visit</Button>}
        onConfirm={confirm}
      />
    </>,
  );
  fireEvent.click(screen.getByRole("button", { name: "Open review" }));
  expect(screen.getByRole("dialog", { name: "Review" })).toBeVisible();
  fireEvent.keyDown(document, { key: "Escape" });
  await waitFor(() =>
    expect(screen.queryByRole("dialog")).not.toBeInTheDocument(),
  );
  fireEvent.click(screen.getByRole("button", { name: "Open inbox" }));
  expect(screen.getByRole("dialog", { name: "Inbox" })).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: "Close" }));
  fireEvent.click(screen.getByRole("button", { name: "Cancel visit" }));
  fireEvent.click(screen.getByRole("button", { name: "Confirm" }));
  await waitFor(() => expect(confirm).toHaveBeenCalledOnce());
});
it("menu and tooltip triggers expose labels, and pagination invokes change", () => {
  const change = vi.fn();
  render(
    <>
      <DropdownMenu
        trigger={<Button>Profile menu</Button>}
        items={[{ label: "Profile", onSelect: () => {} }]}
      />
      <Tooltip label="Help">
        <Button>Help</Button>
      </Tooltip>
      <Pagination page={1} pages={2} onChange={change} />
    </>,
  );
  expect(screen.getByRole("button", { name: "Profile menu" })).toHaveAttribute(
    "aria-haspopup",
    "menu",
  );
  expect(screen.getByRole("button", { name: "Help" })).toBeVisible();
  fireEvent.click(screen.getByRole("button", { name: "Next" }));
  expect(change).toHaveBeenCalledWith(2);
});
