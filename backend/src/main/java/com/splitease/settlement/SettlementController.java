package com.splitease.settlement;

import com.splitease.common.dto.ErrorResponse;
import com.splitease.common.dto.PageEnvelope;
import com.splitease.common.dto.Pagination;
import com.splitease.common.idempotency.IdempotencyResult;
import com.splitease.common.idempotency.IdempotencyService;
import com.splitease.settlement.dto.CreateSettlementRequest;
import com.splitease.settlement.dto.SettlementResponse;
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
@RequestMapping("/v1/groups/{groupId}/settlements")
@RequiredArgsConstructor
@Tag(name = "Settlements", description = "Record and list payments between group members.")
public class SettlementController {

    private final SettlementService settlementService;

    @PostMapping
    @Operation(summary = "Record a settlement between group members.",
            description = "An optional UUID Idempotency-Key replays the matching response; keys are retained for at least 24 hours.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<SettlementResponse> createSettlement(
            @PathVariable Long groupId,
            @Valid @RequestBody CreateSettlementRequest request,
            @Parameter(description = "Optional UUID; matching responses are retained for at least 24 hours.",
                    in = ParameterIn.HEADER, schema = @Schema(type = "string", format = "uuid"))
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        IdempotencyResult<SettlementResponse> result = settlementService.createSettlement(
                groupId, currentUserId, request, IdempotencyService.normalizeKey(idempotencyKey));
        return ResponseEntity.status(result.status()).body(result.body());
    }

    @GetMapping
    @Operation(summary = "List settlements recorded for a group.",
            description = "Returns a paginated envelope ordered by settlement date, newest first.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PageEnvelope<SettlementResponse>> getSettlements(
            @PathVariable Long groupId,
            @Parameter(description = "Zero-based page index.") @RequestParam(required = false) String page,
            @Parameter(description = "Page size, default 20 and capped at 100.") @RequestParam(required = false) String size,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        PageEnvelope<SettlementResponse> settlements = settlementService.getSettlements(
                groupId, currentUserId, Pagination.settlements(page, size));
        return ResponseEntity.ok(settlements);
    }
}