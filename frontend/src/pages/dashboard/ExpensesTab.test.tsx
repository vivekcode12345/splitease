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
});

const renderExpenses = (userRole: "ADMIN" | "MEMBER", currentUserId = 2) => {
  vi.spyOn(expensesApi, "list").mockResolvedValue([expense]);
  return render(
    <ExpensesTab
      groupId={7}
      refreshKey={0}
      currentUserId={currentUserId}
      userRole={userRole}
    />,
  );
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
});
