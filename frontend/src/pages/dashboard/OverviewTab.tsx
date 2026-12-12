import * as React from "react";
import { settlementsApi } from "../../api/settlements";
import type { BalanceResponse, CategorySummaryResponse } from "../../types";
import {
  CheckCircle2,
  Scale,
  TrendingUp,
  Users,
  Wallet,
} from "lucide-react";

interface OverviewTabProps {
  groupId: number;
  currentUserId: number;
  refreshKey: number;
}

const OverviewTab: React.FC<OverviewTabProps> = ({
  groupId,
  currentUserId,
  refreshKey,
}) => {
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
  }, [groupId, refreshKey]);

  if (loading) return <div className="text-muted">Loading balances...</div>;
  if (!data) return null;

  const totalSpend = data.members.reduce(
    (sum, m) => sum + parseFloat(m.totalPaid),
    0,
  );
  const currentUserNet =
    data.members.find((member) => member.userId === currentUserId)?.netBalance ??
    "0.00";
  const netBalance = parseFloat(currentUserNet);
  const isOwed = netBalance > 0;
  const isOwing = netBalance < 0;

  const categoryData: { name: string; value: number }[] =
    data.categorySummary.map((c) => ({
      name: c.category,
      value: parseFloat(c.total),
    }));
  const netBalanceCaption = isOwed
    ? `You are owed ₹${Math.abs(netBalance).toLocaleString()}`
    : isOwing
      ? `You owe ₹${Math.abs(netBalance).toLocaleString()}`
      : "You are settled up";
  const pendingMemberCount = data.members.filter(
    (member) => parseFloat(member.netBalance) !== 0,
  ).length;
  const kpis = [
    {
      label: "Total Group Spend",
      value: `₹${totalSpend.toLocaleString()}`,
      caption: "Across all split expenses",
      icon: Wallet,
      iconTone: "bg-slate-100 text-brand",
      valueTone: "text-brand",
    },
    {
      label: "Your Net Balance",
      value: `${isOwed ? "+" : isOwing ? "-" : ""}₹${Math.abs(netBalance).toLocaleString()}`,
      caption: netBalanceCaption,
      icon: isOwing ? Scale : TrendingUp,
      iconTone: isOwing
        ? "bg-negative-soft text-negative"
        : "bg-positive-soft text-positive",
      valueTone: isOwing
        ? "text-negative"
        : isOwed
          ? "text-positive"
          : "text-brand",
    },
    {
      label: "Members",
      value: `${data.members.length}`,
      caption: "Active participants",
      icon: Users,
      iconTone: "bg-slate-100 text-brand",
      valueTone: "text-brand",
    },
    {
      label: "Pending Settlements",
      value: `${pendingMemberCount}`,
      caption: pendingMemberCount > 0 ? "Simplification ready" : "All balances settled",
      icon: CheckCircle2,
      iconTone: "bg-positive-soft text-positive",
      valueTone: "text-brand",
    },
  ];

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
        {kpis.map(({ label, value, caption, icon: Icon, iconTone, valueTone }) => (
          <div
            key={label}
            className="rounded-2xl border border-border bg-surface p-5 shadow-card"
          >
            <div className="flex items-start justify-between gap-3">
              <p className="text-sm font-medium text-muted">{label}</p>
              <span className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${iconTone}`}>
                <Icon size={18} />
              </span>
            </div>
            <p className={`mt-4 text-2xl font-bold tracking-tight tabular-nums ${valueTone}`}>
              {value}
            </p>
            <p className="mt-1 text-xs text-muted">{caption}</p>
          </div>
        ))}
      </div>

      <div className="rounded-2xl border border-border bg-surface shadow-card">
        <div className="flex items-center justify-between border-b border-border px-6 py-5">
          <div>
            <h2 className="text-lg font-bold text-brand">Member Balances</h2>
            <p className="mt-1 text-sm text-muted">Net contribution vs. share</p>
          </div>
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
              {(() => {
                const memberNet = parseFloat(m.netBalance);
                const amount = `₹${Math.abs(memberNet).toLocaleString()}`;
                const status = memberNet > 0
                  ? { label: `Gets back ${amount}`, tone: "border-positive-border bg-positive-soft text-positive" }
                  : memberNet < 0
                    ? { label: `Owes ${amount}`, tone: "border-negative-border bg-negative-soft text-negative" }
                    : { label: "Settled", tone: "border-positive-border bg-positive-soft text-positive" };
                return (
                  <span className={`inline-flex rounded-full border px-3 py-1 text-xs font-semibold tabular-nums ${status.tone}`}>
                    {status.label}
                  </span>
                );
              })()}
            </div>
          ))}
        </div>
      </div>

      <div className="rounded-2xl border border-border bg-surface shadow-card">
        <div className="flex items-center justify-between border-b border-border px-6 py-5">
          <div>
            <h2 className="text-lg font-bold text-brand">Spending by Category</h2>
            <p className="mt-1 text-sm text-muted">A breakdown of group expenses</p>
          </div>
        </div>
        <div className="max-h-64 space-y-5 overflow-y-auto p-6">
          {categoryData.length === 0 ? (
            <p className="py-8 text-center text-sm text-muted">
              No category spending to show yet.
            </p>
          ) : (
            categoryData.map(({ name, value }, index) => {
              const share = totalSpend > 0 ? (value / totalSpend) * 100 : 0;
              const barTones = ["bg-brand", "bg-positive", "bg-negative", "bg-slate-500"];
              return (
                <div key={name}>
                  <div className="mb-2 flex items-center justify-between gap-4">
                    <span className="truncate text-sm font-medium text-brand">{name}</span>
                    <div className="flex shrink-0 items-center gap-3 text-sm">
                      <span className="font-semibold text-brand tabular-nums">
                        ₹{value.toLocaleString()}
                      </span>
                      <span className="w-12 text-right text-xs text-muted tabular-nums">
                        {share.toFixed(1)}%
                      </span>
                    </div>
                  </div>
                  <div
                    role="progressbar"
                    aria-label={`${name} share of spending`}
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-valuenow={Number(share.toFixed(1))}
                    className="h-2 overflow-hidden rounded-full bg-slate-100"
                  >
                    <div
                      className={`h-full rounded-full transition-[width] duration-300 ${barTones[index % barTones.length]}`}
                      style={{ width: `${share}%` }}
                    />
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};

export { OverviewTab };
