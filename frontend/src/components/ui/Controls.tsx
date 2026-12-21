import {
  useId,
  useState,
  type ComponentPropsWithRef,
  type ReactNode,
} from "react";
import { useTranslation } from "react-i18next";

type ButtonProps = ComponentPropsWithRef<"button"> & {
  variant?: "primary" | "secondary" | "ghost" | "danger";
  size?: "sm" | "md" | "lg";
  loading?: boolean;
};
export function Button({
  variant = "primary",
  size = "md",
  loading = false,
  children,
  className = "",
  disabled,
  type = "button",
  ...props
}: ButtonProps) {
  return (
    <button
      {...props}
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={`ui-button ui-button-${variant} ui-button-${size} ${className}`}
    >
      {loading && <span className="ui-spinner" aria-hidden="true" />}
      {children}
    </button>
  );
}
export function IconButton({
  label,
  children,
  ...props
}: ButtonProps & { label: string }) {
  return (
    <Button
      {...props}
      variant="ghost"
      className={`ui-icon-button ${props.className ?? ""}`}
      aria-label={label}
    >
      {children}
    </Button>
  );
}

type FieldProps = { label: string; error?: string; hint?: string; id?: string };
function Field({
  label,
  id,
  error,
  hint,
  children,
}: FieldProps & { id: string; children: ReactNode }) {
  return (
    <div className="ui-field">
      <div className="ui-field-label">
        <label htmlFor={id}>{label}</label>
        {error && (
          <span id={`${id}-error`} role="alert">
            {error}
          </span>
        )}
      </div>
      {children}
      {hint && (
        <small id={`${id}-hint`} className="muted">
          {hint}
        </small>
      )}
    </div>
  );
}
function description(id: string, error?: string, hint?: string) {
  return (
    [error && `${id}-error`, hint && `${id}-hint`].filter(Boolean).join(" ") ||
    undefined
  );
}
export function Input({
  label,
  error,
  hint,
  id,
  ...props
}: FieldProps & ComponentPropsWithRef<"input">) {
  const generated = useId();
  const fieldId = id ?? generated;
  return (
    <Field label={label} error={error} hint={hint} id={fieldId}>
      <input
        {...props}
        id={fieldId}
        aria-invalid={Boolean(error) || undefined}
        aria-describedby={description(fieldId, error, hint)}
      />
    </Field>
  );
}
export function PasswordInput({
  label,
  error,
  hint,
  id,
  ...props
}: FieldProps & ComponentPropsWithRef<"input">) {
  const { t } = useTranslation();
  const generated = useId(),
    fieldId = id ?? generated;
  const [visible, setVisible] = useState(false),
    [caps, setCaps] = useState(false);
  return (
    <Field
      label={label}
      id={fieldId}
      error={error}
      hint={caps ? t("ui.capsLock") : hint}
    >
      <div className="ui-password">
        <input
          {...props}
          id={fieldId}
          type={visible ? "text" : "password"}
          aria-invalid={Boolean(error) || undefined}
          aria-describedby={description(
            fieldId,
            error,
            caps ? t("ui.capsLock") : hint,
          )}
          onKeyDown={(e) => {
            setCaps(e.getModifierState("CapsLock"));
            props.onKeyDown?.(e);
          }}
          onKeyUp={(e) => {
            setCaps(e.getModifierState("CapsLock"));
            props.onKeyUp?.(e);
          }}
          onBlur={(e) => {
            setCaps(false);
            props.onBlur?.(e);
          }}
        />
        <IconButton
          label={t(visible ? "ui.hidePassword" : "ui.showPassword")}
          onClick={() => setVisible(!visible)}
          aria-controls={fieldId}
          aria-pressed={visible}
        >
          <span aria-hidden="true">{visible ? "\u25c9" : "\u25ce"}</span>
        </IconButton>
      </div>
    </Field>
  );
}
export function OtpInput(props: FieldProps & ComponentPropsWithRef<"input">) {
  return (
    <Input
      {...props}
      className={`ui-otp ${props.className ?? ""}`}
      type="text"
      inputMode="numeric"
      autoComplete="one-time-code"
      pattern="[0-9]{6}"
      maxLength={6}
    />
  );
}
export function Select({
  label,
  error,
  hint,
  id,
  children,
  ...props
}: FieldProps & ComponentPropsWithRef<"select">) {
  const generated = useId(),
    fieldId = id ?? generated;
  return (
    <Field label={label} error={error} hint={hint} id={fieldId}>
      <select
        {...props}
        id={fieldId}
        aria-invalid={Boolean(error) || undefined}
        aria-describedby={description(fieldId, error, hint)}
      >
        {children}
      </select>
    </Field>
  );
}
export function Combobox({
  options,
  ...props
}: FieldProps & ComponentPropsWithRef<"input"> & { options: string[] }) {
  const list = useId();
  return (
    <>
      <Input {...props} list={list} />
      <datalist id={list}>
        {options.map((value) => (
          <option value={value} key={value} />
        ))}
      </datalist>
    </>
  );
}
export function Textarea({
  label,
  error,
  hint,
  id,
  ...props
}: FieldProps & ComponentPropsWithRef<"textarea">) {
  const generated = useId(),
    fieldId = id ?? generated;
  return (
    <Field label={label} error={error} hint={hint} id={fieldId}>
      <textarea
        {...props}
        id={fieldId}
        aria-invalid={Boolean(error) || undefined}
        aria-describedby={description(fieldId, error, hint)}
      />
    </Field>
  );
}
function Choice({
  label,
  type,
  role,
  ...props
}: ComponentPropsWithRef<"input"> & {
  label: string;
  type: "checkbox" | "radio";
}) {
  return (
    <label className={`ui-choice ${role === "switch" ? "ui-switch" : ""}`}>
      <input {...props} type={type} role={role} />
      <span>{label}</span>
    </label>
  );
}
export function Checkbox(
  props: Omit<ComponentPropsWithRef<"input">, "type"> & { label: string },
) {
  return <Choice {...props} type="checkbox" />;
}
export function Radio(
  props: Omit<ComponentPropsWithRef<"input">, "type"> & { label: string },
) {
  return <Choice {...props} type="radio" />;
}
export function Switch(
  props: Omit<ComponentPropsWithRef<"input">, "type"> & { label: string },
) {
  return <Choice {...props} type="checkbox" role="switch" />;
}
export function DatePicker(props: FieldProps & ComponentPropsWithRef<"input">) {
  return <Input {...props} type="date" />;
}
export type SlotChoice = { id: string; startsAt: string; endsAt?: string };
export function SlotPicker({
  slots,
  value,
  onChange,
  name = "slotId",
  required = false,
}: {
  slots: SlotChoice[];
  value: string;
  onChange: (id: string) => void;
  name?: string;
  required?: boolean;
}) {
  const { t } = useTranslation();
  const dateOf = (value: string) => {
    const date = new Date(value);
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
  };
  const days = Array.from(
    new Set(slots.map((slot) => dateOf(slot.startsAt))),
  ).sort();
  const [selectedDate, setSelectedDate] = useState("");
  const day = selectedDate || days[0] || "";
  return (
    <fieldset className="ui-slot-picker">
      <legend>{t("ui.appointmentTime")}</legend>
      <DatePicker
        label={t("ui.date")}
        min={days[0]}
        max={days.at(-1)}
        value={day}
        onChange={(e) => {
          setSelectedDate(e.target.value);
          onChange("");
        }}
      />
      <div className="ui-slot-grid">
        {slots
          .filter((slot) => dateOf(slot.startsAt) === day)
          .map((slot) => (
            <label className="ui-slot" key={slot.id}>
              <input
                type="radio"
                name={name}
                value={slot.id}
                checked={slot.id === value}
                required={required}
                onChange={() => onChange(slot.id)}
              />
              <span>
                {new Date(slot.startsAt).toLocaleTimeString([], {
                  hour: "numeric",
                  minute: "2-digit",
                })}
              </span>
            </label>
          ))}
      </div>
      {!slots.some((slot) => dateOf(slot.startsAt) === day) && (
        <p role="status">{t("ui.noSlots")}</p>
      )}
    </fieldset>
  );
}
export function FileUpload({
  label,
  accept,
  onUpload,
  maxBytes = 5 * 1024 * 1024,
}: {
  label: string;
  accept: string;
  onUpload: (
    file: File,
    onProgress: (progress: number) => void,
  ) => Promise<void>;
  maxBytes?: number;
}) {
  const { t } = useTranslation();
  const [file, setFile] = useState<File | null>(null),
    [progress, setProgress] = useState<number | null>(null),
    [error, setError] = useState(""),
    [done, setDone] = useState(false);
  async function upload() {
    if (!file) return;
    setError("");
    setProgress(0);
    try {
      await onUpload(file, setProgress);
      setProgress(100);
      setDone(true);
    } catch (err) {
      setError(err instanceof Error ? err.message : t("ui.uploadFailed"));
    } finally {
      setProgress(null);
    }
  }
  return (
    <div className="ui-file">
      <Input
        label={label}
        type="file"
        accept={accept}
        disabled={progress !== null}
        onChange={(e) => {
          const selected = e.target.files?.[0] ?? null;
          setDone(false);
          setError(
            selected && (!selected.size || selected.size > maxBytes)
              ? t("ui.fileTooLarge")
              : "",
          );
          setFile(
            selected && selected.size > 0 && selected.size <= maxBytes
              ? selected
              : null,
          );
        }}
        error={error}
      />
      <Button
        disabled={!file || done}
        loading={progress !== null}
        onClick={upload}
      >
        {t("ui.upload")}
      </Button>
      {progress !== null && (
        <progress
          aria-label={t("ui.uploadProgress")}
          max={100}
          value={progress}
        />
      )}
      {done && <p role="status">{t("ui.uploadComplete")}</p>}
    </div>
  );
}
