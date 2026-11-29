import * as React from 'react';
import { Input } from '../ui/Input';
import { Button } from '../ui/Button';
import { Modal } from '../ui/Modal';
import { Toast } from '../ui/Toast';

interface CreateGroupModalProps {
    isOpen: boolean;
    onClose: () => void;
    onSuccess: (data: { name: string; description?: string }) => void;
}

const CreateGroupModal: React.FC<CreateGroupModalProps> = ({
    isOpen,
    onClose,
    onSuccess,
}) => {
    const [form, setForm] = React.useState<{ name: string; description: string }>({
        name: '',
        description: '',
    });
    const [errors, setErrors] = React.useState<Record<string, string>>({});
    const [loading, setLoading] = React.useState(false);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);

    React.useEffect(() => {
        if (!isOpen) {
            setForm({ name: '', description: '' });
            setErrors({});
        }
    }, [isOpen]);

    const validate = (): boolean => {
        const newErrors: Record<string, string> = {};
        if (!form.name) newErrors.name = 'Group name is required';
        setErrors(newErrors);
        return Object.keys(newErrors).length === 0;
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!validate()) return;
        setLoading(true);
        try {
            onSuccess({ name: form.name, description: form.description || undefined });
        } catch (err: any) {
            setToast({ message: err.message || 'Failed to create group', type: 'error' });
        } finally {
            setLoading(false);
        }
    };

    return (
        <Modal isOpen={isOpen} onClose={onClose} title="Create Group">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}
            <form onSubmit={handleSubmit} className="space-y-4">
                <Input
                    label="Group Name"
                    value={form.name}
                    onChange={(e) => setForm({ ...form, name: e.target.value })}
                    error={errors.name}
                />
                <Input
                    label="Description (optional)"
                    value={form.description}
                    onChange={(e) => setForm({ ...form, description: e.target.value })}
                />
                <Button type="submit" variant="emerald" className="w-full" disabled={loading}>
                    {loading ? 'Creating...' : 'Create Group'}
                </Button>
            </form>
        </Modal>
    );
};

export { CreateGroupModal };