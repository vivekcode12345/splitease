package com.splitease.activity;

import com.splitease.common.dto.PageEnvelope;
import com.splitease.common.dto.Pagination;
import com.splitease.common.exception.ApiException;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMemberRepository;
import com.splitease.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ActivityLogService {

    private final ActivityLogRepository activityRepository;
    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository memberRepository;
    private final UserRepository userRepository;

    @Transactional
    public void record(
            Long groupId,
            Long actorId,
            ActivityType type,
            String entityType,
            Long entityId,
            String summary) {
        ActivityLog activity = ActivityLog.builder()
                .group(groupRepository.getReferenceById(groupId))
                .actor(userRepository.getReferenceById(actorId))
                .type(type)
                .entityType(entityType)
                .entityId(entityId)
                .summary(summary)
                .build();
        activityRepository.save(activity);
    }

    public PageEnvelope<ActivityResponse> list(Long groupId, Long currentUserId, Pagination pagination) {
        if (!memberRepository.existsByGroupIdAndUserId(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }
        var page = activityRepository.findByGroup_IdOrderByCreatedAtDescIdDesc(
                groupId, pagination.pageable());
        return PageEnvelope.of(page.getContent().stream().map(ActivityResponse::from).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements());
    }

    public static Pagination activityPagination(String page, String size) {
        return Pagination.custom(page, size, "createdAt", Sort.Direction.DESC);
    }
}
