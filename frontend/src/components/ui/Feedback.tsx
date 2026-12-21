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
export function IntroSplash() {
  return (
    <main
      id="main-content"
      tabIndex={-1}
      className="intro-splash"
      aria-label="Opening CareLink"
    >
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
  return message ? <ErrorState message={message} retry={retry} /> : null;
}
