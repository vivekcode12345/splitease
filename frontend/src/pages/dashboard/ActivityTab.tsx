import * as React from "react";
import { activityApi } from "../../api/activity";
import { getErrorMessage } from "../../api/getErrorMessage";
import type { ActivityResponse } from "../../types";
import { Button } from "../../components/ui/Button";
import { Toast } from "../../components/ui/Toast";

interface ActivityTabProps {
  groupId: number;
}

const PAGE_SIZE = 20;

const ActivityTab: React.FC<ActivityTabProps> = ({ groupId }) => {
  const [items, setItems] = React.useState<ActivityResponse[]>([]);
  const [page, setPage] = React.useState(0);
  const [totalPages, setTotalPages] = React.useState(0);
  const [loadedRequestKey, setLoadedRequestKey] = React.useState<string | null>(null);
  const requestKey = `${groupId}:${page}`;
  const loading = loadedRequestKey !== requestKey;
  const [toast, setToast] = React.useState<{
    message: string;
    type: "error" | "success";
  } | null>(null);

  React.useEffect(() => {
    let active = true;
    activityApi
      .list(groupId, page, PAGE_SIZE)
      .then((data) => {
        if (!active) return;
        setItems(data.content);
        setTotalPages(data.totalPages);
        setLoadedRequestKey(requestKey);
      })
      .catch((error: unknown) => {
        if (active) {
          setToast({ message: getErrorMessage(error), type: "error" });
          setLoadedRequestKey(requestKey);
        }
      });
    return () => {
      active = false;
    };
  }, [groupId, page, requestKey]);

  return (
    <div className="space-y-6">
      {toast && (
        <Toast
          message={toast.message}
          type={toast.type}
          onClose={() => setToast(null)}
        />
      )}
      <h2 className="text-xl font-bold text-brand">Group activity</h2>
      <div className="divide-y divide-border rounded-2xl border border-border bg-surface shadow-card">
        {loading ? (
          <p className="p-8 text-center text-muted">Loading activity...</p>
        ) : items.length === 0 ? (
          <p className="p-8 text-center text-muted">No activity yet.</p>
        ) : (
          items.map((item) => (
            <article key={item.id} className="p-5">
              <p className="font-medium text-brand">{item.summary}</p>
              <p className="mt-1 text-sm text-muted">
                {item.actor.name} · {new Date(item.createdAt).toLocaleString()}
              </p>
            </article>
          ))
        )}
      </div>
      <div className="flex items-center justify-between">
        <Button
          variant="outline"
          disabled={page === 0 || loading}
          onClick={() => setPage((current) => Math.max(0, current - 1))}
        >
          Previous
        </Button>
        <span className="text-sm text-muted">
          Page {page + 1} of {Math.max(totalPages, 1)}
        </span>
        <Button
          variant="outline"
          disabled={loading || page + 1 >= totalPages}
          onClick={() => setPage((current) => current + 1)}
        >
          Next
        </Button>
      </div>
    </div>
  );
};

export { ActivityTab };
