import type { Refresh } from "../../lib/types";
export function NotificationToast({
  message,
  dismiss,
}: {
  message: string;
  dismiss: () => void;
}) {
  return message ? (
    <div className="notification-toast">
      <span className="notification-toast-mark" aria-hidden="true">
        ✦
      </span>
      <p role="status">{message}</p>
      <button type="button" aria-label="Dismiss notification" onClick={dismiss}>
        ×
      </button>
    </div>
  ) : null;
}

export function IntroSplash() {
  return (
    <main className="intro-splash" aria-label="Opening CareLink">
      <div className="intro-orbit">
        <span>✦</span>
      </div>
      <p>CareLink</p>
      <small>Care, closer to home.</small>
    </main>
  );
}

export function ErrorMessage({
  message,
  retry,
}: {
  message: string;
  retry?: Refresh;
}) {
  return message ? (
    <div className="form-message" role="alert">
      {message}
      {retry && (
        <button className="text-button" onClick={retry}>
          {" "}
          Try again
        </button>
      )}
    </div>
  ) : null;
}
