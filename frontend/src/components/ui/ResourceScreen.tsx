import { useState, type ReactNode, type FormEvent } from "react";
import type { Api } from "../../lib/api";
import { useCareQuery } from "../../lib/query";
import { errorMessage, type Page, type Refresh } from "../../lib/types";
import { Button, Input, Select, Textarea } from "./Controls";
import {
  Banner,
  Card,
  EmptyState,
  ErrorState,
  Pagination,
  Skeleton,
  ConfirmDialog,
} from "./Surfaces";
export function useResourcePage<T>(
  api: Api,
  path: string,
  key: readonly unknown[],
  params: Record<string, string> = {},
  enabled = true,
  size = 12,
) {
  const [page, setPage] = useState(1);
  const query = new URLSearchParams({
    ...params,
    page: String(page - 1),
    size: String(size),
  });
  const result = useCareQuery(
    [...key, query.toString()],
    (signal) => api<Page<T>>(`${path}?${query}`, { signal }),
    enabled,
  );
  return {
    ...result,
    items: result.data?.content ?? [],
    page,
    setPage,
    pages: result.data?.totalPages ?? 0,
  };
}
export function useAction(api: Api, refresh?: Refresh) {
  const [busy, setBusy] = useState(false),
    [error, setError] = useState(""),
    [notice, setNotice] = useState("");
  async function run<T = unknown>(
    path: string,
    method: string,
    body?: unknown,
  ): Promise<T> {
    setBusy(true);
    setError("");
    setNotice("");
    try {
      const result = await api<T>(path, {
        method,
        ...(body === undefined ? {} : { body: JSON.stringify(body) }),
      });
      await refresh?.();
      setNotice("Changes saved.");
      return result;
    } catch (failure) {
      setError(errorMessage(failure));
      throw failure;
    } finally {
      setBusy(false);
    }
  }
  return { busy, error, notice, run };
}
export function ActionFeedback({
  error,
  notice,
}: {
  error?: string;
  notice?: string;
}) {
  return (
    <>
      {error && <ErrorState message={error} />}
      {notice && !error && <Banner tone="success">{notice}</Banner>}
    </>
  );
}
export function ResourcePage<T>({
  query,
  empty = "No records yet.",
  children,
}: {
  query: ReturnType<typeof useResourcePage<T>>;
  empty?: string;
  children: (items: T[]) => ReactNode;
}) {
  return (
    <>
      {query.error && (
        <ErrorState message={query.error} retry={query.refresh} />
      )}
      {query.isLoading ? (
        <Skeleton label="Loading records" />
      ) : query.items.length ? (
        children(query.items)
      ) : (
        !query.error && <EmptyState title={empty} />
      )}
      {query.pages > 1 && (
        <Pagination
          page={query.page}
          pages={query.pages}
          onChange={query.setPage}
        />
      )}
    </>
  );
}
export function ScreenState({
  loading,
  error,
  retry,
  children,
}: {
  loading: boolean;
  error: string;
  retry: Refresh;
  children: ReactNode;
}) {
  return (
    <>
      {error && <ErrorState message={error} retry={retry} />}
      {loading ? <Skeleton label="Loading records" /> : children}
    </>
  );
}
export function ScreenHeading({
  title,
  description,
  action,
}: {
  title: string;
  description?: string;
  action?: ReactNode;
}) {
  return (
    <header className="section-head screen-heading">
      <div>
        <h1>{title}</h1>
        {description && <p className="muted">{description}</p>}
      </div>
      {action}
    </header>
  );
}
export function saveBlob(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = name;
  link.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
export async function download(api: Api, path: string, name: string) {
  saveBlob(await api(path, { asBlob: true }), name);
}
export function data(event: FormEvent<HTMLFormElement>) {
  event.preventDefault();
  return Object.fromEntries(new FormData(event.currentTarget));
}
export type FieldSpec = {
  name: string;
  label: string;
  type?:
    | "text"
    | "email"
    | "password"
    | "number"
    | "date"
    | "time"
    | "datetime-local"
    | "tel"
    | "textarea"
    | "select";
  required?: boolean;
  maxLength?: number;
  min?: string | number;
  max?: string | number;
  step?: string;
  options?: { value: string; label: string }[];
  nullable?: boolean;
};
export function RecordForm({
  fields,
  initial = {},
  onSubmit,
  busy = false,
  submitLabel = "Save",
  onCancel,
}: {
  fields: FieldSpec[];
  initial?: Record<string, unknown>;
  onSubmit: (values: Record<string, unknown>) => Promise<unknown>;
  busy?: boolean;
  submitLabel?: string;
  onCancel?: () => void;
}) {
  async function submit(event: FormEvent<HTMLFormElement>) {
    const values = data(event);
    const mapped = Object.fromEntries(
      fields.map((field) => {
        const value = String(values[field.name] ?? "");
        return [
          field.name,
          field.type === "number"
            ? value === "" && field.nullable
              ? null
              : Number(value)
            : field.nullable && !value
              ? null
              : value,
        ];
      }),
    );
    try {
      await onSubmit(mapped);
    } catch {
      /* The owning screen displays the API error. */
    }
  }
  return (
    <form className="resource-form" onSubmit={submit}>
      {fields.map((field) => {
        const value = String(initial[field.name] ?? "");
        const props = {
          label: field.label,
          name: field.name,
          required: field.required,
          defaultValue: value,
        };
        return field.type === "select" ? (
          <Select key={field.name} {...props}>
            {!field.required && <option value="">Select</option>}
            {field.options?.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        ) : field.type === "textarea" ? (
          <Textarea key={field.name} {...props} maxLength={field.maxLength} />
        ) : (
          <Input
            key={field.name}
            {...props}
            type={field.type ?? "text"}
            maxLength={field.maxLength}
            min={field.min}
            max={field.max}
            step={field.step}
            autoComplete={
              field.type === "password" ? "new-password" : undefined
            }
          />
        );
      })}
      <div className="ui-actions">
        <Button type="submit" loading={busy}>
          {submitLabel}
        </Button>
        {onCancel && (
          <Button variant="secondary" onClick={onCancel}>
            Cancel
          </Button>
        )}
      </div>
    </form>
  );
}
export function CrudRecords<T extends { id?: string }>({
  api,
  path,
  queryKey,
  title,
  fields,
  summary,
  empty,
  initialFor,
}: {
  api: Api;
  path: string;
  queryKey: string;
  title: string;
  fields: FieldSpec[];
  summary: (row: T) => ReactNode;
  empty?: string;
  initialFor?: (row: T) => Record<string, unknown>;
}) {
  const query = useResourcePage<T>(api, path, [queryKey]);
  const action = useAction(api, query.refresh);
  const [editor, setEditor] = useState<T | "new" | null>(null);
  return (
    <Card>
      <div className="section-head">
        <h2>{title}</h2>
        <Button variant="secondary" onClick={() => setEditor("new")}>
          Add
        </Button>
      </div>
      <ActionFeedback {...action} />
      {editor && (
        <RecordForm
          key={editor === "new" ? "new" : editor.id}
          fields={fields}
          initial={
            editor === "new"
              ? {}
              : (initialFor?.(editor) ??
                Object.fromEntries(Object.entries(editor)))
          }
          busy={action.busy}
          onCancel={() => setEditor(null)}
          onSubmit={async (values) => {
            await action.run(
              editor === "new" ? path : `${path}/${editor.id}`,
              editor === "new" ? "POST" : "PUT",
              values,
            );
            setEditor(null);
          }}
        />
      )}
      <ResourcePage query={query} empty={empty}>
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <article className="resource-row" key={row.id}>
                <div>{summary(row)}</div>
                <div className="actions">
                  <Button variant="ghost" onClick={() => setEditor(row)}>
                    Edit
                  </Button>
                  <ConfirmDialog
                    title="Remove record?"
                    description="This record will be removed from your account."
                    danger
                    trigger={<Button variant="danger">Remove</Button>}
                    onConfirm={() => action.run(`${path}/${row.id}`, "DELETE")}
                  />
                </div>
              </article>
            ))}
          </div>
        )}
      </ResourcePage>
    </Card>
  );
}
