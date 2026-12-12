import * as React from 'react';
import { expensesApi } from '../../api/expenses';
import type { ExpenseResponse, GroupRole } from '../../types';
import { Button } from '../../components/ui/Button';
import { Toast } from '../../components/ui/Toast';
import { Plus, ChevronDown, ChevronRight } from 'lucide-react';
import { AddExpenseModal } from '../../components/expenses/AddExpenseModal';
import { getErrorMessage } from '../../api/getErrorMessage';

interface ExpensesTabProps {
    groupId: number;
    refreshKey: number;
    currentUserId: number;
    userRole: GroupRole;
}

const ExpensesTab: React.FC<ExpensesTabProps> = ({ groupId, refreshKey, currentUserId, userRole }) => {
    const [expenses, setExpenses] = React.useState<ExpenseResponse[]>([]);
    const [modalOpen, setModalOpen] = React.useState(false);
    const [editingExpense, setEditingExpense] = React.useState<ExpenseResponse | null>(null);
    const [reloadKey, setReloadKey] = React.useState(0);
    const [loadedKey, setLoadedKey] = React.useState<string | null>(null);
    const [expandedExpense, setExpandedExpense] = React.useState<number | null>(null);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);
    const requestKey = `${groupId}:${refreshKey}:${reloadKey}`;
    const loading = loadedKey !== requestKey;

    React.useEffect(() => {
        let active = true;
        expensesApi.list(groupId)
            .then((data) => {
                if (active) setExpenses(data);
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

    const handleDelete = async (expenseId: number) => {
        if (!window.confirm('Delete this expense?')) return;
        try {
            await expensesApi.delete(groupId, expenseId);
            setToast({ message: 'Expense deleted', type: 'success' });
            setReloadKey((key) => key + 1);
        } catch (err: unknown) {
            setToast({ message: getErrorMessage(err), type: 'error' });
        }
    };

    return (
        <div className="space-y-6">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}

            <div className="flex items-center justify-between">
                <h2 className="text-xl font-bold text-brand">Recent Expenses</h2>
                <Button variant="default" onClick={() => setModalOpen(true)}>
                    <Plus size={18} /> Add Expense
                </Button>
            </div>

            <div className="overflow-x-auto rounded-2xl border border-border bg-surface shadow-card">
                {loading ? (
                    <div className="p-8 text-center text-muted">Loading expenses...</div>
                ) : expenses.length === 0 ? (
                    <div className="p-8 text-center text-muted">
                        <p>No expenses yet.</p>
                    </div>
                ) : (
                    <table className="w-full min-w-[760px] divide-y divide-border text-left">
                        <thead>
                            <tr className="bg-slate-50">
                                <th className="px-6 py-3 text-xs font-semibold uppercase tracking-wide text-muted">Description</th>
                                <th className="px-6 py-3 text-xs font-semibold uppercase tracking-wide text-muted">Category</th>
                                <th className="px-6 py-3 text-xs font-semibold uppercase tracking-wide text-muted">Split Type</th>
                                <th className="px-6 py-3 text-right text-xs font-semibold uppercase tracking-wide text-muted">Amount</th>
                                <th className="px-6 py-3 text-right text-xs font-semibold uppercase tracking-wide text-muted">Actions</th>
                            </tr>
                        </thead>
                        <tbody>
                            {expenses.map((exp) => (
                                <tr key={exp.id} className="transition-colors hover:bg-slate-50">
                                    <td className="px-6 py-4">
                                        <div className="flex items-center gap-3">
                                            <button
                                                type="button"
                                                aria-label={`${expandedExpense === exp.id ? 'Hide' : 'Show'} splits for ${exp.description}`}
                                                aria-expanded={expandedExpense === exp.id}
                                                className="text-muted transition-colors hover:text-brand"
                                                onClick={() => setExpandedExpense(expandedExpense === exp.id ? null : exp.id)}
                                            >
                                                {expandedExpense === exp.id ? <ChevronDown size={16} /> : <ChevronRight size={16} />}
                                            </button>
                                            <div>
                                                <p className="font-medium text-brand">{exp.description}</p>
                                                <p className="mt-1 text-xs text-muted">
                                                    Paid by {exp.paidByName} · {new Date(exp.createdAt).toLocaleDateString()}
                                                </p>
                                                <p className="mt-1 text-xs text-muted">Added by {exp.createdBy.name}</p>
                                            </div>
                                        </div>
                                        {expandedExpense === exp.id && (
                                            <div className="mt-3 border-t border-border pt-3">
                                                <p className="mb-2 text-xs text-muted">Splits:</p>
                                                <ul className="space-y-1">
                                                    {exp.splits.map((s) => (
                                                        <li key={s.id} className="flex justify-between text-sm">
                                                            <span className="text-muted">{s.userName}</span>
                                                            <span className="font-medium text-negative tabular-nums">₹{parseFloat(s.owedAmount).toLocaleString()}</span>
                                                        </li>
                                                    ))}
                                                </ul>
                                            </div>
                                        )}
                                    </td>
                                    <td className="px-6 py-4">
                                        <span className="inline-flex items-center rounded-full bg-slate-100 px-2 py-1 text-xs font-medium text-brand">
                                            {exp.category}
                                        </span>
                                    </td>
                                    <td className="px-6 py-4">
                                        <span className="inline-flex items-center rounded-full border border-border bg-surface px-2 py-1 text-xs font-medium text-muted">
                                            {exp.splitType}
                                        </span>
                                    </td>
                                    <td className="px-6 py-4 text-right font-semibold text-brand tabular-nums">
                                        ₹{parseFloat(exp.totalAmount).toLocaleString()}
                                    </td>
                                    <td className="px-6 py-4 text-right">
                                        {(exp.createdBy.id === currentUserId || userRole === 'ADMIN') && (
                                            <div className="flex justify-end gap-2">
                                                <Button
                                                    variant="outline"
                                                    size="sm"
                                                    onClick={() => setEditingExpense(exp)}
                                                >
                                                    Edit
                                                </Button>
                                                <Button
                                                    variant="destructive"
                                                    size="sm"
                                                    onClick={() => handleDelete(exp.id)}
                                                >
                                                    Delete
                                                </Button>
                                            </div>
                                        )}
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                )}
            </div>

            <AddExpenseModal
                isOpen={modalOpen || editingExpense !== null}
                onClose={() => {
                    setModalOpen(false);
                    setEditingExpense(null);
                }}
                onSuccess={() => {
                    setModalOpen(false);
                    setEditingExpense(null);
                    setReloadKey((key) => key + 1);
                    setToast({
                        message: editingExpense ? 'Expense updated successfully!' : 'Expense created successfully!',
                        type: 'success',
                    });
                }}
                onReload={() => setReloadKey((key) => key + 1)}
                expense={editingExpense ?? undefined}
                groupId={groupId}
            />
        </div>
    );
};

export { ExpensesTab };
