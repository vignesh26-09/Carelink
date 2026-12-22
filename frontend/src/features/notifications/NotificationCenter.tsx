import { formatDateTime } from "../../lib/format";
import type { Api } from "../../lib/api";
import type { NotificationItem } from "../../lib/types";
import { Button } from "../../components/ui/Controls";
import { Card, StatusPill } from "../../components/ui/Surfaces";
import {
  ActionFeedback,
  ResourcePage,
  ScreenHeading,
  useAction,
  useResourcePage,
} from "../../components/ui/ResourceScreen";
export default function NotificationCenter({ api }: { api: Api }) {
  const query = useResourcePage<NotificationItem>(
    api,
    "/api/v1/notifications",
    ["notifications", "center"],
  );
  const action = useAction(api, query.refresh);
  return (
    <>
      <ScreenHeading
        title="Notifications"
        action={
          <Button
            variant="secondary"
            loading={action.busy}
            onClick={() =>
              void action
                .run("/api/v1/notifications/read-all", "POST")
                .catch(() => {})
            }
          >
            Mark all read
          </Button>
        }
      />
      <ActionFeedback {...action} />
      <ResourcePage query={query} empty="No notifications yet.">
        {(rows) => (
          <div className="resource-list">
            {rows.map((row) => (
              <Card key={row.id}>
                <div className="section-head">
                  <h3>{row.subject}</h3>
                  <StatusPill status={row.read ? "READ" : "UNREAD"} />
                </div>
                <p>{row.message}</p>
                <small>{formatDateTime(row.createdAt)}</small>
                {!row.read && (
                  <Button
                    variant="ghost"
                    onClick={() =>
                      void action
                        .run(`/api/v1/notifications/${row.id}/read`, "PATCH")
                        .catch(() => {})
                    }
                  >
                    Mark read
                  </Button>
                )}
              </Card>
            ))}
          </div>
        )}
      </ResourcePage>
    </>
  );
}
