import { apiClient } from "./api";
import { invalidateEvent, setStreamConnected } from "./query";
export function connectEvents() {
  const controller = new AbortController();
  let lastId = "";
  let retry: number | undefined;
  async function connect() {
    try {
      const headers = new Headers({
        Authorization: `Bearer ${apiClient.accessToken}`,
      });
      if (lastId) headers.set("Last-Event-ID", lastId);
      const response = await fetch("/api/v1/events", {
        headers,
        signal: controller.signal,
        cache: "no-store",
      });
      if (response.status === 401) {
        if (!(await apiClient.refresh())) return;
      } else if (response.ok && response.body) {
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";
        try {
          while (!controller.signal.aborted) {
            const chunk = await reader.read();
            if (chunk.done) break;
            buffer += decoder.decode(chunk.value, { stream: true });
            const frames = buffer.split(/\r?\n\r?\n/);
            buffer = frames.pop() ?? "";
            for (const frame of frames) {
              const event = frame.match(/^event:\s*(.+)$/m)?.[1];
              const id = frame.match(/^id:\s*(.+)$/m)?.[1];
              if (id) lastId = id;
              if (event === "ready") setStreamConnected(true);
              else if (event) invalidateEvent(event);
            }
          }
        } finally {
          reader.releaseLock();
        }
      }
    } catch (error) {
      if (error instanceof Error && error.name === "AbortError") return;
    } finally {
      setStreamConnected(false);
    }
    if (!controller.signal.aborted) retry = window.setTimeout(connect, 5000);
  }
  void connect();
  return () => {
    controller.abort();
    clearTimeout(retry);
    setStreamConnected(false);
  };
}
