import {
  Drawer,
  Skeleton,
  EmptyState,
  ErrorState,
} from "../../components/ui/Surfaces";
import { Button } from "../../components/ui/Controls";
import type { Api } from "../../lib/api";
import {
  errorMessage,
  type Page,
  type NotificationItem,
} from "../../lib/types";
import { formatDateTime } from "../../lib/format";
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
      <Drawer
        open={open}
        onOpenChange={setOpen}
        title="Notifications"
        trigger={
          <Button
            variant="secondary"
            aria-label={`Notifications, ${live.data?.count ?? 0} unread`}
          >
            Notifications{" "}
            {(live.data?.count ?? 0) > 0 && (
              <span className="notification-count">{live.data?.count}</span>
            )}
          </Button>
        }
      >
        <div className="section-head">
          <Button variant="ghost" onClick={() => mark(null)}>
            Mark all read
          </Button>
        </div>
        {(live.error || message) && (
          <ErrorState message={live.error || message} retry={live.refresh} />
        )}
        {live.isLoading && <Skeleton label="Loading notifications" />}
        {live.data?.items.length === 0 && (
          <EmptyState title="No notifications yet" />
        )}
        <ul className="notification-list">
          {live.data?.items.map((item) => (
            <li key={item.id}>
              <strong>{item.subject}</strong>
              <p>{item.message}</p>
              <small>{formatDateTime(item.createdAt)}</small>
              {!item.read && (
                <Button variant="ghost" onClick={() => mark(item.id)}>
                  Mark read
                </Button>
              )}
            </li>
          ))}
        </ul>
      </Drawer>
    </div>
  );
}
