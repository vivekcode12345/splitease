package com.splitease.activity;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    @EntityGraph(attributePaths = "actor")
    Page<ActivityLog> findByGroup_IdOrderByCreatedAtDescIdDesc(Long groupId, Pageable pageable);

    long countByGroup_IdAndType(Long groupId, ActivityType type);

    long countByGroup_Id(Long groupId);
}
