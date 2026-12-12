import * as React from 'react';
import { settlementsApi } from '../../api/settlements';
import type { SettlementResponse } from '../../types';
import { Toast } from '../../components/ui/Toast';

interface SettlementsTabProps {
    groupId: number;
}

const SettlementsTab: React.FC<SettlementsTabProps> = ({ groupId }) => {
    const [settlements, setSettlements] = React.useState<SettlementResponse[]>([]);
    const [loading, setLoading] = React.useState(true);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);

    const loadData = async () => {
        setLoading(true);
        try {
            const data = await settlementsApi.list(groupId);
            setSettlements(data);
        } catch (err: any) {
            setToast({ message: err.message || 'Failed to load settlements', type: 'error' });
        } finally {
            setLoading(false);
        }
    };

    React.useEffect(() => {
        loadData();
    }, [groupId]);

    if (loading) return <div className="text-slate-500">Loading settlements...</div>;

    return (
        <div className="space-y-6">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}

            <h2 className="text-xl font-bold text-slate-900">Settlement History</h2>

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
                {settlements.length === 0 ? (
                    <div className="p-8 text-center text-slate-500">
                        <p>No settlements recorded yet.</p>
                    </div>
                ) : (
                    <table className="w-full text-left divide-y divide-slate-100">
                        <thead>
                            <tr className="bg-slate-50">
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase">Payer</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase">Payee</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase text-right">Amount</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase">Notes</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase">Date</th>
                            </tr>
                        </thead>
                        <tbody>
                            {settlements.map((s) => (
                                <tr key={s.id} className="hover:bg-slate-50 transition-colors">
                                    <td className="px-6 py-4">
                                        <div className="flex items-center gap-2">
                                            <div className="w-6 h-6 rounded-full bg-rose-100 flex items-center justify-center text-rose-600 text-xs font-medium">
                                                {s.payerName.charAt(0).toUpperCase()}
                                            </div>
                                            <span className="text-sm text-slate-900">{s.payerName}</span>
                                        </div>
                                    </td>
                                    <td className="px-6 py-4">
                                        <div className="flex items-center gap-2">
                                            <div className="w-6 h-6 rounded-full bg-emerald-100 flex items-center justify-center text-emerald-600 text-xs font-medium">
                                                {s.payeeName.charAt(0).toUpperCase()}
                                            </div>
                                            <span className="text-sm text-slate-900">{s.payeeName}</span>
                                        </div>
                                    </td>
                                    <td className="px-6 py-4 text-right font-medium text-slate-900">
                                        ₹{parseFloat(s.amount).toLocaleString()}
                                    </td>
                                    <td className="px-6 py-4 text-sm text-slate-500">
                                        {s.notes || '—'}
                                    </td>
                                    <td className="px-6 py-4 text-sm text-slate-500">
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