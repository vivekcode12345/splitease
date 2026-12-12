package com.splitease.expense;

import com.splitease.common.dto.ErrorResponse;
import com.splitease.common.idempotency.IdempotencyResult;
import com.splitease.common.idempotency.IdempotencyService;
import com.splitease.expense.dto.CreateExpenseRequest;
import com.splitease.expense.dto.ExpenseResponse;
import com.splitease.expense.dto.UpdateExpenseRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.splitease.user.User;

import java.util.List;

@RestController
@RequestMapping("/v1/groups/{groupId}/expenses")
@RequiredArgsConstructor
@Tag(name = "Expenses", description = "Create, update, list, and delete group expenses.")
public class ExpenseController {

    private final ExpenseService expenseService;

    @PostMapping
    @Operation(summary = "Create an expense and its participant splits.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ExpenseResponse> createExpense(
            @PathVariable Long groupId,
            @Valid @RequestBody CreateExpenseRequest request,
            @Parameter(description = "Optional UUID; matching responses are retained for at least 24 hours.",
                    in = ParameterIn.HEADER, schema = @Schema(type = "string", format = "uuid"))
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        IdempotencyResult<ExpenseResponse> result = expenseService.createExpense(
                groupId, currentUserId, request, IdempotencyService.normalizeKey(idempotencyKey));
        return ResponseEntity.status(result.status()).body(result.body());
    }

    @PutMapping("/{expenseId}")
    @Operation(summary = "Update an expense with its expected version.",
            description = "Only the expense creator or a group admin may edit. A stale version returns 409 EXPENSE_VERSION_CONFLICT.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Expense updated.",
            content = @Content(schema = @Schema(implementation = ExpenseResponse.class)))
    @ApiResponse(responseCode = "409", description = "The loaded expense version is stale.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<ExpenseResponse> editExpense(
            @PathVariable Long groupId,
            @PathVariable Long expenseId,
            @Valid @RequestBody UpdateExpenseRequest request,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        ExpenseResponse response = expenseService.editExpense(groupId, expenseId, currentUserId, request);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @Operation(summary = "List a group's expenses.", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<List<ExpenseResponse>> getExpenses(
            @PathVariable Long groupId,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        List<ExpenseResponse> expenses = expenseService.getExpenses(groupId, currentUserId);
        return ResponseEntity.ok(expenses);
    }

    @DeleteMapping("/{expenseId}")
    @Operation(summary = "Delete an expense as its creator or a group admin.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> deleteExpense(
            @PathVariable Long groupId,
            @PathVariable Long expenseId,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        expenseService.deleteExpense(groupId, expenseId, currentUserId);
        return ResponseEntity.noContent().build();
    }
}