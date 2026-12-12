import * as React from "react";
import { settlementsApi } from "../../api/settlements";
import { getErrorMessage } from "../../api/getErrorMessage";
import type { SettlementResponse } from "../../types";
import { Button } from "../../components/ui/Button";
import { Toast } from "../../components/ui/Toast";

interface SettlementsTabProps {
  groupId: number;
}

const PAGE_SIZE = 20;

const SettlementsTab: React.FC<SettlementsTabProps> = ({ groupId }) => {
  const [settlements, setSettlements] = React.useState<SettlementResponse[]>([]);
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
    settlementsApi
      .list(groupId, page, PAGE_SIZE)
      .then((data) => {
        if (!active) return;
        setSettlements(data.content);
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

      <h2 className="text-xl font-bold text-brand">Settlement History</h2>
      <div className="overflow-x-auto rounded-2xl border border-border bg-surface shadow-card">
        {loading ? (
          <div className="p-8 text-center text-muted">Loading settlements...</div>
        ) : settlements.length === 0 ? (
          <div className="p-8 text-center text-muted">
            No settlements recorded yet.
          </div>
        ) : (
          <table className="w-full min-w-[720px] divide-y divide-border text-left">
            <thead>
              <tr className="bg-slate-50">
                <th className="px-6 py-3 text-xs font-semibold uppercase tracking-wide text-muted">Payer</th>
                <th className="px-6 py-3 text-xs font-semibold uppercase tracking-wide text-muted">Payee</th>
                <th className="px-6 py-3 text-right text-xs font-semibold uppercase tracking-wide text-muted">Amount</th>
                <th className="px-6 py-3 text-xs font-semibold uppercase tracking-wide text-muted">Notes</th>
                <th className="px-6 py-3 text-xs font-semibold uppercase tracking-wide text-muted">Date</th>
              </tr>
            </thead>
            <tbody>
              {settlements.map((settlement) => (
                <tr key={settlement.id} className="transition-colors hover:bg-slate-50">
                  <td className="px-6 py-4">
                    <span className="text-sm text-brand">{settlement.payerName}</span>
                  </td>
                  <td className="px-6 py-4">
                    <span className="text-sm text-brand">{settlement.payeeName}</span>
                  </td>
                  <td className="px-6 py-4 text-right font-semibold text-brand tabular-nums">
                    ₹{parseFloat(settlement.amount).toLocaleString()}
                  </td>
                  <td className="px-6 py-4 text-sm text-muted">
                    {settlement.notes || "—"}
                  </td>
                  <td className="px-6 py-4 text-sm text-muted tabular-nums">
                    {new Date(settlement.settledAt).toLocaleDateString()}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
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

export { SettlementsTab };
