import { useTranslation } from "react-i18next";
import type { Refresh } from "../../lib/types";
import { Toast, ErrorState, type Tone } from "./Surfaces";

export function NotificationToast({
  message,
  dismiss,
  tone = "success",
}: {
  message: string;
  dismiss: () => void;
  tone?: Tone;
}) {
  return <Toast message={message} onDismiss={dismiss} tone={tone} />;
}

export function ErrorMessage({
  message,
  retry,
}: {
  message: string;
  retry?: Refresh;
}) {
  return message ? <ErrorState message={message} retry={retry} /> : null;
}

export function FormErrorSummary({
  errors,
}: {
  errors: { fieldId: string; message: string }[];
}) {
  const { t } = useTranslation();
  if (!errors.length) return null;
  return (
    <div
      className="ui-banner ui-tone-danger form-error-summary"
      role="alert"
      tabIndex={-1}
    >
      <div>
        <p>
          <strong>{t("ui.errorSummary", { count: errors.length })}</strong>
        </p>
        <ul>
          {errors.map(({ fieldId, message }) => (
            <li key={fieldId}>
              <a href={`#${fieldId}`}>{message}</a>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}
