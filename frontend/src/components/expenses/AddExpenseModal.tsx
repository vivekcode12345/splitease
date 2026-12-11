import * as React from 'react';
import { expensesApi } from '../../api/expenses';
import type { CreateExpenseRequest, CreateExpenseSplitRequest } from '../../types';
import { Input } from '../ui/Input';
import { Button } from '../ui/Button';
import { Modal } from '../ui/Modal';
import { Toast } from '../ui/Toast';

interface AddExpenseModalProps {
    isOpen: boolean;
    onClose: () => void;
    groupId: number;
    onSuccess: (data: {
        description: string;
        totalAmount: number;
        splitType: 'EQUAL' | 'EXACT' | 'PERCENTAGE';
        category: string;
        paidBy: number;
        splits: CreateExpenseSplitRequest[];
    }) => void;
}

const SplitTypeLabels: Record<string, string> = {
    EQUAL: 'Equal Split',
    EXACT: 'Exact Amounts',
    PERCENTAGE: 'Percentage Split',
};

const AddExpenseModal: React.FC<AddExpenseModalProps> = ({
    isOpen,
    onClose,
    onSuccess,
}) => {
    const [splitType, setSplitType] = React.useState<'EQUAL' | 'EXACT' | 'PERCENTAGE'>('EQUAL');
    const [selectedParticipants, setSelectedParticipants] = React.useState<Set<number>>(new Set());
    const [splits, setSplits] = React.useState<CreateExpenseSplitRequest[]>([]);
    const [form, setForm] = React.useState<{
        description: string;
        totalAmount: number;
        category: string;
        paidBy: number;
    }>({ description: '', totalAmount: 0, category: 'Food', paidBy: 0 });
    const [errors, setErrors] = React.useState<Record<string, string>>({});
    const [loading, setLoading] = React.useState(false);
    const [members, setMembers] = React.useState<{ id: number; name: string }[]>([]);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);

    React.useEffect(() => {
        if (!isOpen) {
            setForm({ description: '', totalAmount: 0, category: 'Food', paidBy: 0 });
            setSelectedParticipants(new Set());
            setSplits([]);
            setErrors({});
            setSplitType('EQUAL');
            if (onClose) onClose();
        }
    }, [isOpen]);

    const updateSplitsForEqual = () => {
        const ids = Array.from(selectedParticipants);
        if (ids.length === 0 || !form.totalAmount) {
            setSplits([]);
            return;
        }
        const total = form.totalAmount;
        const share = total / ids.length;
        setSplits(
            ids.map((id) => ({
                userId: id,
                owedAmount: Number(share.toFixed(2)),
            }))
        );
    };

    const handleSplitTypeChange = (type: 'EQUAL' | 'EXACT' | 'PERCENTAGE') => {
        setSplitType(type);
        if (type === 'EQUAL') {
            updateSplitsForEqual();
        } else {
            setSplits(
                Array.from(selectedParticipants).map((id) => ({
                    userId: id,
                    owedAmount: type === 'EXACT' ? Number('') : undefined,
                    percentage: type === 'PERCENTAGE' ? Number('0') : undefined,
                }))
            );
        }
    };

    const toggleParticipant = (userId: number) => {
        setSelectedParticipants((prev) => {
            const next = new Set(prev);
            if (next.has(userId)) next.delete(userId);
            else next.add(userId);
            return next;
        });
        if (splitType === 'EQUAL') updateSplitsForEqual();
    };

    const validateForm = (): boolean => {
        const newErrors: Record<string, string> = {};
        if (!form.description) newErrors.description = 'Description is required';
        if (form.totalAmount <= 0) newErrors.totalAmount = 'Amount must be greater than 0';
        if (!form.category) newErrors.category = 'Category is required';
        if (!form.paidBy) newErrors.paidBy = 'Payer is required';
        if (splits.length === 0) newErrors.splits = 'At least one participant required';

        if (splitType === 'EXACT') {
            const sum = splits.reduce((acc, s) => acc + Number(s.owedAmount || 0), 0);
            const total = form.totalAmount;
            if (Math.abs(sum - total) > 0.01) {
                newErrors.splits = `Split amounts must total ₹${total.toFixed(2)} (current: ₹${sum.toFixed(2)})`;
            }
        }

        if (splitType === 'PERCENTAGE') {
            const sum = splits.reduce((acc, s) => acc + Number(s.percentage || 0), 0);
            if (Math.abs(sum - 100) > 0.01) {
                newErrors.splits = `Percentages must total 100% (current: ${sum.toFixed(2)}%)`;
            }
        }

        setErrors(newErrors);
        return Object.keys(newErrors).length === 0;
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!validateForm()) return;

        setLoading(true);
        try {
            const request: CreateExpenseRequest = {
                description: form.description,
                totalAmount: form.totalAmount,
                splitType,
                category: form.category,
                paidById: form.paidBy,
                splits: splits.map((s) => ({
                    userId: s.userId,
                    owedAmount:
                        splitType === 'EXACT' ? s.owedAmount : undefined,
                    percentage:
                        splitType === 'PERCENTAGE' ? s.percentage : undefined,
                })),
            };
            await expensesApi.create(request);
            onSuccess?.({
                description: form.description,
                totalAmount: form.totalAmount,
                splitType,
                category: form.category,
                paidBy: form.paidBy,
                splits: splits.map((s) => ({
                    userId: s.userId,
                    owedAmount: splitType === 'EXACT' ? s.owedAmount : undefined,
                    percentage: splitType === 'PERCENTAGE' ? s.percentage : undefined,
                }))
            })
        } catch (err: any) {
            setToast({
                message: err.message || 'Failed to create expense',
                type: 'error',
            });
        } finally {
            setLoading(false);
        }
    };
}

export { AddExpenseModal };