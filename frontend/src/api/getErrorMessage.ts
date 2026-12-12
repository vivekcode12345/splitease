const errorMessages: Record<string, string> = {
  DUPLICATE_PARTICIPANT: "Each participant can only be included once.",
  INVALID_SPLIT_AMOUNT: "Each split amount must be greater than zero.",
  SPLIT_SUM_MISMATCH: "Split amounts must add up to the expense total.",
  PERCENTAGE_SUM_MISMATCH: "Split percentages must add up to 100%.",
  NOTHING_OWED: "There is no outstanding balance for this settlement.",
  OVERPAYMENT: "The settlement amount exceeds the outstanding balance.",
  TOO_MANY_ATTEMPTS: "Too many failed sign-in attempts. Please wait before trying again.",
  EXPENSE_VERSION_CONFLICT: "This expense changed elsewhere. Reload the expense list before editing again.",
  GROUP_BUSY: "This group is processing another update. Please retry shortly.",
  IDEMPOTENCY_KEY_REUSED: "This submission key was already used with different details. Review the request and try again.",
  IDEMPOTENCY_IN_PROGRESS: "This request is still processing. Please retry shortly.",
  NOT_ALLOWED: "You don't have permission to perform this action.",
  NOT_MEMBER: "You must be a member of this group to perform this action.",
  BALANCE_NOT_SETTLED: "Settle this member's balance before changing group membership.",
  LAST_ADMIN: "The last group admin cannot leave, be removed, or be demoted.",
  LAST_MEMBER: "The last member cannot leave this group.",
  INVALID_QUERY_PARAM: "One or more filters are invalid. Review the search and try again.",
  EXPORT_TOO_LARGE: "This export is too large. Narrow the filters and try again.",
  TOKEN_REUSE_DETECTED: "Your session was revoked for safety. Please sign in again.",
  REFRESH_IN_PROGRESS: "Your session is refreshing. Please retry shortly.",
  CSRF_CHECK_FAILED: "This request could not be verified. Reload the page and try again.",
  INVALID_REFRESH_TOKEN: "Your session has expired. Please sign in again.",
  REFRESH_TOKEN_EXPIRED: "Your session has expired. Please sign in again.",
  CURRENT_PASSWORD_INCORRECT: "Current password is incorrect.",
  PASSWORD_TOO_SHORT: "Password must be at least 10 characters.",
  PASSWORD_REUSED: "New password must differ from your current password.",
  PASSWORD_EQUALS_EMAIL: "New password must differ from your email.",
};

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null;

export const getErrorCode = (error: unknown): string | null => {
  const response = isRecord(error) && isRecord(error.response)
    ? error.response
    : null;
  const data = response && isRecord(response.data) ? response.data : null;
  return data && typeof data.code === "string" ? data.code : null;
};

export const getErrorMessage = (error: unknown): string => {
  const response = isRecord(error) && isRecord(error.response)
    ? error.response
    : null;
  const data = response && isRecord(response.data) ? response.data : null;
  const code = getErrorCode(error);

  if (code && errorMessages[code]) return errorMessages[code];
  if (data && typeof data.message === "string" && data.message) {
    return data.message;
  }
  if (error instanceof Error && error.message) return error.message;
  return "Something went wrong. Please try again.";
};
