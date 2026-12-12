package com.splitease.activity;

import com.splitease.common.dto.ErrorResponse;
import com.splitease.common.dto.PageEnvelope;
import com.splitease.common.dto.Pagination;
import com.splitease.user.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/groups/{groupId}/activity")
@RequiredArgsConstructor
@Tag(name = "Activity", description = "Read the audit feed for a group.")
public class ActivityController {

    private final ActivityLogService activityLogService;

    @GetMapping
    @Operation(summary = "List group activity, newest first.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<PageEnvelope<ActivityResponse>> list(
            @PathVariable Long groupId,
            @Parameter(description = "Zero-based page index.") @RequestParam(required = false) String page,
            @Parameter(description = "Page size, default 20 and capped at 100.") @RequestParam(required = false) String size,
            Authentication authentication) {
        Long currentUserId = ((User) authentication.getPrincipal()).getId();
        return ResponseEntity.ok(activityLogService.list(
                groupId, currentUserId, ActivityLogService.activityPagination(page, size)));
    }
}
