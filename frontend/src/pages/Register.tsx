import * as React from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { authApi } from '../api/auth';
import { Input } from '../components/ui/Input';
import { Button } from '../components/ui/Button';
import { Toast } from '../components/ui/Toast';
import { Mail, Lock, User as UserIcon, ArrowRight } from 'lucide-react';

const Register: React.FC = () => {
    const navigate = useNavigate();
    const { register } = useAuth();
    const [form, setForm] = React.useState<{ name: string; email: string; password: string }>({
        name: '',
        email: '',
        password: '',
    });
    const [errors, setErrors] = React.useState<Record<string, string>>({});
    const [toast, setToast] = React.useState<{ message: string; type: 'error' | 'success' } | null>(null);
    const [loading, setLoading] = React.useState(false);

    const validate = (): boolean => {
        const newErrors: Record<string, string> = {};
        if (!form.name) newErrors.name = 'Name is required';
        if (!form.email) newErrors.email = 'Email is required';
        else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) newErrors.email = 'Invalid email format';
        if (!form.password) newErrors.password = 'Password is required';
        else if (form.password.length < 8) newErrors.password = 'Password must be at least 8 characters';
        setErrors(newErrors);
        return Object.keys(newErrors).length === 0;
    };

    const handleSubmit = async (e: React.FormEvent) => {
        e.preventDefault();
        if (!validate()) return;

        setLoading(true);
        try {
            const res = await authApi.register(form);
            register(res.token, res.user);
            setToast({ message: 'Account created successfully!', type: 'success' });
            setTimeout(() => navigate('/dashboard'), 800);
        } catch (err: any) {
            setToast({ message: err.message || 'Registration failed', type: 'error' });
        } finally {
            setLoading(false);
        }
    };

    const handleLogin = () => navigate('/login');

    return (
        <div className="min-h-screen flex items-center justify-center bg-slate-50 px-4">
            <div className="max-w-md w-full">
                {toast && <Toast message={toast.message} type={toast.type} onClose={() => setToast(null)} />}

                <div className="bg-white rounded-xl border border-slate-200 shadow-sm p-8">
                    <div className="text-center mb-8">
                        <div className="w-12 h-12 bg-emerald-600 rounded-lg flex items-center justify-center mx-auto mb-3">
                            <span className="text-white font-bold text-lg">S</span>
                        </div>
                        <h1 className="text-2xl font-bold text-slate-900">Create account</h1>
                        <p className="text-slate-500 mt-1">Join SplitEase to track shared expenses</p>
                    </div>

                    <form onSubmit={handleSubmit} className="space-y-4">
                        <Input
                            label="Full Name"
                            type="text"
                            placeholder="John Doe"
                            value={form.name}
                            onChange={(e) => setForm({ ...form, name: e.target.value })}
                            error={errors.name}
                        />
                        <Input
                            label="Email"
                            type="email"
                            placeholder="name@company.com"
                            value={form.email}
                            onChange={(e) => setForm({ ...form, email: e.target.value })}
                            error={errors.email}
                        />
                        <Input
                            label="Password"
                            type="password"
                            placeholder="••••••••"
                            value={form.password}
                            onChange={(e) => setForm({ ...form, password: e.target.value })}
                            error={errors.password}
                        />

                        <Button
                            type="submit"
                            variant="emerald"
                            className="w-full"
                            disabled={loading}
                        >
                            {loading ? 'Creating account...' : 'Create account'}
                        </Button>
                    </form>

                    <p className="mt-6 text-center text-sm text-slate-600">
                        Already have an account?{' '}
                        <Link to="/login" className="text-emerald-600 hover:text-emerald-500 font-medium">
                            Sign in
                        </Link>
                    </p>
                </div>
            </div>
        </div>
    );
};

export default Register;