import { useState } from "react";
import { ThemeToggle } from "./theme";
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
} from "../components/ui/Controls";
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
} from "../components/ui/Surfaces";
import { Chart } from "../components/ui/Chart";
const sample = [
  { id: "1", label: "Monday", value: 8 },
  { id: "2", label: "Tuesday", value: 12 },
  { id: "3", label: "Wednesday", value: 6 },
];
const slots = [
  { id: "a", startsAt: "2027-01-07T03:30:00Z" },
  { id: "b", startsAt: "2027-01-07T04:30:00Z" },
  { id: "c", startsAt: "2027-01-08T05:30:00Z" },
];
export default function DesignPage() {
  const [selected, setSelected] = useState(""),
    [page, setPage] = useState(1),
    [toast, setToast] = useState<"success" | "danger" | null>(null),
    [message, setMessage] = useState("");
  return (
    <main id="main-content" tabIndex={-1} className="page">
      <div className="section-head">
        <div>
          <p className="eyebrow">Development catalogue</p>
          <h1>CareLink design system</h1>
        </div>
        <ThemeToggle />
      </div>
      <Breadcrumbs
        items={[{ label: "CareLink", href: "/" }, { label: "Design system" }]}
      />
      <div className="design-grid">
        <Card>
          <h2>Buttons and fields</h2>
          <div className="actions">
            <Button>Primary</Button>
            <Button variant="secondary">Secondary</Button>
            <Button variant="ghost">Ghost</Button>
            <Button variant="danger">Danger</Button>
            <Button loading>Loading</Button>
            <Button disabled>Disabled</Button>
            <Tooltip label="Example tooltip">
              <IconButton label="Example information">i</IconButton>
            </Tooltip>
          </div>
          <Input
            label="Email address"
            type="email"
            placeholder="name@example.test"
          />
          <Input
            label="Invalid email"
            defaultValue="invalid"
            error="Enter a valid email address."
          />
          <PasswordInput label="Password" defaultValue="sample password" />
          <OtpInput label="Verification code" />
          <Textarea label="Instructions" />
          <Select label="Department">
            <option>Cardiology</option>
            <option>General medicine</option>
          </Select>
          <Combobox label="Medicine" options={["Paracetamol", "Cetirizine"]} />
        </Card>
        <Card>
          <h2>Selection and upload</h2>
          <Checkbox label="Accept terms" />
          <fieldset>
            <legend>Visit mode</legend>
            <Radio label="In person" name="mode" defaultChecked />
            <Radio label="Video" name="mode" />
          </fieldset>
          <Switch label="Email reminders" defaultChecked />
          <DatePicker label="Follow-up date" />
          <SlotPicker slots={slots} value={selected} onChange={setSelected} />
          <FileUpload
            label="Example document"
            accept=".pdf,.png"
            onUpload={async (file, progress) => {
              await file.arrayBuffer();
              progress(100);
            }}
          />
        </Card>
        <Card>
          <h2>Feedback and status</h2>
          <div className="actions">
            <Badge>Neutral</Badge>
            <StatusPill status="APPROVED" />
            <StatusPill status="PENDING" />
            <StatusPill status="CANCELLED" />
            <StatusPill status="CONFIRMED" />
          </div>
          <Banner>Informational message</Banner>
          <Banner tone="success">Changes saved.</Banner>
          <Banner tone="warning">Review required.</Banner>
          <ErrorState
            message="Unable to load account."
            retry={() => setMessage("Retry requested")}
          />
          <EmptyState
            title="No appointments"
            detail="Your visits will appear here."
          />
          <Skeleton label="Loading sample" />
          <Button onClick={() => setToast("success")}>
            Show success toast
          </Button>
          <Button variant="danger" onClick={() => setToast("danger")}>
            Show error toast
          </Button>
          {toast && (
            <Toast
              message={
                toast === "success"
                  ? "Changes saved."
                  : "Unable to save changes."
              }
              tone={toast}
              onDismiss={() => setToast(null)}
            />
          )}
        </Card>
        <Card>
          <h2>Navigation and overlays</h2>
          <Avatar name="Alex Patient" />
          <Tabs
            label="Example tabs"
            items={[
              {
                id: "upcoming",
                label: "Upcoming",
                content: <p>Upcoming visits</p>,
              },
              { id: "past", label: "Past", content: <p>Past visits</p> },
            ]}
          />
          <Dialog
            title="Review appointment"
            description="Example consultation details."
            trigger={<Button>Open dialog</Button>}
          >
            <p>Appointment overview</p>
          </Dialog>
          <Drawer
            title="Notifications"
            description="Example messages."
            trigger={<Button variant="secondary">Open drawer</Button>}
          >
            <p>No unread notifications.</p>
          </Drawer>
          <DropdownMenu
            trigger={<Button variant="secondary">Profile menu</Button>}
            items={[
              {
                label: "View profile",
                onSelect: () => setMessage("Profile selected"),
              },
              {
                label: "Account security",
                onSelect: () => setMessage("Security selected"),
              },
            ]}
          />
          <ConfirmDialog
            title="Cancel appointment?"
            description="Example confirmation for a destructive action."
            trigger={<Button variant="danger">Cancel appointment</Button>}
            onConfirm={() => setMessage("Cancellation confirmed")}
          />
          <Stepper steps={["Account", "Details", "Review"]} current={1} />
          <Timeline
            items={[
              { title: "Appointment confirmed", time: "2027-01-07T03:30:00Z" },
              { title: "Care plan recorded", time: "2027-01-07T04:30:00Z" },
            ]}
          />
          <Pagination page={page} pages={4} onChange={setPage} />
          <p role="status">{message}</p>
        </Card>
        <Card>
          <h2>Data and metrics</h2>
          <StatCard
            label="Consultations"
            value="1,284"
            detail="Example data"
            tone="success"
          />
          <DataTable
            caption="Example appointment totals"
            rows={sample}
            columns={[
              { key: "day", label: "Day", value: (item) => item.label },
              { key: "count", label: "Visits", value: (item) => item.value },
            ]}
            rowKey={(item) => item.id}
            pageSize={2}
          />
          <Chart title="Example visits by day" points={sample} />
        </Card>
      </div>
    </main>
  );
}
