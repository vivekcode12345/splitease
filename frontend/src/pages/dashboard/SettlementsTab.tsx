import * as React from 'react';
import { settlementsApi } from '../../api/settlements';
import type { SettlementResponse } from '../../types';
import { Toast } from '../../components/ui/Toast';
import { getErrorMessage } from '../../api/getErrorMessage';

interface SettlementsTabProps {
    groupId: number;
}

const SettlementsTab: React.FC<SettlementsTabProps> = ({ groupId }) => {
    const [settlements, setSettlements] = React.useState<SettlementResponse[]>([]);
    const [loadedGroupId, setLoadedGroupId] = React.useState<number | null>(null);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);
    const loading = loadedGroupId !== groupId;

    React.useEffect(() => {
        let active = true;
        settlementsApi.list(groupId)
            .then((data) => {
                if (active) setSettlements(data);
            })
            .catch((err: unknown) => {
                if (active) {
                    setToast({
                        message: getErrorMessage(err),
                        type: 'error',
                    });
                }
            })
            .finally(() => {
                if (active) setLoadedGroupId(groupId);
            });
        return () => {
            active = false;
        };
    }, [groupId]);

    if (loading) return <div className="text-muted">Loading settlements...</div>;

    return (
        <div className="space-y-6">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}

            <h2 className="text-xl font-bold text-brand">Settlement History</h2>

            <div className="overflow-x-auto rounded-2xl border border-border bg-surface shadow-card">
                {settlements.length === 0 ? (
                    <div className="p-8 text-center text-muted">
                        <p>No settlements recorded yet.</p>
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
                            {settlements.map((s) => (
                                <tr key={s.id} className="transition-colors hover:bg-slate-50">
                                    <td className="px-6 py-4">
                                        <div className="flex items-center gap-2">
                                            <div className="flex h-6 w-6 items-center justify-center rounded-full bg-negative-soft text-xs font-medium text-negative">
                                                {s.payerName.charAt(0).toUpperCase()}
                                            </div>
                                            <span className="text-sm text-brand">{s.payerName}</span>
                                        </div>
                                    </td>
                                    <td className="px-6 py-4">
                                        <div className="flex items-center gap-2">
                                            <div className="flex h-6 w-6 items-center justify-center rounded-full bg-positive-soft text-xs font-medium text-positive">
                                                {s.payeeName.charAt(0).toUpperCase()}
                                            </div>
                                            <span className="text-sm text-brand">{s.payeeName}</span>
                                        </div>
                                    </td>
                                    <td className="px-6 py-4 text-right font-semibold text-brand tabular-nums">
                                        ₹{parseFloat(s.amount).toLocaleString()}
                                    </td>
                                    <td className="px-6 py-4 text-sm text-muted">
                                        {s.notes || '—'}
                                    </td>
                                    <td className="px-6 py-4 text-sm text-muted tabular-nums">
                                        {new Date(s.settledAt).toLocaleDateString()}
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                )}
            </div>
        </div>
    );
};

export { SettlementsTab };