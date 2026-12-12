import * as React from 'react';
import { expensesApi } from '../../api/expenses';
import { groupsApi } from '../../api/groups';
import type { CreateExpenseRequest, ExpenseResponse, SplitType } from '../../types';
import { Input } from '../ui/Input';
import { Button } from '../ui/Button';
import { Modal } from '../ui/Modal';
import { Toast } from '../ui/Toast';
import { getErrorCode, getErrorMessage } from '../../api/getErrorMessage';
import { usePendingIdempotencyKey } from '../../hooks/usePendingIdempotencyKey';

interface AddExpenseModalProps {
    isOpen: boolean;
    onClose: () => void;
    groupId: number;
    onSuccess: () => void;
    expense?: ExpenseResponse;
    onReload?: () => void;
}

const SplitTypeLabels: Record<SplitType, string> = {
    EQUAL: 'Equal Split',
    EXACT: 'Exact Amounts',
    PERCENTAGE: 'Percentage Split',
};

const AddExpenseModal: React.FC<AddExpenseModalProps> = ({
    isOpen,
    onClose,
    groupId,
    onSuccess,
    expense,
    onReload,
}) => {
    return (
        <Modal isOpen={isOpen} onClose={onClose} title={expense ? 'Edit Expense' : 'Add Expense'}>
            {isOpen && (
                <AddExpenseForm
                    key={expense ? `${groupId}:edit:${expense.id}:${expense.version}` : `${groupId}:new`}
                    onClose={onClose}
                    groupId={groupId}
                    onSuccess={onSuccess}
                    expense={expense}
                    onReload={onReload}
                />
            )}
        </Modal>
    );
};

