package com.splitease.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Standard API error response.")
public class ErrorResponse {
    @Schema(description = "UTC timestamp when the error occurred.", format = "date-time")
    private Instant timestamp;

    @Schema(description = "HTTP status code.", example = "400")
    private int status;

    @Schema(description = "HTTP status reason.", example = "Bad Request")
    private String error;

    @Schema(description = "Machine-readable code. Current codes include VALIDATION_ERROR, MALFORMED_REQUEST, TYPE_MISMATCH, INVALID_CREDENTIALS, TOO_MANY_ATTEMPTS, EMAIL_EXISTS, GROUP_NOT_FOUND, ALREADY_MEMBER, NOT_MEMBER, NOT_ALLOWED, INVALID_TOTAL_AMOUNT, INVALID_SPLIT_TYPE, SPLITS_REQUIRED, INVALID_PARTICIPANT, DUPLICATE_PARTICIPANT, INVALID_SPLIT_AMOUNT, INVALID_SPLIT_PERCENTAGE, SPLIT_SUM_MISMATCH, PERCENTAGE_SUM_MISMATCH, INVALID_SETTLEMENT, INVALID_SETTLEMENT_AMOUNT, SAME_USER, INVALID_PAYER, INVALID_PAYEE, NOTHING_OWED, OVERPAYMENT, EXPENSE_NOT_FOUND, EXPENSE_VERSION_CONFLICT, GROUP_BUSY, INVALID_IDEMPOTENCY_KEY, IDEMPOTENCY_KEY_REUSED, IDEMPOTENCY_IN_PROGRESS, DATA_INTEGRITY_ERROR, INVITE_CODE_CONFLICT, FORBIDDEN, and INTERNAL_ERROR.", example = "DUPLICATE_PARTICIPANT")
    private String code;

    @Schema(description = "Human-readable error message.")
    private String message;

    @Schema(description = "Request path that produced the error.", example = "/api/v1/groups/1/expenses")
    private String path;

    @Schema(description = "Field-level validation messages, when applicable.")
    private Map<String, String> validationErrors;
}