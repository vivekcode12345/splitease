package com.splitease.activity;

import java.time.Instant;

public record ActivityResponse(
        Long id,
        String type,
        String entityType,
        Long entityId,
        String summary,
        Actor actor,
        Instant createdAt) {

    public record Actor(Long id, String name) {
    }

    public static ActivityResponse from(ActivityLog activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getType().name(),
                activity.getEntityType(),
                activity.getEntityId(),
                activity.getSummary(),
                new Actor(activity.getActor().getId(), activity.getActor().getName()),
                activity.getCreatedAt());
    }
}
