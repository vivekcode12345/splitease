package com.splitease.settlement;

import com.splitease.common.dto.ErrorResponse;
import com.splitease.common.exception.ApiException;
import com.splitease.settlement.dto.BalancesResponse;
import com.splitease.settlement.dto.SimplifiedDebtsResponse;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import com.splitease.user.User;

@RestController
@RequestMapping("/v1/groups/{groupId}/balances")
@RequiredArgsConstructor
@Tag(name = "Balances", description = "Read group balances and suggested simplified transfers.")
public class BalanceController {

    private final SettlementService settlementService;

    @GetMapping
    @Operation(summary = "Get member balances and category totals.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<BalancesResponse> getBalances(
            @PathVariable Long groupId,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        BalancesResponse balances = settlementService.getBalances(groupId, currentUserId);
        return ResponseEntity.ok(balances);
    }

    @GetMapping("/simplify")
    @Operation(summary = "Get greedy min-cash-flow settlement suggestions.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<SimplifiedDebtsResponse> simplify(
            @PathVariable Long groupId,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        if (!settlementService.isMember(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }
        var result = settlementService.simplifyGroupDebts(groupId);
        SimplifiedDebtsResponse response = SimplifiedDebtsResponse.builder()
                .groupId(groupId)
                .rawTransactionCount(result.getRawTransactionCount())
                .simplifiedTransactionCount(result.getSimplifiedTransactionCount())
                .transactionsSaved(result.getTransactionsSaved())
                .transactions(result.getTransactions())
                .build();
        return ResponseEntity.ok(response);
    }
}