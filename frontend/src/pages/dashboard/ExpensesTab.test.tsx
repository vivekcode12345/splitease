import { afterEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { expensesApi } from "../../api/expenses";
import type { ExpenseResponse } from "../../types";
import { ExpensesTab } from "./ExpensesTab";

const expense: ExpenseResponse = {
  id: 12,
  description: "Hotel",
  totalAmount: "120.00",
  splitType: "EQUAL",
  category: "Travel",
  paidBy: 1,
  paidByName: "Alex",
  createdBy: { id: 1, name: "Alex" },
  splits: [],
  createdAt: "2026-01-01T00:00:00Z",
  version: 3,
  updatedAt: "2026-01-01T00:00:00Z",
  updatedBy: null,
};

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

const renderExpenses = (userRole: "ADMIN" | "MEMBER", currentUserId = 2) => {
  const list = vi.spyOn(expensesApi, "list").mockResolvedValue({
    content: [expense],
    page: 0,
    size: 20,
    totalElements: 21,
    totalPages: 2,
  });
  return [
    render(
      <ExpensesTab
        groupId={7}
        refreshKey={0}
        currentUserId={currentUserId}
        userRole={userRole}
      />,
    ),
    list,
  ] as const;
};

describe("ExpensesTab permissions", () => {
  it("shows the creator and hides delete for a non-creator member", async () => {
    renderExpenses("MEMBER");

    expect(await screen.findByText("Added by Alex")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Delete" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Edit" })).not.toBeInTheDocument();
  });

  it("shows edit and delete to a group admin", async () => {
    renderExpenses("ADMIN");

    expect(await screen.findByRole("button", { name: "Delete" })).toBeInTheDocument();
    expect(await screen.findByRole("button", { name: "Edit" })).toBeInTheDocument();
  });

  it("shows edit and delete to the expense creator", async () => {
    renderExpenses("MEMBER", 1);

    expect(await screen.findByRole("button", { name: "Edit" })).toBeInTheDocument();
    expect(await screen.findByRole("button", { name: "Delete" })).toBeInTheDocument();
  });

  it("debounces search and sends only the final query", async () => {
    const [, list] = renderExpenses("MEMBER");
    const search = screen.getByRole("textbox", { name: "Search expenses" });
    fireEvent.change(search, { target: { value: "din" } });
    fireEvent.change(search, { target: { value: "dinner" } });

    await waitFor(
      () => expect(list).toHaveBeenCalledTimes(2),
      { timeout: 1000 },
    );
    expect(list).toHaveBeenLastCalledWith(7, expect.objectContaining({ q: "dinner" }));
  });

  it("loads the next expense page", async () => {
    const [, list] = renderExpenses("MEMBER");
    fireEvent.click(await screen.findByRole("button", { name: "Next" }));

    await waitFor(() =>
      expect(list).toHaveBeenLastCalledWith(
        7,
        expect.objectContaining({ page: 1, size: 20 }),
      ),
    );
    expect(screen.getByText(/Page 2 of 2/)).toBeInTheDocument();
  });

  it("exports the currently selected filters", async () => {
    const [, list] = renderExpenses("MEMBER");
    const exportCsv = vi.spyOn(expensesApi, "exportCsv").mockResolvedValue(new Blob(["csv"]));
    vi.stubGlobal("URL", {
      createObjectURL: vi.fn(() => "blob:export"),
      revokeObjectURL: vi.fn(),
    });
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});

    fireEvent.change(screen.getByRole("textbox", { name: "Filter by category" }), {
      target: { value: "Food" },
    });
    fireEvent.change(screen.getByLabelText("From"), {
      target: { value: "2026-03-01" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));

    await waitFor(() =>
      expect(exportCsv).toHaveBeenCalledWith(7, {
        category: "Food",
        from: "2026-03-01",
        q: undefined,
        to: undefined,
      }),
    );
    expect(list).toHaveBeenCalled();
  });

  it("shows the friendly message for blob export errors", async () => {
    renderExpenses("MEMBER");
    vi.spyOn(expensesApi, "exportCsv").mockRejectedValue({
      response: {
        data: new Blob(
          [JSON.stringify({ code: "EXPORT_TOO_LARGE", message: "Backend message" })],
          { type: "application/json" },
        ),
      },
    });

    fireEvent.click(screen.getByRole("button", { name: "Export CSV" }));

    expect(
      await screen.findByText("This export is too large. Narrow the filters and try again."),
    ).toBeInTheDocument();
  });
});
