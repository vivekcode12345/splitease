import * as React from 'react';
import { settlementsApi } from '../../api/settlements';
import type { BalanceResponse, SimplifiedTransactionDto } from '../../types';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { Toast } from '../../components/ui/Toast';
import { Send, RefreshCw } from 'lucide-react';
import { getErrorMessage } from '../../api/getErrorMessage';
import { usePendingIdempotencyKey } from '../../hooks/usePendingIdempotencyKey';

interface SettleTabProps {
    groupId: number;
    refreshKey: number;
}

const SettleTab: React.FC<SettleTabProps> = ({ groupId, refreshKey }) => {
    const [balances, setBalances] = React.useState<BalanceResponse[]>([]);
    const [reloadKey, setReloadKey] = React.useState(0);
    const [loadedKey, setLoadedKey] = React.useState<string | null>(null);
    const [simplified, setSimplified] = React.useState<{
        rawTransactionCount: number;
        simplifiedTransactionCount: number;
        transactionsSaved: number;
        transactions: SimplifiedTransactionDto[];
    } | null>(null);
    const [settleModalOpen, setSettleModalOpen] = React.useState(false);
    const [selectedTransaction, setSelectedTransaction] = React.useState<SimplifiedTransactionDto | null>(null);
    const [notes, setNotes] = React.useState('');
    const [actionLoading, setActionLoading] = React.useState(false);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);
    const pendingIdempotencyKey = usePendingIdempotencyKey();
    const requestKey = `${groupId}:${refreshKey}:${reloadKey}`;
    const loading = actionLoading || loadedKey !== requestKey;

    React.useEffect(() => {
        let active = true;
        Promise.all([
            settlementsApi.getBalances(groupId),
            settlementsApi.simplifyDebts(groupId),
        ])
            .then(([balData, simpData]) => {
                if (!active) return;
                setBalances(balData.members);
                setSimplified(simpData);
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
                if (active) setLoadedKey(requestKey);
            });
        return () => {
            active = false;
        };
    }, [groupId, requestKey]);

    const handleSettle = async (tx: SimplifiedTransactionDto) => {
        setSelectedTransaction(tx);
        setNotes('');
        setSettleModalOpen(true);
    };

    const closeSettleModal = () => {
        setSettleModalOpen(false);
        setSelectedTransaction(null);
        setNotes('');
        pendingIdempotencyKey.clear();
    };

    const confirmSettle = async () => {
        if (!selectedTransaction) return;
        setActionLoading(true);
        try {
            const request = {
                payerId: selectedTransaction.fromUserId,
                payeeId: selectedTransaction.toUserId,
                amount: Number(selectedTransaction.amount),
                notes: notes || undefined,
            };
            await settlementsApi.create(
                groupId,
                request,
                pendingIdempotencyKey.keyFor(request),
            );
            pendingIdempotencyKey.clear();
            closeSettleModal();
            setToast({ message: 'Settlement recorded!', type: 'success' });
            setReloadKey((key) => key + 1);
        } catch (err: unknown) {
            setToast({ message: getErrorMessage(err), type: 'error' });
        } finally {
            setActionLoading(false);
        }
    };

    if (loading) return <div className="text-muted">Loading...</div>;

    return (
        <div className="space-y-6">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}

            <div className="rounded-2xl border border-border bg-surface p-6 shadow-card">
                <div className="flex items-center justify-between mb-4">
                    <h2 className="text-lg font-bold text-brand">Debt Simplification</h2>
                    <Button
                        variant="outline"
                        size="sm"
                        onClick={() => setReloadKey((key) => key + 1)}
                    >
                        <RefreshCw size={16} /> Recalculate
                    </Button>
                </div>
                <div className="grid grid-cols-1 md:grid-cols-3 gap-4 mb-6">
                    <div className="rounded-xl border border-border bg-surface p-4">
                        <p className="text-xs font-medium uppercase text-muted">Raw Debts</p>
                        <p className="text-2xl font-bold text-brand tabular-nums">{simplified?.rawTransactionCount || 0}</p>
                    </div>
                    <div className="rounded-xl border border-positive-border bg-positive-soft p-4">
                        <p className="text-xs font-medium uppercase text-positive">Simplified Payments</p>
                        <p className="text-2xl font-bold text-positive tabular-nums">{simplified?.simplifiedTransactionCount || 0}</p>
                    </div>
                    <div className="rounded-xl border border-positive-border bg-positive-soft p-4">
                        <p className="text-xs font-medium uppercase text-positive">Transactions Saved</p>
                        <p className="text-2xl font-bold text-positive tabular-nums">{simplified?.transactionsSaved || 0}</p>
                    </div>
                </div>
                {simplified && simplified.transactionsSaved > 0 && (
                    <div className="rounded-xl border border-positive-border bg-positive-soft p-4">
                        <div className="flex items-center gap-2">
                            <span className="font-medium text-positive">Graph Optimization:</span>
                            <span className="text-muted">
                                Reduced from {simplified.rawTransactionCount} raw debts to{' '}
                                {simplified.simplifiedTransactionCount} simplified payments
                            </span>
                        </div>
                    </div>
                )}
            </div>

            <div className="rounded-2xl border border-border bg-surface shadow-card">
                <div className="flex items-center justify-between border-b border-border p-6">
                    <h2 className="text-lg font-bold text-brand">Simplified Payments</h2>
                </div>
                <div className="divide-y divide-border">
                    {!simplified ? (
                        <div className="p-8 text-center text-muted">
                            <p>Debt summary is unavailable.</p>
                        </div>
                    ) : simplified.transactions.length === 0 ? (
                        <div className="p-8 text-center text-muted">
                            <p>All debts are settled! No payments needed.</p>
                        </div>
                    ) : (
                        simplified.transactions.map((tx) => (
                            <div key={`${tx.fromUserId}-${tx.toUserId}`} className="flex flex-col gap-4 px-6 py-4 sm:flex-row sm:items-center sm:justify-between">
                                <div className="flex items-center gap-3">
                                    <div className="flex h-8 w-8 items-center justify-center rounded-full bg-negative-soft text-sm font-medium text-negative">
                                        {tx.fromUserName.charAt(0).toUpperCase()}
                                    </div>
                                    <div>
                                        <p className="text-sm font-medium text-brand">{tx.fromUserName}</p>
                                        <p className="text-xs text-muted">pays</p>
                                    </div>
                                </div>
                                <div className="flex items-center gap-2">
                                    <span className="text-sm text-negative">→</span>
                                    <div className="flex h-8 w-8 items-center justify-center rounded-full bg-positive-soft text-sm font-medium text-positive">
                                        {tx.toUserName.charAt(0).toUpperCase()}
                                    </div>
                                    <div>
                                        <p className="text-sm font-medium text-brand">{tx.toUserName}</p>
                                    </div>
                                </div>
                                <div className="flex items-end gap-1">
                                    <span className="text-xl font-bold text-brand">₹</span>
                                    <span className="text-2xl font-bold text-brand tabular-nums">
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

            <div className="rounded-2xl border border-border bg-surface shadow-card">
                <div className="flex items-center justify-between border-b border-border p-6">
                    <h2 className="text-lg font-bold text-brand">Member Balances</h2>
                </div>
                <div className="divide-y divide-border">
                    {balances.map((m) => (
                        <div key={m.userId} className="flex items-center justify-between px-6 py-4">
                            <div className="flex items-center gap-3">
                                <div className="flex h-8 w-8 items-center justify-center rounded-full bg-slate-100 text-sm font-medium text-muted">
                                    {m.name.charAt(0).toUpperCase()}
                                </div>
                                <div>
                                    <p className="text-sm font-medium text-brand">{m.name}</p>
                                    <p className="text-xs text-muted tabular-nums">
                                        Paid ₹{parseFloat(m.totalPaid).toLocaleString()} ·
                                        Owes ₹{parseFloat(m.totalOwed).toLocaleString()}
                                    </p>
                                </div>
                            </div>
                            <div className={`inline-flex rounded-full border px-3 py-1 text-sm font-bold tabular-nums ${parseFloat(m.netBalance) > 0 ? 'border-positive-border bg-positive-soft text-positive' : parseFloat(m.netBalance) < 0 ? 'border-negative-border bg-negative-soft text-negative' : 'border-positive-border bg-positive-soft text-positive'}`}>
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
                        <p className="text-sm text-muted">
                            Confirm that {selectedTransaction.fromUserName} paid{' '}
                            {selectedTransaction.toUserName}{' '}
                            <span className="font-semibold text-brand tabular-nums">
                                ₹{parseFloat(selectedTransaction.amount).toLocaleString()}
                            </span>.
                        </p>
                        <div>
                            <label
                                htmlFor="settlement-notes"
                                className="mb-1 block text-sm font-medium text-muted"
                            >
                                Notes (optional)
                            </label>
                            <textarea
                                id="settlement-notes"
                                value={notes}
                                onChange={(event) => setNotes(event.target.value)}
                                maxLength={500}
                                rows={3}
                                className="w-full rounded-md border border-border bg-surface px-3 py-2 text-sm text-brand focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20"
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
