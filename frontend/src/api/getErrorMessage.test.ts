import { describe, expect, it } from "vitest";
import { getErrorMessage } from "./getErrorMessage";

describe("getErrorMessage", () => {
  it.each([
    ["DUPLICATE_PARTICIPANT", "Each participant can only be included once."],
    ["INVALID_SPLIT_AMOUNT", "Each split amount must be greater than zero."],
    ["SPLIT_SUM_MISMATCH", "Split amounts must add up to the expense total."],
    ["PERCENTAGE_SUM_MISMATCH", "Split percentages must add up to 100%."],
    ["NOTHING_OWED", "There is no outstanding balance for this settlement."],
    ["OVERPAYMENT", "The settlement amount exceeds the outstanding balance."],
    ["TOO_MANY_ATTEMPTS", "Too many failed sign-in attempts. Please wait before trying again."],
    ["EXPENSE_VERSION_CONFLICT", "This expense changed elsewhere. Reload the expense list before editing again."],
    ["GROUP_BUSY", "This group is processing another update. Please retry shortly."],
    ["IDEMPOTENCY_KEY_REUSED", "This submission key was already used with different details. Review the request and try again."],
    ["IDEMPOTENCY_IN_PROGRESS", "This request is still processing. Please retry shortly."],
    ["NOT_ALLOWED", "You don't have permission to perform this action."],
    ["NOT_MEMBER", "You must be a member of this group to perform this action."],
  ])("maps %s to a friendly message", (code, message) => {
    expect(
      getErrorMessage({
        response: { data: { code, message: "Backend message" } },
      }),
    ).toBe(message);
  });

  it("uses the server message for unrecognized backend error codes", () => {
    expect(
      getErrorMessage({
        response: { data: { code: "UNKNOWN_CODE", message: "Server detail" } },
      }),
    ).toBe("Server detail");
  });

  it("falls back to the Error message or a generic message", () => {
    expect(getErrorMessage(new Error("Network unavailable"))).toBe(
      "Network unavailable",
    );
    expect(getErrorMessage(null)).toBe("Something went wrong. Please try again.");
  });
});
