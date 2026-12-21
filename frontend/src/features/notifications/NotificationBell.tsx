import type { Api } from "../../lib/api";
import {
  errorMessage,
  type Page,
  type NotificationItem,
} from "../../lib/types";
import { useState } from "react";
import { useCareQuery } from "../../lib/query";

export default function NotificationBell({ api }: { api: Api }) {
  const [open, setOpen] = useState(false);
  const [message, setMessage] = useState("");
  const live = useCareQuery(["notifications", open], async (signal) => {
    const count = await api<{ unread: number }>(
      "/api/v1/notifications/unread-count",
      { signal },
    );
    const items = open
      ? await api<Page<NotificationItem>>("/api/v1/notifications?size=20", {
          signal,
        })
      : null;
    return { count: count.unread, items: items?.content ?? [] };
  });
  async function mark(id: string | null) {
    try {
      await api(
        id
          ? `/api/v1/notifications/${id}/read`
          : "/api/v1/notifications/read-all",
        { method: id ? "PATCH" : "POST" },
      );
      setMessage("");
      live.refresh();
    } catch (error) {
      setMessage(errorMessage(error));
    }
  }
  return (
    <div className="notification-center">
      <button
        className="outline"
        type="button"
        aria-expanded={open}
        aria-label={`Notifications, ${live.data?.count ?? 0} unread`}
        onClick={() => setOpen(!open)}
      >
        Notifications{" "}
        {(live.data?.count ?? 0) > 0 && (
          <span className="notification-count">{live.data?.count}</span>
        )}
      </button>
      {open && (
        <section className="notification-panel" aria-label="Notifications">
          <div className="section-head">
            <h2>Notifications</h2>
            <button
              type="button"
              className="text-button"
              onClick={() => mark(null)}
            >
              Mark all read
            </button>
          </div>
          {(live.error || message) && (
            <p role="alert">{live.error || message}</p>
          )}
          {!live.data && <p role="status">Loading notifications?</p>}
          {live.data?.items.length === 0 && <p>No notifications yet.</p>}
          <ul>
            {live.data?.items.map((item) => (
              <li key={item.id}>
                <strong>{item.subject}</strong>
                <p>{item.message}</p>
                <small>{new Date(item.createdAt).toLocaleString()}</small>
                {!item.read && (
                  <button
                    type="button"
                    className="text-button"
                    onClick={() => mark(item.id)}
                  >
                    Mark read
                  </button>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
