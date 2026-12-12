import * as React from "react";
import { ChevronDown, ChevronRight, Download, Plus } from "lucide-react";
import { expensesApi } from "../../api/expenses";
import { getErrorMessage } from "../../api/getErrorMessage";
import type {
  ExpenseFilters,
  ExpenseResponse,
  GroupRole,
  PageEnvelope,
} from "../../types";
import { AddExpenseModal } from "../../components/expenses/AddExpenseModal";
import { Button } from "../../components/ui/Button";
import { Toast } from "../../components/ui/Toast";

interface ExpensesTabProps {
  groupId: number;
  refreshKey: number;
  currentUserId: number;
  userRole: GroupRole;
}

const PAGE_SIZE = 20;

const ExpensesTab: React.FC<ExpensesTabProps> = ({
  groupId,
  refreshKey,
  currentUserId,
  userRole,
}) => {
  const [pageData, setPageData] =
    React.useState<PageEnvelope<ExpenseResponse> | null>(null);
  const [page, setPage] = React.useState(0);
  const [search, setSearch] = React.useState("");
  const [debouncedSearch, setDebouncedSearch] = React.useState("");
  const [category, setCategory] = React.useState("");
  const [from, setFrom] = React.useState("");
  const [to, setTo] = React.useState("");
  const [sort, setSort] = React.useState("createdAt,desc");
  const [modalOpen, setModalOpen] = React.useState(false);
  const [editingExpense, setEditingExpense] =
    React.useState<ExpenseResponse | null>(null);
  const [reloadKey, setReloadKey] = React.useState(0);
  const [requestKey, setRequestKey] = React.useState<string | null>(null);
  const [expandedExpense, setExpandedExpense] = React.useState<number | null>(
    null,
  );
  const [exporting, setExporting] = React.useState(false);
  const [toast, setToast] = React.useState<{
    message: string;
    type: "error" | "success";
    action?: { label: string; onClick: () => void };
  } | null>(null);

  React.useEffect(() => {
    const timeout = window.setTimeout(() => {
      setPage(0);
      setDebouncedSearch(search.trim());
    }, 300);
    return () => window.clearTimeout(timeout);
  }, [search]);

  const filters = React.useMemo<ExpenseFilters>(
    () => ({
      q: debouncedSearch || undefined,
      category: category.trim() || undefined,
      from: from || undefined,
      to: to || undefined,
    }),
    [category, debouncedSearch, from, to],
  );
  const params = React.useMemo(
    () => ({ ...filters, page, size: PAGE_SIZE, sort }),
    [filters, page, sort],
  );
  const nextRequestKey = JSON.stringify([groupId, refreshKey, reloadKey, params]);
  const loading = requestKey !== nextRequestKey;

  React.useEffect(() => {
    let active = true;
    expensesApi
      .list(groupId, params)
      .then((data) => {
        if (active) {
          setPageData(data);
          setRequestKey(nextRequestKey);
        }
      })
      .catch((error: unknown) => {
        if (active) {
          setToast({ message: getErrorMessage(error), type: "error" });
          setRequestKey(nextRequestKey);
        }
      });
    return () => {
      active = false;
    };
  }, [groupId, nextRequestKey, params]);

  const handleDelete = async (expenseId: number) => {
    if (!window.confirm("Delete this expense?")) return;
    try {
      await expensesApi.delete(groupId, expenseId);
      setToast({ message: "Expense deleted", type: "success" });
      setReloadKey((key) => key + 1);
    } catch (error: unknown) {
      setToast({ message: getErrorMessage(error), type: "error" });
    }
  };

  const handleExport = async () => {
    setExporting(true);
    try {
      const blob = await expensesApi.exportCsv(groupId, filters);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = "expenses.csv";
      link.click();
      URL.revokeObjectURL(url);
    } catch (error: unknown) {
      let displayError: unknown = error;
      const data = (error as { response?: { data?: unknown } })?.response?.data;
      if (data instanceof Blob) {
        try {
          displayError = { response: { data: JSON.parse(await data.text()) } };
        } catch {
          displayError = error;
        }
      }
      setToast({ message: getErrorMessage(displayError), type: "error" });
    } finally {
      setExporting(false);
    }
  };

  const pageCount = pageData?.totalPages ?? 0;

  return (
    <div className="space-y-6">
      {toast && (
        <Toast
          message={toast.message}
          type={toast.type}
          onClose={() => setToast(null)}
          action={toast.action}
        />
      )}

      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-xl font-bold text-brand">Expenses</h2>
        <div className="flex gap-2">
          <Button
            variant="outline"
            onClick={() => void handleExport()}
            disabled={exporting}
          >
            <Download size={16} />
            {exporting ? "Exporting..." : "Export CSV"}
          </Button>
          <Button variant="default" onClick={() => setModalOpen(true)}>
            <Plus size={18} /> Add Expense
          </Button>
        </div>
      </div>

      <div className="grid gap-3 rounded-2xl border border-border bg-surface p-4 shadow-card sm:grid-cols-2 lg:grid-cols-5">
        <label className="text-sm font-medium text-muted">
          Search
          <input
            aria-label="Search expenses"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            className="mt-1 h-10 w-full rounded-md border border-border bg-surface px-3 text-sm text-brand"
          />
        </label>
        <label className="text-sm font-medium text-muted">
          Category
          <input
            aria-label="Filter by category"
            value={category}
            onChange={(event) => {
              setPage(0);
              setCategory(event.target.value);
            }}
            className="mt-1 h-10 w-full rounded-md border border-border bg-surface px-3 text-sm text-brand"
          />
        </label>
        <label className="text-sm font-medium text-muted">
          From
          <input
            aria-label="From date"
            type="date"
            value={from}
            onChange={(event) => {
              setPage(0);
              setFrom(event.target.value);
            }}
            className="mt-1 h-10 w-full rounded-md border border-border bg-surface px-3 text-sm text-brand"
          />
        </label>
        <label className="text-sm font-medium text-muted">
          To
          <input
            aria-label="To date"
            type="date"
            value={to}
            onChange={(event) => {
              setPage(0);
              setTo(event.target.value);
            }}
            className="mt-1 h-10 w-full rounded-md border border-border bg-surface px-3 text-sm text-brand"
          />
        </label>
        <label className="text-sm font-medium text-muted">
          Sort
          <select
            aria-label="Sort expenses"
            value={sort}
            onChange={(event) => {
              setPage(0);
              setSort(event.target.value);
            }}
            className="mt-1 h-10 w-full rounded-md border border-border bg-surface px-3 text-sm text-brand"
          >
            <option value="createdAt,desc">Newest first</option>
            <option value="createdAt,asc">Oldest first</option>
            <option value="totalAmount,desc">Amount high to low</option>
            <option value="totalAmount,asc">Amount low to high</option>
            <option value="description,asc">Description A-Z</option>
            <option value="description,desc">Description Z-A</option>
          </select>
        </label>
      </div>

      <div className="overflow-x-auto rounded-2xl border border-border bg-surface shadow-card">
        {loading ? (
          <div className="p-8 text-center text-muted">Loading expenses...</div>
        ) : !pageData || pageData.content.length === 0 ? (
          <div className="p-8 text-center text-muted">No expenses found.</div>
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
              {pageData.content.map((expense) => (
                <tr key={expense.id} className="transition-colors hover:bg-slate-50">
                  <td className="px-6 py-4">
                    <div className="flex items-center gap-3">
                      <button
                        type="button"
                        aria-label={`${expandedExpense === expense.id ? "Hide" : "Show"} splits for ${expense.description}`}
                        aria-expanded={expandedExpense === expense.id}
                        className="text-muted transition-colors hover:text-brand"
                        onClick={() =>
                          setExpandedExpense(
                            expandedExpense === expense.id ? null : expense.id,
                          )
                        }
                      >
                        {expandedExpense === expense.id ? (
                          <ChevronDown size={16} />
                        ) : (
                          <ChevronRight size={16} />
                        )}
                      </button>
                      <div>
                        <p className="font-medium text-brand">{expense.description}</p>
                        <p className="mt-1 text-xs text-muted">
                          Paid by {expense.paidByName} ·{" "}
                          {new Date(expense.createdAt).toLocaleDateString()}
                        </p>
                        <p className="mt-1 text-xs text-muted">
                          Added by {expense.createdBy.name}
                        </p>
                      </div>
                    </div>
                    {expandedExpense === expense.id && (
                      <div className="mt-3 border-t border-border pt-3">
                        <p className="mb-2 text-xs text-muted">Splits:</p>
                        <ul className="space-y-1">
                          {expense.splits.map((split) => (
                            <li key={split.id} className="flex justify-between text-sm">
                              <span className="text-muted">{split.userName}</span>
                              <span className="font-medium text-negative tabular-nums">
                                ₹{parseFloat(split.owedAmount).toLocaleString()}
                              </span>
                            </li>
                          ))}
                        </ul>
                      </div>
                    )}
                  </td>
                  <td className="px-6 py-4">
                    <span className="inline-flex rounded-full bg-slate-100 px-2 py-1 text-xs font-medium text-brand">
                      {expense.category}
                    </span>
                  </td>
                  <td className="px-6 py-4">
                    <span className="inline-flex rounded-full border border-border bg-surface px-2 py-1 text-xs font-medium text-muted">
                      {expense.splitType}
                    </span>
                  </td>
                  <td className="px-6 py-4 text-right font-semibold text-brand tabular-nums">
                    ₹{parseFloat(expense.totalAmount).toLocaleString()}
                  </td>
                  <td className="px-6 py-4 text-right">
                    {(expense.createdBy.id === currentUserId ||
                      userRole === "ADMIN") && (
                      <div className="flex justify-end gap-2">
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => setEditingExpense(expense)}
                        >
                          Edit
                        </Button>
                        <Button
                          variant="destructive"
                          size="sm"
                          onClick={() => void handleDelete(expense.id)}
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

      <div className="flex items-center justify-between">
        <Button
          variant="outline"
          disabled={page === 0 || loading}
          onClick={() => setPage((current) => Math.max(0, current - 1))}
        >
          Previous
        </Button>
        <span className="text-sm text-muted">
          Page {page + 1} of {Math.max(pageCount, 1)} · {pageData?.totalElements ?? 0} expenses
        </span>
        <Button
          variant="outline"
          disabled={loading || page + 1 >= pageCount}
          onClick={() => setPage((current) => current + 1)}
        >
          Next
        </Button>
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
            message: editingExpense
              ? "Expense updated successfully!"
              : "Expense created successfully!",
            type: "success",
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
