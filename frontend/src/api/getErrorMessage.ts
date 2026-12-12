const errorMessages: Record<string, string> = {
  DUPLICATE_PARTICIPANT: "Each participant can only be included once.",
  INVALID_SPLIT_AMOUNT: "Each split amount must be greater than zero.",
  SPLIT_SUM_MISMATCH: "Split amounts must add up to the expense total.",
  PERCENTAGE_SUM_MISMATCH: "Split percentages must add up to 100%.",
  NOTHING_OWED: "There is no outstanding balance for this settlement.",
  OVERPAYMENT: "The settlement amount exceeds the outstanding balance.",
  TOO_MANY_ATTEMPTS: "Too many failed sign-in attempts. Please wait before trying again.",
  NOT_ALLOWED: "You don't have permission to perform this action.",
  NOT_MEMBER: "You must be a member of this group to perform this action.",
};

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null;

export const getErrorMessage = (error: unknown): string => {
  const response = isRecord(error) && isRecord(error.response)
    ? error.response
    : null;
  const data = response && isRecord(response.data) ? response.data : null;
  const code = data && typeof data.code === "string" ? data.code : null;

  if (code && errorMessages[code]) return errorMessages[code];
  if (data && typeof data.message === "string" && data.message) {
    return data.message;
  }
  if (error instanceof Error && error.message) return error.message;
  return "Something went wrong. Please try again.";
};
