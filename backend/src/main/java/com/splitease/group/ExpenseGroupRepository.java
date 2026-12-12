package com.splitease.group;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExpenseGroupRepository extends JpaRepository<ExpenseGroup, Long> {
    Optional<ExpenseGroup> findByInviteCode(String inviteCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "1000"))
    @Query("SELECT g FROM ExpenseGroup g WHERE g.id = :groupId")
    Optional<ExpenseGroup> findByIdForUpdate(@Param("groupId") Long groupId);

    @Query("SELECT g FROM ExpenseGroup g JOIN GroupMember m ON g.id = m.groupId WHERE m.userId = :userId")
    List<ExpenseGroup> findByUserId(@Param("userId") Long userId);

    boolean existsByInviteCode(String inviteCode);
}