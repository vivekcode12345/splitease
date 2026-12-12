import { afterEach, describe, expect, it, vi } from "vitest";
import axios from "./client";
import { expensesApi } from "./expenses";
import { settlementsApi } from "./settlements";

afterEach(() => {
  vi.restoreAllMocks();
});

describe("money operation idempotency headers", () => {
  it("sends the key with expense and settlement submissions", async () => {
    const post = vi.spyOn(axios, "post").mockResolvedValue({ data: {} } as never);
    const expense = {
      description: "Dinner",
      totalAmount: 20,
      splitType: "EQUAL" as const,
      category: "Food",
      paidBy: 1,
      splits: [{ userId: 1 }],
    };
    const settlement = { payerId: 1, payeeId: 2, amount: 20 };

    await expensesApi.create(7, expense, "expense-key");
    await settlementsApi.create(7, settlement, "settlement-key");

    expect(post).toHaveBeenNthCalledWith(
      1,
      "/v1/groups/7/expenses",
      expense,
      { headers: { "Idempotency-Key": "expense-key" } },
    );
    expect(post).toHaveBeenNthCalledWith(
      2,
      "/v1/groups/7/settlements",
      settlement,
      { headers: { "Idempotency-Key": "settlement-key" } },
    );
  });
});
