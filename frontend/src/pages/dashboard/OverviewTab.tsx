import * as React from "react";
import { settlementsApi } from "../../api/settlements";
import type { BalanceResponse, CategorySummaryResponse } from "../../types";
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
  Cell,
} from "recharts";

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

  if (loading) return <div className="text-muted">Loading balances...</div>;
  if (!data) return null;

  const totalSpend = data.members.reduce(
    (sum, m) => sum + parseFloat(m.totalPaid),
    0,
  );
  const currentUserNet = data.members[0]?.netBalance || "0.00";
  const netBalance = parseFloat(currentUserNet);
  const isOwed = netBalance > 0;
  const isOwing = netBalance < 0;
  const balanceTone = isOwing
    ? "border-negative-border bg-negative-soft text-negative"
    : "border-positive-border bg-positive-soft text-positive";

  const categoryData: { name: string; value: number }[] =
    data.categorySummary.map((c) => ({
      name: c.category,
      value: parseFloat(c.total),
    }));
  const chartColors = ["#0F172A", "#059669", "#E11D48", "#64748B"];

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="rounded-2xl border border-border bg-surface p-6 shadow-card">
          <p className="text-sm font-medium text-muted">
            Total Group Spend
          </p>
          <p className="mt-1 text-2xl font-bold text-brand tabular-nums">
            ₹{totalSpend.toLocaleString()}
          </p>
        </div>
        <div className="rounded-2xl border border-border bg-surface p-6 shadow-card">
          <p className="text-sm font-medium text-muted">Your Net Balance</p>
          <p
            className={`mt-2 inline-flex rounded-full border px-3 py-1 text-2xl font-bold tabular-nums ${balanceTone}`}
          >
            {isOwed ? "+₹" : isOwing ? "-₹" : "₹"}
            {Math.abs(netBalance).toLocaleString()}
          </p>
        </div>
        <div className="rounded-2xl border border-border bg-surface p-6 shadow-card">
          <p className="text-sm font-medium text-muted">Members</p>
          <p className="mt-1 text-2xl font-bold text-brand tabular-nums">
            {data.members.length}
          </p>
        </div>
        <div className="rounded-2xl border border-border bg-surface p-6 shadow-card">
          <p className="text-sm font-medium text-muted">
            Pending Settlements
          </p>
          <p className="mt-1 text-2xl font-bold text-brand tabular-nums">
            {data.members.filter((m) => parseFloat(m.netBalance) !== 0).length}
          </p>
        </div>
      </div>

      <div className="rounded-2xl border border-border bg-surface shadow-card">
        <div className="flex items-center justify-between border-b border-border p-6">
          <h2 className="text-lg font-bold text-brand">Member Balances</h2>
        </div>
        <div className="divide-y divide-border">
          {data.members.map((m) => (
            <div
              key={m.userId}
              className="flex items-center justify-between px-6 py-4"
            >
              <div className="flex items-center gap-3">
                <div className="flex h-8 w-8 items-center justify-center rounded-full bg-slate-100 text-sm font-medium text-muted">
                  {m.name.charAt(0).toUpperCase()}
                </div>
                <div>
                  <p className="text-sm font-medium text-brand">{m.name}</p>
                  <p className="text-xs text-muted tabular-nums">
                    Paid ₹{parseFloat(m.totalPaid).toLocaleString()} · Owes ₹
                    {parseFloat(m.totalOwed).toLocaleString()}
                  </p>
                </div>
              </div>
              <div
                className={`inline-flex rounded-full border px-3 py-1 text-sm font-bold tabular-nums ${
                  parseFloat(m.netBalance) < 0
                    ? "border-negative-border bg-negative-soft text-negative"
                    : "border-positive-border bg-positive-soft text-positive"
                }`}
              >
                {parseFloat(m.netBalance) >= 0 ? "+" : ""}₹
                {Math.abs(parseFloat(m.netBalance)).toLocaleString()}
              </div>
            </div>
          ))}
        </div>
      </div>

      <div className="rounded-2xl border border-border bg-surface shadow-card">
        <div className="flex items-center justify-between border-b border-border p-6">
          <h2 className="text-lg font-bold text-brand">
            Spending by Category
          </h2>
        </div>
        <div className="p-6">
          <ResponsiveContainer width="100%" height={240}>
            <BarChart data={categoryData}>
              <XAxis
                dataKey="name"
                axisLine={false}
                tick={{ fontSize: 12, fill: "#64748B" }}
              />
              <YAxis
                axisLine={false}
                tick={{ fontSize: 12, fill: "#64748B" }}
                hide
              />
              <Tooltip
                formatter={(value) => [
                  `₹${Number(value).toLocaleString()}`,
                  "Spend",
                ]}
                contentStyle={{
                  backgroundColor: "#FFFFFF",
                  border: "1px solid #E2E8F0",
                  borderRadius: "12px",
                  boxShadow: "0 1px 3px rgba(15, 23, 42, 0.04)",
                }}
                labelStyle={{ color: "#64748B" }}
              />
              <Bar dataKey="value" radius={[4, 4, 0, 0]}>
                {categoryData.map((category, index) => (
                  <Cell
                    key={category.name}
                    fill={chartColors[index % chartColors.length]}
                  />
                ))}
              </Bar>
            </BarChart>
          </ResponsiveContainer>
        </div>
      </div>
    </div>
  );
};

export { OverviewTab };
