import { afterEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { settlementsApi } from "../../api/settlements";
import { SettleTab } from "./SettleTab";

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("SettleTab idempotency", () => {
  it("submits a generated idempotency key with a settlement", async () => {
    vi.stubGlobal("crypto", {
      randomUUID: vi.fn(() => "a0b1c2d3-e4f5-4678-9012-abcdefabcdef"),
    });
    vi.spyOn(settlementsApi, "getBalances").mockResolvedValue({
      members: [
        { userId: 1, name: "Alice", totalPaid: "0", totalOwed: "10", netBalance: "-10" },
        { userId: 2, name: "Bob", totalPaid: "10", totalOwed: "0", netBalance: "10" },
      ],
      categorySummary: [],
    });
    vi.spyOn(settlementsApi, "simplifyDebts").mockResolvedValue({
      groupId: 7,
      rawTransactionCount: 1,
      simplifiedTransactionCount: 1,
      transactionsSaved: 0,
      transactions: [
        {
          fromUserId: 1,
          fromUserName: "Alice",
          toUserId: 2,
          toUserName: "Bob",
          amount: "10.00",
        },
      ],
    });
    const create = vi.spyOn(settlementsApi, "create").mockResolvedValue({});
    render(<SettleTab groupId={7} refreshKey={0} />);

    fireEvent.click(await screen.findByRole("button", { name: "Settle Now" }));
    fireEvent.click(screen.getByRole("button", { name: "Confirm Settlement" }));

    await waitFor(() => expect(create).toHaveBeenCalledOnce());
    expect(create).toHaveBeenCalledWith(
      7,
      { payerId: 1, payeeId: 2, amount: 10, notes: undefined },
      "a0b1c2d3-e4f5-4678-9012-abcdefabcdef",
    );
  });
});
