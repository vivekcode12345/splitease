package com.splitease.expense;

import com.splitease.common.exception.ApiException;
import com.splitease.activity.ActivityLogService;
import com.splitease.activity.ActivityType;
import com.splitease.common.dto.PageEnvelope;
import com.splitease.common.dto.Pagination;
import com.splitease.common.idempotency.IdempotencyResult;
import com.splitease.common.idempotency.IdempotencyService;
import com.splitease.expense.dto.CreateExpenseRequest;
import com.splitease.expense.dto.CreateExpenseSplitRequest;
import com.splitease.expense.dto.ExpenseResponse;
import com.splitease.expense.dto.ExpenseSplitResponse;
import com.splitease.expense.dto.UpdateExpenseRequest;
import com.splitease.group.ExpenseGroup;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMember;
import com.splitease.group.GroupRole;
import com.splitease.group.GroupMemberRepository;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExpenseService {

    private static final BigDecimal MAX_TOTAL_AMOUNT = new BigDecimal("10000000.00");

    private final ExpenseRepository expenseRepository;
    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final UserRepository userRepository;
    private final IdempotencyService idempotencyService;
    private final ActivityLogService activityLogService;

    @Transactional
    public ExpenseResponse createExpense(Long groupId, Long currentUserId, CreateExpenseRequest request) {
        return createExpenseInternal(groupId, currentUserId, request, null).body();
    }

    @Transactional
    public IdempotencyResult<ExpenseResponse> createExpense(
            Long groupId,
            Long currentUserId,
            CreateExpenseRequest request,
            String idempotencyKey) {
        return createExpenseInternal(groupId, currentUserId, request, idempotencyKey);
    }

    private IdempotencyResult<ExpenseResponse> createExpenseInternal(
            Long groupId,
            Long currentUserId,
            CreateExpenseRequest request,
            String idempotencyKey) {
        validateExpenseRequest(request);

        ExpenseGroup group = groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));

        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }

        java.util.function.Supplier<ExpenseResponse> action = () -> {
            List<ExpenseSplit> splits = computeSplitsForGroup(groupId, request);
            User paidByUser = userRepository.getReferenceById(request.getPaidBy());
            User createdByUser = userRepository.getReferenceById(currentUserId);
            Expense expense = Expense.builder()
                    .group(group)
                    .paidBy(paidByUser)
                    .createdBy(createdByUser)
                    .description(request.getDescription())
                    .totalAmount(request.getTotalAmount())
                    .splitType(request.getSplitType())
                    .category(request.getCategory())
                    .splits(splits)
                    .build();

            splits.forEach(split -> split.setExpense(expense));
            Expense saved = expenseRepository.save(expense);
            activityLogService.record(groupId, currentUserId, ActivityType.EXPENSE_CREATED,
                    "EXPENSE", saved.getId(), "Expense created");
            return toResponse(saved);
        };
        if (idempotencyKey == null) {
            return new IdempotencyResult<>(200, action.get());
        }
        return idempotencyService.execute(
                currentUserId,
                idempotencyKey,
                "/v1/groups/" + groupId + "/expenses",
                request,
                ExpenseResponse.class,
                action);
    }

    @Transactional
    public ExpenseResponse editExpense(
            Long groupId,
            Long expenseId,
            Long currentUserId,
            UpdateExpenseRequest request) {
        validateUpdateRequest(request);

        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));
        Expense expense = expenseRepository.findByIdAndGroupId(expenseId, groupId)
                .orElseThrow(() -> ApiException.notFound("EXPENSE_NOT_FOUND", "Expense not found"));

        boolean isCreator = expense.getCreatedBy() != null
                && currentUserId.equals(expense.getCreatedBy().getId());
        boolean isAdmin = !isCreator && groupMemberRepository.findByGroupIdAndUserId(groupId, currentUserId)
                .map(member -> member.getRole() == GroupRole.ADMIN)
                .orElse(false);
        if (!isCreator && !isAdmin) {
            throw ApiException.forbidden("NOT_ALLOWED",
                    "Only the expense creator or a group admin can edit this expense");
        }

        if (!Objects.equals(expense.getVersion(), request.getVersion())) {
            throw expenseVersionConflict();
        }

        List<ExpenseSplit> updatedSplits = computeSplitsForGroup(groupId, request);
        expense.setDescription(request.getDescription());
        expense.setTotalAmount(request.getTotalAmount());
        expense.setCategory(request.getCategory());
        expense.setPaidBy(userRepository.getReferenceById(request.getPaidBy()));
        expense.setSplitType(request.getSplitType());
        expense.setUpdatedBy(userRepository.getReferenceById(currentUserId));
        replaceSplits(expense, updatedSplits);

        Expense saved = expenseRepository.saveAndFlush(expense);
        activityLogService.record(groupId, currentUserId, ActivityType.EXPENSE_EDITED,
                "EXPENSE", saved.getId(), "Expense updated");
        return toResponse(saved);
    }

    public PageEnvelope<ExpenseResponse> getExpenses(
            Long groupId,
            Long currentUserId,
            ExpenseFilters filters,
            Pagination pagination) {
        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }
        var page = expenseRepository.searchIds(groupId, filters, pagination.pageable());
        Map<Long, Expense> expensesById = expenseRepository.findPageWithDetails(page.getContent()).stream()
                .collect(Collectors.toMap(Expense::getId, Function.identity()));
        List<ExpenseResponse> content = page.getContent().stream()
                .map(expensesById::get)
                .map(this::toResponse)
                .toList();
        return PageEnvelope.of(content, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    public List<ExpenseResponse> getExportPage(Long groupId, Long currentUserId, ExpenseFilters filters,
                                               int pageNumber, int pageSize) {
        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }
        var pageable = PageRequest.of(pageNumber, pageSize,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        var page = expenseRepository.searchIds(groupId, filters, pageable);
        Map<Long, Expense> expensesById = expenseRepository.findPageWithDetails(page.getContent()).stream()
                .collect(Collectors.toMap(Expense::getId, Function.identity()));
        return page.getContent().stream().map(expensesById::get).map(this::toResponse).toList();
    }

    @Transactional
    public void deleteExpense(Long groupId, Long expenseId, Long currentUserId) {
        groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));
        Expense expense = expenseRepository.findByIdAndGroupId(expenseId, groupId)
                .orElseThrow(() -> ApiException.notFound("EXPENSE_NOT_FOUND", "Expense not found"));

        boolean isCreator = expense.getCreatedBy().getId().equals(currentUserId);
        boolean isAdmin = groupMemberRepository.findByGroupIdAndUserId(groupId, currentUserId)
                .map(m -> m.getRole() == GroupRole.ADMIN)
                .orElse(false);

        if (!isCreator && !isAdmin) {
            throw ApiException.forbidden("NOT_ALLOWED",
                    "Only the expense creator or a group admin can delete this expense");
        }

        expenseRepository.delete(expense);
        activityLogService.record(groupId, currentUserId, ActivityType.EXPENSE_DELETED,
                "EXPENSE", expenseId, "Expense deleted");
    }

    /* ------------------------- Split computation ------------------------- */

    private List<ExpenseSplit> computeSplits(CreateExpenseRequest request, List<Long> participantIds) {
        BigDecimal total = request.getTotalAmount();
        List<ExpenseSplit> splits = new ArrayList<>();

        switch (request.getSplitType()) {
            case EQUAL -> computeEqualSplits(total, participantIds, splits);
            case EXACT -> computeExactSplits(request, total, splits);
            case PERCENTAGE -> computePercentageSplits(request, total, splits);
        }

        return splits;
    }

    private List<ExpenseSplit> computeSplitsForGroup(Long groupId, CreateExpenseRequest request) {
        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, request.getPaidBy())) {
            throw ApiException.badRequest("INVALID_PAID_BY", "Paid-by user is not a member of this group");
        }

        List<CreateExpenseSplitRequest> splitRequests = request.getSplits();
        List<Long> participantIds;
        if (splitRequests == null || splitRequests.isEmpty()) {
            participantIds = groupMemberRepository.findByGroupId(groupId).stream()
                    .map(GroupMember::getUserId)
                    .toList();
        } else {
            participantIds = splitRequests.stream()
                    .map(CreateExpenseSplitRequest::getUserId)
                    .toList();
            for (Long userId : participantIds) {
                if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, userId)) {
                    throw ApiException.badRequest("INVALID_PARTICIPANT",
                            "User " + userId + " is not a member of this group");
                }
            }
        }

        if (participantIds.isEmpty()) {
            throw ApiException.badRequest("NO_PARTICIPANTS", "Group has no members to split with");
        }
        return computeSplits(request, participantIds);
    }

    private void replaceSplits(Expense expense, List<ExpenseSplit> replacements) {
        List<ExpenseSplit> managedSplits = expense.getSplits();
        managedSplits.clear();
        expenseRepository.flush();
        replacements.forEach(split -> {
            split.setExpense(expense);
            managedSplits.add(split);
        });
    }

    private void validateExpenseRequest(CreateExpenseRequest request) {
        if (request == null || request.getTotalAmount() == null
                || request.getTotalAmount().signum() <= 0
                || request.getTotalAmount().scale() > 2
                || request.getTotalAmount().compareTo(MAX_TOTAL_AMOUNT) > 0) {
            throw ApiException.badRequest("INVALID_TOTAL_AMOUNT",
                    "Total amount must be positive, have at most 2 decimal places, and not exceed 10000000.00");
        }
        if (request.getSplitType() == null) {
            throw ApiException.badRequest("INVALID_SPLIT_TYPE", "Split type is required");
        }

        List<CreateExpenseSplitRequest> splitRequests = request.getSplits();
        if (request.getSplitType() != SplitType.EQUAL
                && (splitRequests == null || splitRequests.isEmpty())) {
            throw ApiException.badRequest("SPLITS_REQUIRED", "At least one split is required");
        }
        if (splitRequests == null) {
            return;
        }

        Set<Long> participantIds = new HashSet<>();
        for (CreateExpenseSplitRequest split : splitRequests) {
            if (split == null || split.getUserId() == null) {
                throw ApiException.badRequest("INVALID_PARTICIPANT", "Each split requires a user ID");
            }
            if (!participantIds.add(split.getUserId())) {
                throw ApiException.badRequest("DUPLICATE_PARTICIPANT",
                        "A participant can only appear once in the splits");
            }

            if (request.getSplitType() == SplitType.EXACT
                    && (split.getOwedAmount() == null || split.getOwedAmount().signum() <= 0)) {
                throw ApiException.badRequest("INVALID_SPLIT_AMOUNT",
                        "Each exact split amount must be greater than zero");
            }
            if (request.getSplitType() == SplitType.PERCENTAGE
                    && (split.getPercentage() == null
                    || split.getPercentage().signum() <= 0
                    || split.getPercentage().compareTo(new BigDecimal("100")) > 0)) {
                throw ApiException.badRequest("INVALID_SPLIT_PERCENTAGE",
                        "Each percentage must be greater than zero and at most 100");
            }
        }
    }

    private void validateUpdateRequest(UpdateExpenseRequest request) {
        if (request == null || request.getVersion() == null) {
            throw ApiException.badRequest("INVALID_EXPENSE_VERSION", "Expense version is required");
        }
        validateExpenseRequest(request);
    }

    private ApiException expenseVersionConflict() {
        return ApiException.conflict("EXPENSE_VERSION_CONFLICT",
                "This expense was updated by someone else. Reload it and try again.");
    }

    private void computeEqualSplits(BigDecimal total, List<Long> participantIds,
                                    List<ExpenseSplit> splits) {
        int n = participantIds.size();
        BigDecimal base = total.divide(new BigDecimal(n), 2, RoundingMode.HALF_UP);
        BigDecimal remainder = total.subtract(base.multiply(new BigDecimal(n)));

        for (int i = 0; i < participantIds.size(); i++) {
            BigDecimal amount = base;
            if (i == 0) {
                amount = amount.add(remainder);
            }
            splits.add(ExpenseSplit.builder()
                    .user(userRepository.getReferenceById(participantIds.get(i)))
                    .owedAmount(amount)
                    .build());
        }
    }

    private void computeExactSplits(CreateExpenseRequest request, BigDecimal total,
                                    List<ExpenseSplit> splits) {
        BigDecimal sum = request.getSplits().stream()
                .map(CreateExpenseSplitRequest::getOwedAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (sum.compareTo(total) != 0) {
            throw ApiException.badRequest("SPLIT_SUM_MISMATCH",
                    "Sum of exact split amounts must equal the total amount");
        }

        for (CreateExpenseSplitRequest sr : request.getSplits()) {
            splits.add(ExpenseSplit.builder()
                    .user(userRepository.getReferenceById(sr.getUserId()))
                    .owedAmount(sr.getOwedAmount())
                    .build());
        }
    }

    private void computePercentageSplits(CreateExpenseRequest request, BigDecimal total,
                                         List<ExpenseSplit> splits) {
        List<CreateExpenseSplitRequest> splitRequests = request.getSplits();

        BigDecimal pctSum = splitRequests.stream()
                .map(CreateExpenseSplitRequest::getPercentage)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (pctSum.compareTo(new BigDecimal("100.00")) != 0) {
            throw ApiException.badRequest("PERCENTAGE_SUM_MISMATCH",
                    "Percentages must sum to 100.00");
        }

        BigDecimal runningSubtract = BigDecimal.ZERO;
        int lastIdx = splitRequests.size() - 1;

        for (int i = 0; i < splitRequests.size(); i++) {
            CreateExpenseSplitRequest sr = splitRequests.get(i);
            BigDecimal amount;
            if (i == lastIdx) {
                amount = total.subtract(runningSubtract);
            } else {
                amount = total.multiply(sr.getPercentage())
                        .divide(new BigDecimal(100), 2, RoundingMode.HALF_UP);
                runningSubtract = runningSubtract.add(amount);
            }
            splits.add(ExpenseSplit.builder()
                    .user(userRepository.getReferenceById(sr.getUserId()))
                    .owedAmount(amount)
                    .percentage(sr.getPercentage())
                    .build());
        }
    }

    /* ------------------------- Response mapping ------------------------- */

    private ExpenseResponse toResponse(Expense expense) {
        List<ExpenseSplitResponse> splitResponses = expense.getSplits().stream()
                .map(s -> ExpenseSplitResponse.builder()
                        .id(s.getId())
                        .userId(s.getUser().getId())
                        .userName(s.getUser().getName())
                        .owedAmount(s.getOwedAmount())
                        .percentage(s.getPercentage())
                        .build())
                .toList();

        return ExpenseResponse.builder()
                .id(expense.getId())
                .description(expense.getDescription())
                .totalAmount(expense.getTotalAmount())
                .splitType(expense.getSplitType())
                .category(expense.getCategory())
                .paidBy(expense.getPaidBy().getId())
                .paidByName(expense.getPaidBy().getName())
                .createdBy(ExpenseResponse.Creator.builder()
                        .id(expense.getCreatedBy().getId())
                        .name(expense.getCreatedBy().getName())
                        .build())
                .splits(splitResponses)
                .createdAt(expense.getCreatedAt())
                .version(expense.getVersion())
                .updatedAt(expense.getUpdatedAt())
                .updatedBy(expense.getUpdatedBy() == null ? null : ExpenseResponse.Updater.builder()
                        .id(expense.getUpdatedBy().getId())
                        .name(expense.getUpdatedBy().getName())
                        .build())
                .build();
    }
}