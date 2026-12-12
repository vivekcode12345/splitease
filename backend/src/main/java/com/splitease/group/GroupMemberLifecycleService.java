package com.splitease.group;

import com.splitease.activity.ActivityLogService;
import com.splitease.activity.ActivityType;
import com.splitease.common.exception.ApiException;
import com.splitease.settlement.SettlementService;
import com.splitease.settlement.dto.MemberBalanceDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GroupMemberLifecycleService {

    private static final BigDecimal MAX_SETTLED_BALANCE = new BigDecimal("0.01");

    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final SettlementService settlementService;
    private final ActivityLogService activityLogService;

    @Transactional
    public void leave(Long groupId, Long userId) {
        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));
        GroupMember member = memberRepository.findByGroupIdAndUserId(groupId, userId)
                .orElseThrow(() -> ApiException.forbidden("NOT_MEMBER", "You are not a member of this group"));
        ensureSettledBalance(groupId, userId);
        ensureCanRemove(groupId, member);
        memberRepository.delete(member);
        activityLogService.record(groupId, userId, ActivityType.MEMBER_LEFT,
                "MEMBER", userId, "A member left the group");
    }

    @Transactional
    public void remove(Long groupId, Long actorId, Long targetId) {
        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));
        requireAdmin(groupId, actorId);
        GroupMember target = memberRepository.findByGroupIdAndUserId(groupId, targetId)
                .orElseThrow(() -> ApiException.notFound("MEMBER_NOT_FOUND", "Group member not found"));
        ensureSettledBalance(groupId, targetId);
        ensureCanRemove(groupId, target);
        memberRepository.delete(target);
        activityLogService.record(groupId, actorId, ActivityType.MEMBER_REMOVED,
                "MEMBER", targetId, "A member was removed");
    }

    @Transactional
    public void changeRole(Long groupId, Long actorId, Long targetId, GroupRole role) {
        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));
        requireAdmin(groupId, actorId);
        GroupMember target = memberRepository.findByGroupIdAndUserId(groupId, targetId)
                .orElseThrow(() -> ApiException.notFound("MEMBER_NOT_FOUND", "Group member not found"));
        if (role == null) {
            throw ApiException.badRequest("INVALID_ROLE", "Role must be ADMIN or MEMBER");
        }
        if (target.getRole() == GroupRole.ADMIN && role == GroupRole.MEMBER
                && countAdmins(groupId) == 1 && memberRepository.countByGroupId(groupId) > 1) {
            throw ApiException.conflict("LAST_ADMIN",
                    "The last admin cannot be demoted while other members remain");
        }
        if (target.getRole() != role) {
            target.setRole(role);
            memberRepository.save(target);
            activityLogService.record(groupId, actorId, ActivityType.MEMBER_ROLE_CHANGED,
                    "MEMBER", targetId, "A member's role changed");
        }
    }

    private GroupMember requireAdmin(Long groupId, Long userId) {
        GroupMember actor = memberRepository.findByGroupIdAndUserId(groupId, userId)
                .orElseThrow(() -> ApiException.forbidden("NOT_MEMBER", "You are not a member of this group"));
        if (actor.getRole() != GroupRole.ADMIN) {
            throw ApiException.forbidden("NOT_ALLOWED", "Only a group admin can manage members");
        }
        return actor;
    }

    private void ensureSettledBalance(Long groupId, Long userId) {
        BigDecimal netBalance = settlementService.getMemberBalances(groupId).stream()
                .filter(balance -> balance.getUserId().equals(userId))
                .map(MemberBalanceDto::getNetBalance)
                .findFirst()
                .orElseThrow(() -> ApiException.forbidden("NOT_MEMBER", "You are not a member of this group"));
        if (netBalance.abs().compareTo(MAX_SETTLED_BALANCE) > 0) {
            throw ApiException.conflict("BALANCE_NOT_SETTLED",
                    "Settle this member's balance before changing group membership");
        }
    }

    private void ensureCanRemove(Long groupId, GroupMember target) {
        long memberCount = memberRepository.countByGroupId(groupId);
        if (memberCount <= 1) {
            throw ApiException.conflict("LAST_MEMBER", "The last group member cannot leave or be removed");
        }
        if (target.getRole() == GroupRole.ADMIN && countAdmins(groupId) == 1) {
            throw ApiException.conflict("LAST_ADMIN",
                    "The last admin cannot leave or be removed while other members remain");
        }
    }

    private long countAdmins(Long groupId) {
        return memberRepository.findByGroupId(groupId).stream()
                .filter(member -> member.getRole() == GroupRole.ADMIN)
                .count();
    }
}
