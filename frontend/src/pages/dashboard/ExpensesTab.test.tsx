import { afterEach, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import { expensesApi } from "../../api/expenses";
import type { ExpenseResponse } from "../../types";
import { ExpensesTab } from "./ExpensesTab";

const expense: ExpenseResponse = {
  id: 12,
  description: "Hotel",
  totalAmount: "120.00",
  splitType: "EQUAL",
  category: "Travel",
  paidById: 1,
  paidByName: "Alex",
  createdBy: { id: 1, name: "Alex" },
  splits: [],
  createdAt: "2026-01-01T00:00:00Z",
};

afterEach(() => {
  vi.restoreAllMocks();
});

const renderExpenses = (userRole: "ADMIN" | "MEMBER") => {
  vi.spyOn(expensesApi, "list").mockResolvedValue([expense]);
  return render(
    <ExpensesTab
      groupId={7}
      refreshKey={0}
      currentUserId={2}
      userRole={userRole}
    />,
  );
};

describe("ExpensesTab permissions", () => {
  it("shows the creator and hides delete for a non-creator member", async () => {
    renderExpenses("MEMBER");

    expect(await screen.findByText("Added by Alex")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Delete" })).not.toBeInTheDocument();
  });

  it("shows delete to a group admin", async () => {
    renderExpenses("ADMIN");

    expect(await screen.findByRole("button", { name: "Delete" })).toBeInTheDocument();
  });
});
