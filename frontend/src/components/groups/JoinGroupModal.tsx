import * as React from 'react';
import { Input } from '../ui/Input';
import { Button } from '../ui/Button';
import { Modal } from '../ui/Modal';
import { Toast } from '../ui/Toast';

interface JoinGroupModalProps {
    isOpen: boolean;
    onClose: () => void;
    onSuccess: (data: { inviteCode: string }) => void;
}

const JoinGroupModal: React.FC<JoinGroupModalProps> = ({
    isOpen,
    onClose,
    onSuccess,
}) => {
    const [form, setForm] = React.useState<{ inviteCode: string }>({ inviteCode: '' });
    const [errors, setErrors] = React.useState<Record<string, string>>({});
    const [loading, setLoading] = React.useState(false);
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);

    React.useEffect(() => {
        if (!isOpen) {
            setForm({ inviteCode: '' });
            setErrors({});
        }
    }, [isOpen]);

    const validate = (): boolean => {
        const newErrors: Record<string, string> = {};
        if (!form.inviteCode) newErrors.inviteCode = 'Invite code is required';
        else if (form.inviteCode.length !== 8) newErrors.inviteCode = 'Invite code must be 8 characters';
        setErrors(newErrors);
        return Object.keys(newErrors).length === 0;
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!validate()) return;
        setLoading(true);
        try {
            onSuccess({ inviteCode: form.inviteCode });
        } catch (err: any) {
            setToast({ message: err.message || 'Failed to join group', type: 'error' });
        } finally {
            setLoading(false);
        }
    };

    return (
        <Modal isOpen={isOpen} onClose={onClose} title="Join Group via Invite Code">
            {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}
            <form onSubmit={handleSubmit} className="space-y-4">
                <Input
                    label="Invite Code"
                    value={form.inviteCode}
                    onChange={(e) => setForm({ ...form, inviteCode: e.target.value })}
                    error={errors.inviteCode}
                    maxLength={8}
                />
                <p className="text-xs text-slate-500">Enter the 8-character invite code shared by the group admin.</p>
                <Button type="submit" variant="emerald" className="w-full" disabled={loading}>
                    {loading ? 'Joining...' : 'Join Group'}
                </Button>
            </form>
        </Modal>
    );
};

export { JoinGroupModal };