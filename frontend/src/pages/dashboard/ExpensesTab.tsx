import * as React from 'react';
import { expensesApi } from '../../api/expenses';
import type { ExpenseResponse } from '../../types';
import { Button } from '../../components/ui/Button';
import { Modal } from '../../components/ui/Modal';
import { Toast } from '../../components/ui/Toast';
import { Plus, ChevronDown, ChevronRight } from 'lucide-react';
import { AddExpenseModal } from '../../components/expenses/AddExpenseModal';

interface ExpensesTabProps {
    groupId: number;
}

const ExpensesTab: React.FC<ExpensesTabProps> = ({ groupId }) => {
    const [expenses, setExpenses] = React.useState<ExpenseResponse[]>([]);
    const [modalOpen, setModalOpen] = React.useState(false);
    const [loading, setLoading] = React.useState(false);
    const [expandedExpense, setExpandedExpense] = React.useState<number | null>(null);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);

    const loadData = async () => {
        setLoading && setLoading(true);        try {
            const data = await expensesApi.list(groupId);
            setExpenses(data);
        } catch (err: any) {
            setToast({ message: err.message || 'Failed to load expenses', type: 'error' });
        } finally {
            setLoading(false);
        }
    };

    React.useEffect(() => {
        loadData();
    }, [groupId]);

    const handleDelete = async (expenseId: number) => {
        if (!window.confirm('Delete this expense?')) return;
        try {
            await expensesApi.delete(groupId, expenseId);
            setToast({ message: 'Expense deleted', type: 'success' });
            loadData();
        } catch (err: any) {
            setToast({ message: err.message || 'Failed to delete', type: 'error' });
        }
    };

    return (
        <div className="space-y-6">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}

            <div className="flex items-center justify-between">
                <h2 className="text-xl font-bold text-slate-900">Recent Expenses</h2>
                <Button variant="emerald" onClick={() => setModalOpen(true)}>
                    <Plus size={18} /> Add Expense
                </Button>
            </div>

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
                {expenses.length === 0 ? (
                    <div className="p-8 text-center text-slate-500">
                        <p>No expenses yet.</p>
                    </div>
                ) : (
                    <table className="w-full text-left divide-y divide-slate-100">
                        <thead>
                            <tr className="bg-slate-50">
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase">Description</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase">Category</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase">Split Type</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase text-right">Amount</th>
                                <th className="px-6 py-3 text-xs font-medium text-slate-500 uppercase text-right">Actions</th>
                            </tr>
                        </thead>
                        <tbody>
                            {expenses.map((exp) => (
                                <tr key={exp.id} className="hover:bg-slate-50 transition-colors">
                                    <td className="px-6 py-4">
                                        <div className="flex items-center gap-3">
                                            <div className="text-slate-400 cursor-pointer hover:text-emerald-600" onClick={() => setExpandedExpense(expandedExpense === exp.id ? null : exp.id)}>
                                                {expandedExpense === exp.id ? <ChevronDown size={16} /> : <ChevronRight size={16} />}
                                            </div>
                                            <p className="font-medium text-slate-900">{exp.description}</p>
                                            <p className="text-xs text-slate-500">Paid by {exp.paidByName}</p>
                                        </div>
                                        {expandedExpense === exp.id && (
                                            <div className="mt-3 pt-3 border-t border-slate-100">
                                                <p className="text-xs text-slate-500 mb-2">Splits:</p>
                                                <ul className="space-y-1">
                                                    {exp.splits.map((s) => (
                                                        <li key={s.id} className="flex justify-between text-sm">
                                                            <span className="text-slate-600">{s.userName}</span>
                                                            <span className="font-medium">₹{parseFloat(s.owedAmount).toLocaleString()}</span>
                                                        </li>
                                                    ))}
                                                </ul>
                                            </div>
                                        )}
                                    </td>
                                    <td className="px-6 py-4">
                                        <span className="inline-flex items-center px-2 py-1 rounded-full text-xs font-medium bg-indigo-100 text-indigo-700">
                                            {exp.category}
                                        </span>
                                    </td>
                                    <td className="px-6 py-4">
                                        <span className="inline-flex items-center px-2 py-1 rounded-full text-xs font-medium bg-slate-100 text-slate-600">
                                            {exp.splitType}
                                        </span>
                                    </td>
                                    <td className="px-6 py-4 text-right font-medium text-slate-900">
                                        ₹{parseFloat(exp.totalAmount).toLocaleString()}
                                    </td>
                                    <td className="px-6 py-4 text-right">
                                        <Button variant="destructive" size="sm" onClick={() => handleDelete(exp.id)}>
                                            Delete
                                        </Button>
                                    </td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                )}
            </div>

            <AddExpenseModal
                isOpen={modalOpen}
                onClose={() => setModalOpen(false)}
                onSuccess={() => {
                    setModalOpen(false);
                    loadData();
                    setToast({ message: 'Expense created successfully!', type: 'success' });
                }}
                groupId={groupId}
            />
        </div>
    );
};

export { ExpensesTab };
