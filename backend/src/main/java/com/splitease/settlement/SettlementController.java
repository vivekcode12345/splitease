package com.splitease.settlement;

import com.splitease.common.dto.ErrorResponse;
import com.splitease.settlement.dto.CreateSettlementRequest;
import com.splitease.settlement.dto.SettlementResponse;
import jakarta.validation.Valid;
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

import java.util.List;

@RestController
@RequestMapping("/v1/groups/{groupId}/settlements")
@RequiredArgsConstructor
@Tag(name = "Settlements", description = "Record and list payments between group members.")
public class SettlementController {

    private final SettlementService settlementService;

    @PostMapping
    @Operation(summary = "Record a settlement between group members.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<SettlementResponse> createSettlement(
            @PathVariable Long groupId,
            @Valid @RequestBody CreateSettlementRequest request,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        SettlementResponse response = settlementService.createSettlement(groupId, currentUserId, request);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @Operation(summary = "List settlements recorded for a group.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<List<SettlementResponse>> getSettlements(
            @PathVariable Long groupId,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        List<SettlementResponse> settlements = settlementService.getSettlements(groupId, currentUserId);
        return ResponseEntity.ok(settlements);
    }
}