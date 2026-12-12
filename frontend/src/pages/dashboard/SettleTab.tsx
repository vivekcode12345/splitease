import * as React from 'react';
import { settlementsApi } from '../../api/settlements';
import type { BalanceResponse, SimplifiedTransactionDto } from '../../types';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { Toast } from '../../components/ui/Toast';
import { Send, RefreshCw } from 'lucide-react';

interface SettleTabProps {
    groupId: number;
}

const SettleTab: React.FC<SettleTabProps> = ({ groupId }) => {
    const [balances, setBalances] = React.useState<BalanceResponse[]>([]);
    const [simplified, setSimplified] = React.useState<{
        rawTransactionCount: number;
        simplifiedTransactionCount: number;
        transactionsSaved: number;
        transactions: SimplifiedTransactionDto[];
    } | null>(null);
    const [settleModalOpen, setSettleModalOpen] = React.useState(false);
    const [selectedTransaction, setSelectedTransaction] = React.useState<SimplifiedTransactionDto | null>(null);
    const [notes, setNotes] = React.useState('');
    const [loading, setLoading] = React.useState(false);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);

    const loadData = async () => {
        setLoading(true);
        try {
            const [balData, simpData] = await Promise.all([
                settlementsApi.getBalances(groupId),
                settlementsApi.simplifyDebts(groupId),
            ]);
            setBalances(balData.members);
            setSimplified(simpData);
        } catch (err: any) {
            setToast({ message: err.message || 'Failed to load balances', type: 'error' });
        } finally {
            setLoading(false);
        }
    };

    React.useEffect(() => {
        loadData();
    }, [groupId]);

    const handleSettle = async (tx: SimplifiedTransactionDto) => {
        setSelectedTransaction(tx);
        setNotes('');
        setSettleModalOpen(true);
    };

    const closeSettleModal = () => {
        setSettleModalOpen(false);
        setSelectedTransaction(null);
        setNotes('');
    };

    const confirmSettle = async () => {
        if (!selectedTransaction) return;
        setLoading(true);
        try {
            await settlementsApi.create(groupId, {
                payerId: selectedTransaction.fromUserId,
                payeeId: selectedTransaction.toUserId,
                amount: Number(selectedTransaction.amount),
                notes: notes || undefined,
            });
            closeSettleModal();
            setToast({ message: 'Settlement recorded!', type: 'success' });
            loadData();
        } catch (err: any) {
            setToast({ message: err.message || 'Failed to record settlement', type: 'error' });
        } finally {
            setLoading(false);
        }
    };

    if (loading) return <div className="text-slate-500">Loading...</div>;

    return (
        <div className="space-y-6">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm p-6">
                <div className="flex items-center justify-between mb-4">
                    <h2 className="text-lg font-bold text-slate-900">Debt Simplification</h2>
                    <Button
                        variant="outline"
                        size="sm"
                        onClick={() => loadData()}
                    >
                        <RefreshCw size={16} /> Recalculate
                    </Button>
                </div>
                <div className="grid grid-cols-1 md:grid-cols-3 gap-4 mb-6">
                    <div className="bg-slate-50 rounded-lg p-4">
                        <p className="text-xs font-medium text-slate-500 uppercase">Raw Debts</p>
                        <p className="text-2xl font-bold text-slate-900">{simplified?.rawTransactionCount || 0}</p>
                    </div>
                    <div className="bg-emerald-50 rounded-lg p-4">
                        <p className="text-xs font-medium text-emerald-700 uppercase">Simplified Payments</p>
                        <p className="text-2xl font-bold text-emerald-700">{simplified?.simplifiedTransactionCount || 0}</p>
                    </div>
                    <div className="bg-slate-100 rounded-lg p-4">
                        <p className="text-xs font-medium text-slate-500 uppercase">Transactions Saved</p>
                        <p className="text-2xl font-bold text-slate-900">{simplified?.transactionsSaved || 0}</p>
                    </div>
                </div>
                {simplified && simplified.transactionsSaved > 0 && (
                    <div className="bg-emerald-50 border border-emerald-100 rounded-lg p-4">
                        <div className="flex items-center gap-2">
                            <span className="text-emerald-600 font-medium">Graph Optimization:</span>
                            <span className="text-slate-600">
                                Reduced from {simplified.rawTransactionCount} raw debts to{' '}
                                {simplified.simplifiedTransactionCount} simplified payments
                            </span>
                        </div>
                    </div>
                )}
            </div>

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm">
                <div className="flex items-center justify-between p-6 border-b border-slate-100">
                    <h2 className="text-lg font-bold text-slate-900">Simplified Payments</h2>
                </div>
                <div className="divide-y divide-slate-100">
                    {!simplified ? (
                        <div className="p-8 text-center text-slate-500">
                            <p>Debt summary is unavailable.</p>
                        </div>
                    ) : simplified.transactions.length === 0 ? (
                        <div className="p-8 text-center text-slate-500">
                            <p>All debts are settled! No payments needed.</p>
                        </div>
                    ) : (
                        simplified.transactions.map((tx) => (
                            <div key={`${tx.fromUserId}-${tx.toUserId}`} className="flex items-center justify-between px-6 py-4">
                                <div className="flex items-center gap-3">
                                    <div className="w-8 h-8 rounded-full bg-rose-100 flex items-center justify-center text-rose-600 text-sm font-medium">
                                        {tx.fromUserName.charAt(0).toUpperCase()}
                                    </div>
                                    <div>
                                        <p className="text-sm font-medium text-slate-900">{tx.fromUserName}</p>
                                        <p className="text-xs text-slate-500">pays</p>
                                    </div>
                                </div>
                                <div className="flex items-center gap-2">
                                    <span className="text-sm text-slate-500">→</span>
                                    <div className="w-8 h-8 rounded-full bg-emerald-100 flex items-center justify-center text-emerald-600 text-sm font-medium">
                                        {tx.toUserName.charAt(0).toUpperCase()}
                                    </div>
                                    <div>
                                        <p className="text-sm font-medium text-slate-900">{tx.toUserName}</p>
                                    </div>
                                </div>
                                <div className="flex items-end gap-1">
                                    <span className="text-xl font-bold text-slate-900">₹</span>
                                    <span className="text-2xl font-bold text-emerald-600">
                                        {parseFloat(tx.amount).toLocaleString()}
                                    </span>
                                </div>
                                <Button
                                    variant="emerald"
                                    size="sm"
                                    onClick={() => handleSettle(tx)}
                                >
                                    <Send size={14} /> Settle Now
                                </Button>
                            </div>
                        ))
                    )}
                </div>
            </div>

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm">
                <div className="flex items-center justify-between p-6 border-b border-slate-100">
                    <h2 className="text-lg font-bold text-slate-900">Member Balances</h2>
                </div>
                <div className="divide-y divide-slate-100">
                    {balances.map((m) => (
                        <div key={m.userId} className="flex items-center justify-between px-6 py-4">
                            <div className="flex items-center gap-3">
                                <div className="w-8 h-8 rounded-full bg-slate-200 flex items-center justify-center text-slate-600 text-sm font-medium">
                                    {m.name.charAt(0).toUpperCase()}
                                </div>
                                <div>
                                    <p className="text-sm font-medium text-slate-900">{m.name}</p>
                                    <p className="text-xs text-slate-500">
                                        Paid ₹{parseFloat(m.totalPaid).toLocaleString()} ·
                                        Owes ₹{parseFloat(m.totalOwed).toLocaleString()}
                                    </p>
                                </div>
                            </div>
                            <div className={`text-sm font-bold ${parseFloat(m.netBalance) > 0 ? 'text-emerald-600' : parseFloat(m.netBalance) < 0 ? 'text-rose-600' : 'text-slate-500'}`}>
                                {parseFloat(m.netBalance) >= 0 ? '+' : ''}₹{Math.abs(parseFloat(m.netBalance)).toLocaleString()}
                                {parseFloat(m.netBalance) > 0 ? ' (gets back)' : parseFloat(m.netBalance) < 0 ? ' (owes)' : ' (settled)'}
                            </div>
                        </div>
                    ))}
                </div>
            </div>

            <Modal
                isOpen={settleModalOpen}
                onClose={closeSettleModal}
                title="Record Settlement"
            >
                {selectedTransaction && (
                    <div className="space-y-4">
                        <p className="text-sm text-slate-600">
                            Confirm that {selectedTransaction.fromUserName} paid{' '}
                            {selectedTransaction.toUserName}{' '}
                            <span className="font-semibold text-slate-900">
                                ₹{parseFloat(selectedTransaction.amount).toLocaleString()}
                            </span>.
                        </p>
                        <div>
                            <label
                                htmlFor="settlement-notes"
                                className="mb-1 block text-sm font-medium text-slate-700"
                            >
                                Notes (optional)
                            </label>
                            <textarea
                                id="settlement-notes"
                                value={notes}
                                onChange={(event) => setNotes(event.target.value)}
                                maxLength={500}
                                rows={3}
                                className="w-full rounded-md border border-slate-200 bg-slate-50 px-3 py-2 text-sm"
                            />
                        </div>
                        <div className="flex justify-end gap-2">
                            <Button
                                type="button"
                                variant="outline"
                                onClick={closeSettleModal}
                                disabled={loading}
                            >
                                Cancel
                            </Button>
                            <Button
                                type="button"
                                variant="emerald"
                                onClick={confirmSettle}
                                disabled={loading}
                            >
                                {loading ? 'Recording...' : 'Confirm Settlement'}
                            </Button>
                        </div>
                    </div>
                )}
            </Modal>
        </div>
    );
};

export { SettleTab };
