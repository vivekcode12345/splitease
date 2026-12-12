import { afterEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { AddExpenseModal } from "./AddExpenseModal";
import { expensesApi } from "../../api/expenses";
import { groupsApi } from "../../api/groups";
import type { GroupResponse } from "../../types";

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

afterEach(() => {
  vi.restoreAllMocks();
});

const renderExpenseModal = (onSuccess = vi.fn()) => {
  vi.spyOn(groupsApi, "get").mockResolvedValue(group);
  vi.spyOn(expensesApi, "create").mockResolvedValue({});
  render(
    <AddExpenseModal
      isOpen
      onClose={vi.fn()}
      groupId={group.id}
      onSuccess={onSuccess}
    />,
  );
  return onSuccess;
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

  it("submits an exact split that matches the total", async () => {
    const onSuccess = renderExpenseModal();
    await fillExactSplit(["6", "6"]);

    fireEvent.click(screen.getByRole("button", { name: "Create Expense" }));

    await waitFor(() => expect(expensesApi.create).toHaveBeenCalledOnce());
    expect(onSuccess).toHaveBeenCalledOnce();
  });
});
