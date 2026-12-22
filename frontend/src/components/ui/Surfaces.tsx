import {
  useEffect,
  useId,
  useState,
  type ReactNode,
  type ComponentPropsWithRef,
} from "react";
import * as DialogPrimitive from "@radix-ui/react-dialog";
import * as MenuPrimitive from "@radix-ui/react-dropdown-menu";
import * as TooltipPrimitive from "@radix-ui/react-tooltip";
import { useTranslation } from "react-i18next";
import { formatDateTime } from "../../lib/format";
import { Button, IconButton, Input } from "./Controls";
export type Tone = "neutral" | "success" | "warning" | "danger" | "info";
const icons: Record<Tone, string> = {
  neutral: "\u2022",
  success: "\u2713",
  warning: "!",
  danger: "\u00d7",
  info: "i",
};
export function Badge({
  children,
  tone = "neutral",
}: {
  children: ReactNode;
  tone?: Tone;
}) {
  return (
    <span className={`ui-badge ui-tone-${tone}`}>
      <span aria-hidden="true">{icons[tone]}</span>
      {children}
    </span>
  );
}
const states: Record<string, Tone> = {
  PENDING: "warning",
  REQUESTED: "warning",
  OPEN: "success",
  HELD: "warning",
  BOOKED: "info",
  CONFIRMED: "info",
  CHECKED_IN: "info",
  IN_PROGRESS: "info",
  COMPLETED: "success",
  APPROVED: "success",
  VERIFIED: "success",
  PAID: "success",
  DEMO_PAID: "success",
  ACCEPTED: "info",
  ISSUED: "warning",
  CANCELLED: "danger",
  REJECTED: "danger",
  SUSPENDED: "danger",
  NO_SHOW: "danger",
  EXPIRED: "danger",
  VOID: "danger",
  REFUNDED: "info",
  RESCHEDULED: "info",
  WITHDRAWN: "neutral",
  DRAFT: "neutral",
};
export function StatusPill({
  status,
  children,
}: {
  status: string;
  children?: ReactNode;
}) {
  return (
    <Badge tone={states[status] ?? "neutral"}>
      {children ?? status.replaceAll("_", " ").toLowerCase()}
    </Badge>
  );
}
export function Card({
  className = "",
  ...props
}: ComponentPropsWithRef<"section">) {
  return <section {...props} className={`ui-card ${className}`} />;
}
export function Avatar({ name, src }: { name: string; src?: string }) {
  const letters = name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((word) => word[0]?.toUpperCase())
    .join("");
  return (
    <span aria-hidden="true" className="ui-avatar">
      {src ? <img src={src} alt="" width={48} height={48} /> : letters || "?"}
    </span>
  );
}
export function Skeleton({
  label,
  lines = 3,
}: {
  label: string;
  lines?: number;
}) {
  return (
    <div className="ui-skeleton" role="status" aria-label={label}>
      {Array.from({ length: lines }, (_, i) => (
        <span key={i} aria-hidden="true" />
      ))}
    </div>
  );
}
export function Banner({
  children,
  tone = "info",
}: {
  children: ReactNode;
  tone?: Tone;
}) {
  return (
    <div
      className={`ui-banner ui-tone-${tone}`}
      role={tone === "danger" ? "alert" : "status"}
    >
      <span aria-hidden="true">{icons[tone]}</span>
      <div>{children}</div>
    </div>
  );
}
export function Toast({
  message,
  tone = "success",
  onDismiss,
}: {
  message: string;
  tone?: Tone;
  onDismiss: () => void;
}) {
  const { t } = useTranslation();
  useEffect(() => {
    if (!message || tone === "danger") return;
    const timeout = setTimeout(onDismiss, 8000);
    return () => clearTimeout(timeout);
  }, [message, tone, onDismiss]);
  return message ? (
    <div className={`ui-toast ui-tone-${tone}`}>
      <span aria-hidden="true">{icons[tone]}</span>
      <p role={tone === "danger" ? "alert" : "status"}>{message}</p>
      <IconButton label={t("ui.dismiss")} onClick={onDismiss}>
        {"\u00d7"}
      </IconButton>
    </div>
  ) : null;
}
export function EmptyState({
  title,
  detail,
  action,
}: {
  title: string;
  detail?: string;
  action?: ReactNode;
}) {
  return (
    <div className="ui-empty">
      <h3>{title}</h3>
      {detail && <p>{detail}</p>}
      {action}
    </div>
  );
}
export function ErrorState({
  message,
  retry,
}: {
  message: string;
  retry?: () => void | Promise<unknown>;
}) {
  const { t } = useTranslation();
  return (
    <Banner tone="danger">
      <p>{message}</p>
      {retry && (
        <Button variant="secondary" onClick={() => void retry()}>
          {t("ui.retry")}
        </Button>
      )}
    </Banner>
  );
}
export function StatCard({
  label,
  value,
  detail,
  tone = "neutral",
}: {
  label: string;
  value: ReactNode;
  detail?: string;
  tone?: Tone;
}) {
  return (
    <Card className={`ui-stat ui-tone-${tone}`}>
      <p>{label}</p>
      <strong>{value ?? "\u2026"}</strong>
      {detail && <small>{detail}</small>}
    </Card>
  );
}
export function Dialog({
  open,
  onOpenChange,
  title,
  description,
  children,
  trigger,
  drawer = false,
}: {
  open?: boolean;
  onOpenChange?: (open: boolean) => void;
  title: string;
  description?: string;
  children: ReactNode;
  trigger?: ReactNode;
  drawer?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <DialogPrimitive.Root open={open} onOpenChange={onOpenChange}>
      {trigger && (
        <DialogPrimitive.Trigger asChild>{trigger}</DialogPrimitive.Trigger>
      )}
      <DialogPrimitive.Portal>
        <DialogPrimitive.Overlay className="ui-overlay" />
        <DialogPrimitive.Content
          className={`ui-dialog ${drawer ? "ui-drawer" : ""}`}
          {...(!description ? { "aria-describedby": undefined } : {})}
        >
          <div className="ui-dialog-heading">
            <DialogPrimitive.Title>{title}</DialogPrimitive.Title>
            <DialogPrimitive.Close asChild>
              <IconButton label={t("ui.close")}>{"\u00d7"}</IconButton>
            </DialogPrimitive.Close>
          </div>
          {description && (
            <DialogPrimitive.Description>
              {description}
            </DialogPrimitive.Description>
          )}
          {children}
        </DialogPrimitive.Content>
      </DialogPrimitive.Portal>
    </DialogPrimitive.Root>
  );
}
export function Drawer(props: Omit<Parameters<typeof Dialog>[0], "drawer">) {
  return <Dialog {...props} drawer />;
}
export function ConfirmDialog({
  title,
  description,
  trigger,
  onConfirm,
  danger = false,
}: {
  title: string;
  description: string;
  trigger: ReactNode;
  onConfirm: () => void | Promise<unknown>;
  danger?: boolean;
}) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false),
    [loading, setLoading] = useState(false),
    [error, setError] = useState("");
  async function confirm() {
    setLoading(true);
    setError("");
    try {
      await onConfirm();
      setOpen(false);
    } catch (err) {
      setError(err instanceof Error ? err.message : t("ui.actionFailed"));
    } finally {
      setLoading(false);
    }
  }
  return (
    <Dialog
      open={open}
      onOpenChange={setOpen}
      title={title}
      description={description}
      trigger={trigger}
    >
      {error && <ErrorState message={error} />}
      <div className="ui-actions">
        <Button
          variant="secondary"
          onClick={() => setOpen(false)}
          disabled={loading}
        >
          {t("ui.cancel")}
        </Button>
        <Button
          variant={danger ? "danger" : "primary"}
          loading={loading}
          onClick={confirm}
        >
          {t("ui.confirm")}
        </Button>
      </div>
    </Dialog>
  );
}
export function DropdownMenu({
  trigger,
  items,
}: {
  trigger: ReactNode;
  items: { label: string; onSelect: () => void; disabled?: boolean }[];
}) {
  return (
    <MenuPrimitive.Root modal={false}>
      <MenuPrimitive.Trigger asChild>{trigger}</MenuPrimitive.Trigger>
      <MenuPrimitive.Portal>
        <MenuPrimitive.Content align="end" sideOffset={8} className="ui-menu">
          {items.map((item) => (
            <MenuPrimitive.Item
              key={item.label}
              disabled={item.disabled}
              onSelect={item.onSelect}
              className="ui-menu-item"
            >
              {item.label}
            </MenuPrimitive.Item>
          ))}
        </MenuPrimitive.Content>
      </MenuPrimitive.Portal>
    </MenuPrimitive.Root>
  );
}
export function Tooltip({
  label,
  children,
}: {
  label: string;
  children: ReactNode;
}) {
  return (
    <TooltipPrimitive.Provider delayDuration={350}>
      <TooltipPrimitive.Root>
        <TooltipPrimitive.Trigger asChild>{children}</TooltipPrimitive.Trigger>
        <TooltipPrimitive.Portal>
          <TooltipPrimitive.Content className="ui-tooltip" sideOffset={6}>
            {label}
          </TooltipPrimitive.Content>
        </TooltipPrimitive.Portal>
      </TooltipPrimitive.Root>
    </TooltipPrimitive.Provider>
  );
}
export function Tabs({
  items,
  label,
}: {
  items: { id: string; label: string; content: ReactNode }[];
  label: string;
}) {
  const prefix = useId();
  const [active, setActive] = useState(items[0]?.id);
  return (
    <div>
      <div
        role="tablist"
        aria-label={label}
        className="ui-tabs"
        tabIndex={-1}
        onKeyDown={(e) => {
          const index = items.findIndex((item) => item.id === active);
          const next =
            e.key === "ArrowRight"
              ? (index + 1) % items.length
              : e.key === "ArrowLeft"
                ? (index + items.length - 1) % items.length
                : e.key === "Home"
                  ? 0
                  : e.key === "End"
                    ? items.length - 1
                    : null;
          if (next !== null) {
            e.preventDefault();
            const id = items[next].id;
            setActive(id);
            document.getElementById(`${prefix}-${id}-tab`)?.focus();
          }
        }}
      >
        {items.map((item) => (
          <button
            type="button"
            key={item.id}
            id={`${prefix}-${item.id}-tab`}
            role="tab"
            aria-selected={active === item.id}
            aria-controls={`${prefix}-${item.id}-panel`}
            tabIndex={active === item.id ? 0 : -1}
            onClick={() => setActive(item.id)}
          >
            {item.label}
          </button>
        ))}
      </div>
      {items.map((item) => (
        <div
          role="tabpanel"
          key={item.id}
          id={`${prefix}-${item.id}-panel`}
          aria-labelledby={`${prefix}-${item.id}-tab`}
          hidden={active !== item.id}
          tabIndex={0}
        >
          {item.content}
        </div>
      ))}
    </div>
  );
}
export function Stepper({
  steps,
  current,
}: {
  steps: string[];
  current: number;
}) {
  return (
    <ol className="ui-stepper">
      {steps.map((step, index) => (
        <li key={step} aria-current={current === index ? "step" : undefined}>
          <span aria-hidden="true">
            {index < current ? "\u2713" : index + 1}
          </span>
          {step}
        </li>
      ))}
    </ol>
  );
}
export function Timeline({
  items,
}: {
  items: { title: string; time: string; detail?: string }[];
}) {
  return (
    <ol className="ui-timeline">
      {items.map((item, index) => (
        <li key={`${item.time}-${index}`}>
          <strong>{item.title}</strong>
          <time dateTime={item.time}>{formatDateTime(item.time)}</time>
          {item.detail && <p>{item.detail}</p>}
        </li>
      ))}
    </ol>
  );
}
export function Breadcrumbs({
  items,
}: {
  items: { label: string; href?: string }[];
}) {
  const { t } = useTranslation();
  return (
    <nav aria-label={t("ui.breadcrumbs")}>
      <ol className="ui-breadcrumbs">
        {items.map((item, index) => (
          <li key={item.label}>
            {index > 0 && <span aria-hidden="true">/</span>}
            {item.href ? (
              <a href={item.href}>{item.label}</a>
            ) : (
              <span aria-current="page">{item.label}</span>
            )}
          </li>
        ))}
      </ol>
    </nav>
  );
}
export function Pagination({
  page,
  pages,
  onChange,
}: {
  page: number;
  pages: number;
  onChange: (page: number) => void;
}) {
  const { t } = useTranslation();
  return (
    <nav aria-label={t("ui.pagination")} className="ui-pagination">
      <Button
        variant="secondary"
        disabled={page <= 1}
        onClick={() => onChange(page - 1)}
      >
        {t("ui.previous")}
      </Button>
      <span role="status">
        {t("ui.page", { page, pages: Math.max(1, pages) })}
      </span>
      <Button
        variant="secondary"
        disabled={page >= pages}
        onClick={() => onChange(page + 1)}
      >
        {t("ui.next")}
      </Button>
    </nav>
  );
}
export type Column<T> = {
  key: string;
  label: string;
  value: (item: T) => string | number;
  render?: (item: T) => ReactNode;
};
export function DataTable<T>({
  caption,
  rows,
  columns,
  rowKey,
  pageSize = 10,
}: {
  caption: string;
  rows: T[];
  columns: Column<T>[];
  rowKey: (item: T) => string;
  pageSize?: number;
}) {
  const { t } = useTranslation();
  const [filter, setFilter] = useState(""),
    [sort, setSort] = useState<{ key: string; ascending: boolean } | null>(
      null,
    ),
    [page, setPage] = useState(1);
  const filtered = rows.filter((item) =>
    columns.some((column) =>
      String(column.value(item)).toLowerCase().includes(filter.toLowerCase()),
    ),
  );
  const column = columns.find((column) => column.key === sort?.key);
  if (column && sort)
    filtered.sort(
      (a, b) =>
        String(column.value(a)).localeCompare(
          String(column.value(b)),
          undefined,
          { numeric: true },
        ) * (sort.ascending ? 1 : -1),
    );
  const pages = Math.max(1, Math.ceil(filtered.length / pageSize)),
    current = Math.min(page, pages);
  const visible = filtered.slice((current - 1) * pageSize, current * pageSize);
  return (
    <div className="ui-data-table">
      <Input
        label={t("ui.filter")}
        type="search"
        value={filter}
        onChange={(event) => {
          setFilter(event.target.value);
          setPage(1);
        }}
      />
      <div className="ui-table-wrap">
        <table>
          <caption>{caption}</caption>
          <thead>
            <tr>
              {columns.map((column) => (
                <th
                  key={column.key}
                  scope="col"
                  aria-sort={
                    sort?.key === column.key
                      ? sort.ascending
                        ? "ascending"
                        : "descending"
                      : "none"
                  }
                >
                  <button
                    type="button"
                    onClick={() =>
                      setSort({
                        key: column.key,
                        ascending:
                          sort?.key === column.key ? !sort.ascending : true,
                      })
                    }
                  >
                    {column.label}{" "}
                    <span aria-hidden="true">
                      {sort?.key === column.key
                        ? sort.ascending
                          ? "\u2191"
                          : "\u2193"
                        : "\u2195"}
                    </span>
                  </button>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {visible.map((item) => (
              <tr key={rowKey(item)}>
                {columns.map((column) => (
                  <td key={column.key} data-label={column.label}>
                    {column.render?.(item) ?? column.value(item)}
                  </td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      {!visible.length && <EmptyState title={t("ui.noResults")} />}
      <Pagination page={current} pages={pages} onChange={setPage} />
    </div>
  );
}
