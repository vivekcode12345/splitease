package com.splitease.expense;

import com.splitease.common.dto.ErrorResponse;
import com.splitease.common.dto.PageEnvelope;
import com.splitease.common.dto.Pagination;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import com.splitease.user.User;

import java.util.List;

@RestController
@RequestMapping("/v1/groups/{groupId}/expenses")
@RequiredArgsConstructor
@Tag(name = "Expenses", description = "Create, update, list, and delete group expenses.")
public class ExpenseController {

    private final ExpenseService expenseService;
    private final ExpenseCsvExportService csvExportService;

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
    @Operation(summary = "List a group's expenses.",
            description = "Returns a paginated envelope. Filters support description search, category, payer, inclusive ISO date bounds, and amount bounds.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PageEnvelope<ExpenseResponse>> getExpenses(
            @PathVariable Long groupId,
            @Parameter(description = "Zero-based page index.") @RequestParam(required = false) String page,
            @Parameter(description = "Page size, default 20 and capped at 100.") @RequestParam(required = false) String size,
            @Parameter(description = "Sort field and direction, e.g. createdAt,desc.") @RequestParam(required = false) String sort,
            @Parameter(description = "Case-insensitive literal description search.") @RequestParam(required = false) String q,
            @Parameter(description = "Exact category match, case-insensitive.") @RequestParam(required = false) String category,
            @Parameter(description = "Payer user ID.") @RequestParam(required = false) String paidBy,
            @Parameter(description = "Inclusive start date (YYYY-MM-DD).") @RequestParam(required = false) String from,
            @Parameter(description = "Inclusive end date (YYYY-MM-DD).") @RequestParam(required = false) String to,
            @Parameter(description = "Minimum total amount, inclusive.") @RequestParam(required = false) String minAmount,
            @Parameter(description = "Maximum total amount, inclusive.") @RequestParam(required = false) String maxAmount,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        ExpenseFilters filters = ExpenseFilters.parse(q, category, paidBy, from, to, minAmount, maxAmount);
        Pagination pagination = Pagination.expense(page, size, sort);
        PageEnvelope<ExpenseResponse> expenses = expenseService.getExpenses(groupId, currentUserId, filters, pagination);
        return ResponseEntity.ok(expenses);
    }

    @GetMapping(value = "/export.csv", produces = "text/csv")
    @Operation(summary = "Export filtered group expenses as CSV.",
            description = "Uses the same filters as the expense list and streams at most 10,000 rows.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "422", description = "The filtered result exceeds the export row limit.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<StreamingResponseBody> exportExpenses(
            @PathVariable Long groupId,
            @Parameter(description = "Case-insensitive literal description search.") @RequestParam(required = false) String q,
            @Parameter(description = "Exact category match, case-insensitive.") @RequestParam(required = false) String category,
            @Parameter(description = "Payer user ID.") @RequestParam(required = false) String paidBy,
            @Parameter(description = "Inclusive start date (YYYY-MM-DD).") @RequestParam(required = false) String from,
            @Parameter(description = "Inclusive end date (YYYY-MM-DD).") @RequestParam(required = false) String to,
            @Parameter(description = "Minimum total amount, inclusive.") @RequestParam(required = false) String minAmount,
            @Parameter(description = "Maximum total amount, inclusive.") @RequestParam(required = false) String maxAmount,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        ExpenseFilters filters = ExpenseFilters.parse(q, category, paidBy, from, to, minAmount, maxAmount);
        ExpenseCsvExport export = csvExportService.prepare(groupId, currentUserId, filters);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(export.filename())
                                .build()
                                .toString())
                .body(export.body());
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