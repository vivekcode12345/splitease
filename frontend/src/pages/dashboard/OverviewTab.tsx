import * as React from 'react';
import { settlementsApi } from '../../api/settlements';
import type { BalanceResponse, CategorySummaryResponse } from '../../types';
import { Button } from '../../components/ui/Button';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer } from 'recharts';

interface OverviewTabProps {
    groupId: number;
}

const OverviewTab: React.FC<OverviewTabProps> = ({ groupId }) => {
    const [data, setData] = React.useState<{
        members: BalanceResponse[];
        categorySummary: CategorySummaryResponse[];
    } | null>(null);
    const [loading, setLoading] = React.useState(true);

    React.useEffect(() => {
        const load = async () => {
            try {
                const d = await settlementsApi.getBalances(groupId);
                setData(d);
            } catch (err: any) {
                console.error(err);
            } finally {
                setLoading(false);
            }
        };
        load();
    }, [groupId]);

    if (loading) return <div className="text-slate-500">Loading balances...</div>;
    if (!data) return null;

    const totalSpend = data.members.reduce(
        (sum, m) => sum + parseFloat(m.totalPaid),
        0
    );
    const currentUserNet = data.members[0]?.netBalance || '0.00';
    const isOwed = parseFloat(currentUserNet) > 0;

    const categoryData: { name: string; value: number }[] =
        data.categorySummary.map((c) => ({
            name: c.category,
            value: parseFloat(c.total),
        }));

    return (
        <div className="space-y-6">
            <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
                <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm">
                    <p className="text-sm font-medium text-slate-500">Total Group Spend</p>
                    <p className="text-2xl font-bold text-slate-900 mt-1">
                        ₹{totalSpend.toLocaleString()}
                    </p>
                </div>
                <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm">
                    <p className="text-sm font-medium text-slate-500">Your Net Balance</p>
                    <p className={`text-2xl font-bold mt-1 ${isOwed ? 'text-emerald-600' : 'text-rose-600'}`}>
                        {isOwed ? '+₹' : '-₹'}{Math.abs(parseFloat(currentUserNet)).toLocaleString()}
                    </p>
                </div>
                <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm">
                    <p className="text-sm font-medium text-slate-500">Members</p>
                    <p className="text-2xl font-bold text-slate-900 mt-1">
                        {data.members.length}
                    </p>
                </div>
                <div className="bg-white rounded-xl border border-slate-200 p-6 shadow-sm">
                    <p className="text-sm font-medium text-slate-500">Pending Settlements</p>
                    <p className="text-2xl font-bold text-slate-900 mt-1">
                        {data.members.filter(m => parseFloat(m.netBalance) !== 0).length}
                    </p>
                </div>
            </div>

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm">
                <div className="flex items-center justify-between p-6 border-b border-slate-100">
                    <h2 className="text-lg font-bold text-slate-900">Member Balances</h2>
                </div>
                <div className="divide-y divide-slate-100">
                    {data.members.map((m) => (
                        <div key={m.userId} className="flex items-center justify-between px-6 py-4">
                            <div className="flex items-center gap-3">
                                <div className="w-8 h-8 rounded-full bg-slate-200 flex items-center justify-center text-slate-600 text-sm font-medium">
                                    {m.name.charAt(0).toUpperCase()}
                                </div>
                                <div>
                                    <p className="text-sm font-medium text-slate-900">{m.name}</p>
                                    <p className="text-xs text-slate-500">
                                        Paid ₹{parseFloat(m.totalPaid).toLocaleString()} · Owes ₹{parseFloat(m.totalOwed).toLocaleString()}
                                    </p>
                                </div>
                            </div>
                            <div className={`text-sm font-bold ${parseFloat(m.netBalance) > 0 ? 'text-emerald-600' : parseFloat(m.netBalance) < 0 ? 'text-rose-600' : 'text-slate-500'}`}>
                                {parseFloat(m.netBalance) >= 0 ? '+' : ''}₹{Math.abs(parseFloat(m.netBalance)).toLocaleString()}
                            </div>
                        </div>
                    ))}
                </div>
            </div>

            <div className="bg-white rounded-xl border border-slate-200 shadow-sm">
                <div className="flex items-center justify-between p-6 border-b border-slate-100">
                    <h2 className="text-lg font-bold text-slate-900">Spending by Category</h2>
                </div>
                <div className="p-6">
                    <ResponsiveContainer width="100%" height={240}>
                        <BarChart data={categoryData}>
                            <XAxis dataKey="name" axisLine={false} tick={{ fontSize: 12, fill: '#64748B' }} />
                            <YAxis axisLine={false} tick={{ fontSize: 12, fill: '#64748B' }} hide />
                            <Tooltip />
                            <Bar dataKey="value" fill="#10B981" radius={[4, 4, 0, 0]} />
                        </BarChart>
                    </ResponsiveContainer>
                </div>
            </div>
        </div>
    );
};

export { OverviewTab };
