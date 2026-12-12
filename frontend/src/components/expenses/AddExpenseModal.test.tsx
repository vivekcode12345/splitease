import { afterEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { AddExpenseModal } from "./AddExpenseModal";
import { expensesApi } from "../../api/expenses";
import { groupsApi } from "../../api/groups";
import type { ExpenseResponse, GroupResponse } from "../../types";

const group: GroupResponse = {
  id: 7,
  name: "Weekend trip",
  description: null,
  inviteCode: "TRIP1234",
  createdBy: 1,
  createdAt: "2026-01-01T00:00:00Z",
  updatedAt: "2026-01-01T00:00:00Z",
  memberCount: 2,
  userRole: "ADMIN",
  members: [
    { userId: 1, name: "Alice", email: "alice@example.com", role: "ADMIN", joinedAt: "2026-01-01T00:00:00Z" },
    { userId: 2, name: "Bob", email: "bob@example.com", role: "MEMBER", joinedAt: "2026-01-01T00:00:00Z" },
  ],
};

const savedExpense: ExpenseResponse = {
  id: 12,
  description: "Dinner",
  totalAmount: "12.00",
  splitType: "EXACT",
  category: "Food",
  paidBy: 1,
  paidByName: "Alice",
  createdBy: { id: 1, name: "Alice" },
  splits: [
    { id: 1, userId: 1, userName: "Alice", owedAmount: "6.00", percentage: null },
    { id: 2, userId: 2, userName: "Bob", owedAmount: "6.00", percentage: null },
  ],
  createdAt: "2026-01-01T00:00:00Z",
  version: 4,
  updatedAt: "2026-01-01T00:00:00Z",
  updatedBy: null,
};

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

const renderExpenseModal = (onSuccess = vi.fn()) => {
  vi.spyOn(groupsApi, "get").mockResolvedValue(group);
  const createSpy = vi.spyOn(expensesApi, "create").mockResolvedValue(savedExpense);
  render(
    <AddExpenseModal
      isOpen
      onClose={vi.fn()}
      groupId={group.id}
      onSuccess={onSuccess}
    />,
  );
  return { onSuccess, createSpy };
};

const fillExactSplit = async (amounts: [string, string]) => {
  await screen.findByRole("checkbox", { name: "Alice" });
  fireEvent.change(screen.getByLabelText("Split type"), {
    target: { value: "EXACT" },
  });

  const description = screen.getByText("Description").parentElement?.querySelector("input");
  if (!description) throw new Error("Description input was not rendered");
  fireEvent.change(description, { target: { value: "Dinner" } });

  const [total, firstSplit, secondSplit] = screen.getAllByRole("spinbutton");
  fireEvent.change(total, { target: { value: "12" } });
  fireEvent.change(firstSplit, { target: { value: amounts[0] } });
  fireEvent.change(secondSplit, { target: { value: amounts[1] } });
};

describe("AddExpenseModal split validation", () => {
  it("rejects exact splits that do not add up to the total", async () => {
    renderExpenseModal();
    await fillExactSplit(["6", "5"]);

    fireEvent.click(screen.getByRole("button", { name: "Create Expense" }));

    expect(
      await screen.findByText("Split amounts must total ₹12.00"),
    ).toBeInTheDocument();
    expect(expensesApi.create).not.toHaveBeenCalled();
  });

  it("submits an exact split and uses a new idempotency key after success", async () => {
    const { onSuccess } = renderExpenseModal();
    const randomUUID = vi.fn()
      .mockReturnValueOnce("a0b1c2d3-e4f5-4678-9012-abcdefabcdef")
      .mockReturnValueOnce("b0b1c2d3-e4f5-4678-9012-abcdefabcdef");
    vi.stubGlobal("crypto", {
      randomUUID,
    });
    await fillExactSplit(["6", "6"]);

    const submit = screen.getByRole("button", { name: "Create Expense" });
    fireEvent.click(submit);

    await waitFor(() => expect(expensesApi.create).toHaveBeenCalledOnce());
    expect(expensesApi.create).toHaveBeenCalledWith(
      group.id,
      expect.objectContaining({ description: "Dinner" }),
      "a0b1c2d3-e4f5-4678-9012-abcdefabcdef",
    );
    await waitFor(() => expect(submit).not.toBeDisabled());
    fireEvent.click(submit);
    await waitFor(() => expect(expensesApi.create).toHaveBeenCalledTimes(2));
    expect(expensesApi.create).toHaveBeenLastCalledWith(
      group.id,
      expect.objectContaining({ description: "Dinner" }),
      "b0b1c2d3-e4f5-4678-9012-abcdefabcdef",
    );
    expect(onSuccess).toHaveBeenCalledTimes(2);
  });

  it("reuses the pending key when retrying the same expense submission", async () => {
    const { createSpy } = renderExpenseModal();
    vi.stubGlobal("crypto", {
      randomUUID: vi.fn(() => "a0b1c2d3-e4f5-4678-9012-abcdefabcdef"),
    });
    createSpy
      .mockRejectedValueOnce(new Error("Network unavailable"))
      .mockResolvedValueOnce(savedExpense);
    await fillExactSplit(["6", "6"]);

    fireEvent.click(screen.getByRole("button", { name: "Create Expense" }));
    await screen.findByText("Network unavailable");
    fireEvent.click(screen.getByRole("button", { name: "Create Expense" }));

    await waitFor(() => expect(expensesApi.create).toHaveBeenCalledTimes(2));
    expect(createSpy.mock.calls[0]?.[2]).toBe(
      "a0b1c2d3-e4f5-4678-9012-abcdefabcdef",
    );
    expect(createSpy.mock.calls[1]?.[2]).toBe(
      "a0b1c2d3-e4f5-4678-9012-abcdefabcdef",
    );
  });

  it("submits the loaded version when editing an expense", async () => {
    vi.spyOn(groupsApi, "get").mockResolvedValue(group);
    vi.spyOn(expensesApi, "update").mockResolvedValue(savedExpense);
    const onSuccess = vi.fn();
    render(
      <AddExpenseModal
        isOpen
        onClose={vi.fn()}
        groupId={group.id}
        onSuccess={onSuccess}
        expense={savedExpense}
      />,
    );

    await screen.findByRole("checkbox", { name: "Alice" });
    fireEvent.click(screen.getByRole("button", { name: "Save Changes" }));

    await waitFor(() => expect(expensesApi.update).toHaveBeenCalledOnce());
    expect(expensesApi.update).toHaveBeenCalledWith(
      group.id,
      savedExpense.id,
      expect.objectContaining({ version: savedExpense.version }),
    );
    expect(onSuccess).toHaveBeenCalledOnce();
  });

  it("offers a reload action after an expense version conflict", async () => {
    vi.spyOn(groupsApi, "get").mockResolvedValue(group);
    vi.spyOn(expensesApi, "update").mockRejectedValue({
      response: { data: { code: "EXPENSE_VERSION_CONFLICT" } },
    });
    const onClose = vi.fn();
    const onReload = vi.fn();
    render(
      <AddExpenseModal
        isOpen
        onClose={onClose}
        groupId={group.id}
        onSuccess={vi.fn()}
        expense={savedExpense}
        onReload={onReload}
      />,
    );

    await screen.findByRole("checkbox", { name: "Alice" });
    fireEvent.click(screen.getByRole("button", { name: "Save Changes" }));
    fireEvent.click(await screen.findByRole("button", { name: "Reload" }));

    expect(onClose).toHaveBeenCalledOnce();
    expect(onReload).toHaveBeenCalledOnce();
  });
});