const AddExpenseForm: React.FC<Omit<AddExpenseModalProps, 'isOpen'>> = ({
    onClose,
    groupId,
    onSuccess,
    expense,
    onReload,
}) => {
    const [splitType, setSplitType] = React.useState<SplitType>(expense?.splitType ?? 'EQUAL');
    const [selectedParticipants, setSelectedParticipants] = React.useState<Set<number>>(
        () => new Set(expense?.splits.map((split) => split.userId) ?? []),
    );
    const [splitValues, setSplitValues] = React.useState<Record<number, string>>(() =>
        Object.fromEntries((expense?.splits ?? []).map((split) => [
            split.userId,
            expense?.splitType === 'EXACT' ? split.owedAmount : split.percentage ?? '0',
        ])),
    );
    const [form, setForm] = React.useState(() => ({
        description: expense?.description ?? '',
        totalAmount: expense?.totalAmount ?? '',
        category: expense?.category ?? 'Food',
        paidBy: expense?.paidBy ?? 0,
    }));
    const [errors, setErrors] = React.useState<Record<string, string>>({});
    const [loading, setLoading] = React.useState(false);
    const [loadingMembers, setLoadingMembers] = React.useState(true);
    const [members, setMembers] = React.useState<{ id: number; name: string }[]>([]);
    const [toast, setToast] = React.useState<{
        message: string;
        type: 'error' | 'success';
        action?: { label: string; onClick: () => void };
    } | null>(null);
    const pendingIdempotencyKey = usePendingIdempotencyKey();

    React.useEffect(() => {
        let active = true;
        const loadMembers = async () => {
            try {
                const group = await groupsApi.get(groupId);
                const loadedMembers = (group.members ?? []).map((member) => ({
                    id: member.userId,
                    name: member.name,
                }));
                if (!active) return;

                setMembers(loadedMembers);
                const participantIds = expense
                    ? expense.splits.map((split) => split.userId)
                    : loadedMembers.map((member) => member.id);
                setSelectedParticipants(new Set(participantIds));
                setSplitValues(Object.fromEntries(loadedMembers.map((member) => {
                    const split = expense?.splits.find((item) => item.userId === member.id);
                    const value = expense?.splitType === 'EXACT'
                        ? split?.owedAmount
                        : expense?.splitType === 'PERCENTAGE'
                            ? split?.percentage
                            : null;
                    return [member.id, value ?? '0'];
                })));
                setForm((current) => ({
                    ...current,
                    paidBy: expense?.paidBy ?? loadedMembers[0]?.id ?? 0,
                }));
            } catch (error) {
                if (active) {
                    setToast({
                        message: getErrorMessage(error),
                        type: 'error',
                    });
                }
            } finally {
                if (active) setLoadingMembers(false);
            }
        };

        void loadMembers();
        return () => {
            active = false;
        };
    }, [groupId, expense]);

    const handleSplitTypeChange = (type: SplitType) => {
        setSplitType(type);
        setSplitValues((current) => {
            const next = { ...current };
            for (const userId of selectedParticipants) {
                next[userId] = '0';
            }
            return next;
        });
    };

    const toggleParticipant = (userId: number, selected: boolean) => {
        setSelectedParticipants((current) => {
            const next = new Set(current);
            if (selected) next.add(userId);
            else next.delete(userId);
            return next;
        });
        setSplitValues((current) => {
            const next = { ...current };
            if (selected) next[userId] = '0';
            else delete next[userId];
            return next;
        });
    };

    const validateForm = (): boolean => {
        const newErrors: Record<string, string> = {};
        const totalAmount = Number(form.totalAmount);
        const participantIds = Array.from(selectedParticipants);

        if (!form.description.trim()) newErrors.description = 'Description is required';
        if (!Number.isFinite(totalAmount) || totalAmount <= 0) {
            newErrors.totalAmount = 'Amount must be greater than 0';
        }
        if (!form.category.trim()) newErrors.category = 'Category is required';
        if (!form.paidBy) newErrors.paidBy = 'Payer is required';
        if (participantIds.length === 0) newErrors.splits = 'At least one participant is required';

        if (splitType === 'EXACT' && participantIds.length > 0) {
            const amounts = participantIds.map((id) => Number(splitValues[id] ?? ''));
            if (amounts.some((amount) => !Number.isFinite(amount) || amount < 0)) {
                newErrors.splits = 'Enter a valid non-negative amount for each participant';
            } else {
                const sumInCents = amounts.reduce((sum, amount) => sum + Math.round(amount * 100), 0);
                if (sumInCents !== Math.round(totalAmount * 100)) {
                    newErrors.splits = `Split amounts must total ₹${totalAmount.toFixed(2)}`;
                }
            }
        }

        if (splitType === 'PERCENTAGE' && participantIds.length > 0) {
            const percentages = participantIds.map((id) => Number(splitValues[id] ?? ''));
            if (percentages.some((percentage) => !Number.isFinite(percentage) || percentage < 0 || percentage > 100)) {
                newErrors.splits = 'Enter a percentage from 0 to 100 for each participant';
            } else {
                const sumInHundredths = percentages.reduce(
                    (sum, percentage) => sum + Math.round(percentage * 100),
                    0,
                );
                if (sumInHundredths !== 10000) {
                    newErrors.splits = 'Percentages must total 100%';
                }
            }
        }

        setErrors(newErrors);
        return Object.keys(newErrors).length === 0;
    };

    const handleSubmit = async (event: React.FormEvent) => {
        event.preventDefault();
        if (!validateForm()) return;

        setLoading(true);
        try {
            const splits = Array.from(selectedParticipants).map((userId) => ({
                userId,
                ...(splitType === 'EXACT' && { owedAmount: Number(splitValues[userId]) }),
                ...(splitType === 'PERCENTAGE' && { percentage: Number(splitValues[userId]) }),
            }));
            const request: CreateExpenseRequest = {
                description: form.description.trim(),
                totalAmount: Number(form.totalAmount),
                splitType,
                category: form.category.trim(),
                paidBy: form.paidBy,
                splits,
            };

            if (expense) {
                await expensesApi.update(groupId, expense.id, {
                    ...request,
                    version: expense.version,
                });
            } else {
                await expensesApi.create(
                    groupId,
                    request,
                    pendingIdempotencyKey.keyFor(request),
                );
            }
            pendingIdempotencyKey.clear();
            onSuccess();
        } catch (error: unknown) {
            setToast({
                message: getErrorMessage(error),
                type: 'error',
                ...(expense && getErrorCode(error) === 'EXPENSE_VERSION_CONFLICT'
                    ? {
                        action: {
                            label: 'Reload',
                            onClick: () => {
                                pendingIdempotencyKey.clear();
                                onClose();
                                onReload?.();
                            },
                        },
                    }
                    : {}),
            });
        } finally {
            setLoading(false);
        }
    };

    return (
        <>
            {toast && (
                <Toast
                    message={toast.message}
                    type={toast.type}
                    onClose={() => setToast(null)}
                    action={toast.action}
                />
            )}
            <form onSubmit={handleSubmit} className="space-y-3">
                <Input
                    label="Description"
                    value={form.description}
                    onChange={(event) => setForm({ ...form, description: event.target.value })}
                    error={errors.description}
                    maxLength={255}
                />
                <Input
                    label="Total Amount (₹)"
                    type="number"
                    min="0.01"
                    step="0.01"
                    value={form.totalAmount}
                    onChange={(event) => setForm({ ...form, totalAmount: event.target.value })}
                    error={errors.totalAmount}
                    className="tabular-nums"
                />
                <Input
                    label="Category"
                    value={form.category}
                    onChange={(event) => setForm({ ...form, category: event.target.value })}
                    error={errors.category}
                    maxLength={50}
                />

                <div>
                    <label className="mb-1 block text-sm font-medium text-muted" htmlFor="expense-payer">
                        Paid by
                    </label>
                    <select
                        id="expense-payer"
                        value={form.paidBy || ''}
                        onChange={(event) => setForm({ ...form, paidBy: Number(event.target.value) })}
                        className="h-10 w-full rounded-md border border-border bg-surface px-3 text-sm text-brand focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20"
                        disabled={loadingMembers || members.length === 0}
                    >
                        <option value="" disabled>Select a payer</option>
                        {members.map((member) => (
                            <option key={member.id} value={member.id}>{member.name}</option>
                        ))}
                    </select>
                    {errors.paidBy && <p className="mt-1 text-xs text-negative">{errors.paidBy}</p>}
                </div>

                <div>
                    <label className="mb-1 block text-sm font-medium text-muted" htmlFor="expense-split-type">
                        Split type
                    </label>
                    <select
                        id="expense-split-type"
                        value={splitType}
                        onChange={(event) => {
                            const value = event.target.value;
                            if (value === 'EQUAL' || value === 'EXACT' || value === 'PERCENTAGE') {
                                handleSplitTypeChange(value);
                            }
                        }}
                        className="h-10 w-full rounded-md border border-border bg-surface px-3 text-sm text-brand focus:border-brand focus:outline-none focus:ring-2 focus:ring-brand/20"
                    >
                        {Object.entries(SplitTypeLabels).map(([value, label]) => (
                            <option key={value} value={value}>{label}</option>
                        ))}
                    </select>
                </div>

                <fieldset className="space-y-2">
                    <legend className="mb-1 text-sm font-medium text-muted">Split with</legend>
                    {loadingMembers ? (
                        <p className="text-sm text-muted">Loading group members...</p>
                    ) : members.length === 0 ? (
                        <p className="text-sm text-muted">No group members available.</p>
                    ) : (
                        <div className="max-h-40 space-y-3 overflow-y-auto">
                            {members.map((member) => {
                                const selected = selectedParticipants.has(member.id);
                                return (
                                    <div key={member.id} className="rounded-xl border border-border bg-surface p-3">
                                        <label className="flex items-center gap-2 text-sm text-brand">
                                            <input
                                                type="checkbox"
                                                checked={selected}
                                                onChange={(event) => toggleParticipant(member.id, event.target.checked)}
                                                className="accent-brand"
                                            />
                                            {member.name}
                                        </label>
                                        {selected && splitType !== 'EQUAL' && (
                                            <Input
                                                label={splitType === 'EXACT' ? 'Amount owed (₹)' : 'Percentage (%)'}
                                                type="number"
                                                min="0"
                                                max={splitType === 'PERCENTAGE' ? '100' : undefined}
                                                step="0.01"
                                                value={splitValues[member.id] ?? '0'}
                                                className="tabular-nums"
                                                onChange={(event) => setSplitValues({
                                                    ...splitValues,
                                                    [member.id]: event.target.value,
                                                })}
                                            />
                                        )}
                                    </div>
                                );
                            })}
                        </div>
                    )}
                    {errors.splits && <p className="text-xs text-negative">{errors.splits}</p>}
                </fieldset>

                <div className="flex justify-end gap-2 pt-2">
                    <Button type="button" variant="outline" onClick={onClose}>
                        Cancel
                    </Button>
                    <Button
                        type="submit"
                        variant="default"
                        disabled={loading || loadingMembers || members.length === 0}
                    >
                        {loading ? 'Saving...' : expense ? 'Save Changes' : 'Create Expense'}
                    </Button>
                </div>
            </form>
        </>
    );
};

export { AddExpenseModal };
