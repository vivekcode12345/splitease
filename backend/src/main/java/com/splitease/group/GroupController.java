package com.splitease.group;

import com.splitease.activity.ActivityLogService;
import com.splitease.activity.ActivityType;
import com.splitease.group.dto.CreateGroupRequest;
import com.splitease.group.dto.GroupResponse;
import com.splitease.group.dto.JoinGroupRequest;
import com.splitease.group.dto.UpdateMemberRoleRequest;
import com.splitease.common.dto.ErrorResponse;
import com.splitease.common.exception.ApiException;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.List;

@RestController
@RequestMapping("/v1/groups")
@RequiredArgsConstructor
@Tag(name = "Groups", description = "Create groups, manage invite membership, and read group details.")
public class GroupController {

    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final GroupMemberLifecycleService memberLifecycleService;
    private final ActivityLogService activityLogService;

    @Value("${app.group.invite-code-length:8}")
    private int inviteCodeLength;

    private static final String INVITE_CODE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    @PostMapping
    @Transactional
    @Operation(summary = "Create a group with the authenticated user as admin.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<GroupResponse> createGroup(
            @Valid @RequestBody CreateGroupRequest request,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();

        String inviteCode = generateUniqueInviteCode();

        ExpenseGroup group = ExpenseGroup.builder()
                .name(request.getName())
                .description(request.getDescription())
                .inviteCode(inviteCode)
                .createdBy(currentUser.getId())
                .build();

        group = groupRepository.save(group);

        GroupMember adminMember = GroupMember.builder()
                .groupId(group.getId())
                .userId(currentUser.getId())
                .role(GroupRole.ADMIN)
                .build();

        memberRepository.save(adminMember);
        activityLogService.record(group.getId(), currentUser.getId(), ActivityType.MEMBER_JOINED,
                "MEMBER", currentUser.getId(), "A member joined the group");

        GroupResponse response = GroupResponse.summary(group, GroupRole.ADMIN, 1);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/join")
    @Transactional
    @Operation(summary = "Join a group using its invite code.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<GroupResponse> joinGroup(
            @Valid @RequestBody JoinGroupRequest request,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();

        ExpenseGroup group = groupRepository.findByInviteCode(request.getInviteCode())
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Invalid invite code"));

        if (memberRepository.existsByGroupIdAndUserId(group.getId(), currentUser.getId())) {
            throw ApiException.conflict("ALREADY_MEMBER", "You are already a member of this group");
        }

        GroupMember member = GroupMember.builder()
                .groupId(group.getId())
                .userId(currentUser.getId())
                .role(GroupRole.MEMBER)
                .build();

        memberRepository.save(member);
        activityLogService.record(group.getId(), currentUser.getId(), ActivityType.MEMBER_JOINED,
                "MEMBER", currentUser.getId(), "A member joined the group");

        List<GroupMember> members = memberRepository.findByGroupId(group.getId());
        List<User> users = userRepository.findAllById(members.stream().map(GroupMember::getUserId).toList());

        GroupResponse response = GroupResponse.from(group, GroupRole.MEMBER, members.size(), members, users);
        return ResponseEntity.ok(response);
    }

    @GetMapping
    @Operation(summary = "List groups the authenticated user belongs to.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<List<GroupResponse>> getUserGroups(Authentication authentication) {
        User currentUser = (User) authentication.getPrincipal();

        List<ExpenseGroup> groups = groupRepository.findByUserId(currentUser.getId());

        List<GroupResponse> responses = groups.stream()
                .map(group -> {
                    GroupMember member = memberRepository.findByGroupIdAndUserId(group.getId(), currentUser.getId())
                            .orElseThrow(() -> new IllegalStateException("GroupMember not found"));
                    long memberCount = memberRepository.countByGroupId(group.getId());
                    return GroupResponse.summary(group, member.getRole(), (int) memberCount);
                })
                .toList();

        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{groupId}")
    @Operation(summary = "Get group details and member information.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<GroupResponse> getGroup(
            @PathVariable Long groupId,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();

        ExpenseGroup group = groupRepository.findById(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));

        GroupMember member = memberRepository.findByGroupIdAndUserId(groupId, currentUser.getId())
                .orElseThrow(() -> ApiException.forbidden("NOT_MEMBER", "You are not a member of this group"));

        List<GroupMember> members = memberRepository.findByGroupId(groupId);
        List<User> users = userRepository.findAllById(members.stream().map(GroupMember::getUserId).toList());

        GroupResponse response = GroupResponse.from(group, member.getRole(), members.size(), members, users);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{groupId}/members/me")
    @Operation(summary = "Leave a group when the authenticated member has a settled balance.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "409", description = "The balance or group membership rules prevent leaving.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> leaveGroup(
            @PathVariable Long groupId,
            Authentication authentication) {
        User currentUser = (User) authentication.getPrincipal();
        memberLifecycleService.leave(groupId, currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{groupId}/members/{userId}")
    @Operation(summary = "Remove a settled member from a group as an admin.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "409", description = "The balance or group membership rules prevent removal.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> removeMember(
            @PathVariable Long groupId,
            @PathVariable Long userId,
            Authentication authentication) {
        User currentUser = (User) authentication.getPrincipal();
        memberLifecycleService.remove(groupId, currentUser.getId(), userId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{groupId}/members/{userId}/role")
    @Operation(summary = "Change a group member's role as an admin.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "409", description = "The last admin cannot be demoted.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> changeMemberRole(
            @PathVariable Long groupId,
            @PathVariable Long userId,
            @Valid @RequestBody UpdateMemberRoleRequest request,
            Authentication authentication) {
        User currentUser = (User) authentication.getPrincipal();
        memberLifecycleService.changeRole(groupId, currentUser.getId(), userId, request.getRole());
        return ResponseEntity.noContent().build();
    }

    private String generateUniqueInviteCode() {
        String code;
        do {
            StringBuilder sb = new StringBuilder(inviteCodeLength);
            for (int i = 0; i < inviteCodeLength; i++) {
                sb.append(INVITE_CODE_CHARS.charAt(RANDOM.nextInt(INVITE_CODE_CHARS.length())));
            }
            code = sb.toString();
        } while (groupRepository.existsByInviteCode(code));
        return code;
    }
}