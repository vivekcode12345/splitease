package com.splitease.settlement;

import com.splitease.common.exception.ApiException;
import com.splitease.activity.ActivityLogService;
import com.splitease.activity.ActivityType;
import com.splitease.common.dto.PageEnvelope;
import com.splitease.common.dto.Pagination;
import com.splitease.common.idempotency.IdempotencyResult;
import com.splitease.common.idempotency.IdempotencyService;
import com.splitease.expense.ExpenseSplitRepository;
import com.splitease.expense.ExpenseRepository;
import com.splitease.group.ExpenseGroup;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMember;
import com.splitease.group.GroupMemberRepository;
import com.splitease.group.GroupRole;
import com.splitease.settlement.dto.BalanceResponse;
import com.splitease.settlement.dto.BalancesResponse;
import com.splitease.settlement.dto.CategorySummaryResponse;
import com.splitease.settlement.dto.CreateSettlementRequest;
import com.splitease.settlement.dto.DebtSimplificationResult;
import com.splitease.settlement.dto.MemberBalanceDto;
import com.splitease.settlement.dto.SettlementResponse;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettlementService {

    private final SettlementRepository settlementRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final UserRepository userRepository;
    private final DebtSimplificationService debtSimplificationService;
    private final IdempotencyService idempotencyService;
    private final ActivityLogService activityLogService;

    @Transactional
    public SettlementResponse createSettlement(Long groupId, Long currentUserId,
                                               CreateSettlementRequest request) {
        return createSettlementInternal(groupId, currentUserId, request, null).body();
    }

    @Transactional
    public IdempotencyResult<SettlementResponse> createSettlement(
            Long groupId,
            Long currentUserId,
            CreateSettlementRequest request,
            String idempotencyKey) {
        return createSettlementInternal(groupId, currentUserId, request, idempotencyKey);
    }

    private IdempotencyResult<SettlementResponse> createSettlementInternal(
            Long groupId,
            Long currentUserId,
            CreateSettlementRequest request,
            String idempotencyKey) {
        if (request == null || request.getPayerId() == null || request.getPayeeId() == null) {
            throw ApiException.badRequest("INVALID_SETTLEMENT", "Payer and payee are required");
        }
        if (request.getAmount() == null || request.getAmount().signum() <= 0) {
            throw ApiException.badRequest("INVALID_SETTLEMENT_AMOUNT", "Settlement amount must be greater than zero");
        }

        ExpenseGroup group = groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> ApiException.notFound("GROUP_NOT_FOUND", "Group not found"));

        GroupMember actor = groupMemberRepository.findByGroupIdAndUserId(groupId, currentUserId)
                .orElseThrow(() -> ApiException.forbidden("NOT_MEMBER", "You are not a member of this group"));

        if (request.getPayerId().equals(request.getPayeeId())) {
            throw ApiException.badRequest("SAME_USER", "Payer and payee must be different users");
        }

        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, request.getPayerId())) {
            throw ApiException.badRequest("INVALID_PAYER", "Payer is not a member of this group");
        }

        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, request.getPayeeId())) {
            throw ApiException.badRequest("INVALID_PAYEE", "Payee is not a member of this group");
        }

        boolean isPayerOrPayee = currentUserId.equals(request.getPayerId())
                || currentUserId.equals(request.getPayeeId());
        if (!isPayerOrPayee && actor.getRole() != GroupRole.ADMIN) {
            throw ApiException.forbidden("NOT_ALLOWED",
                    "Only the payer, payee, or a group admin can record a settlement");
        }

        Supplier<SettlementResponse> action = () -> {
            Map<Long, BigDecimal> balances = new HashMap<>();
            for (MemberBalanceDto balance : getMemberBalances(groupId)) {
                balances.put(balance.getUserId(), balance.getNetBalance());
            }
            BigDecimal payerBalance = balances.get(request.getPayerId());
            BigDecimal payeeBalance = balances.get(request.getPayeeId());
            if (payerBalance == null || payeeBalance == null
                    || payerBalance.signum() >= 0 || payeeBalance.signum() <= 0) {
                throw ApiException.badRequest("NOTHING_OWED",
                        "The payer must owe money and the payee must be owed money");
            }
            BigDecimal maxAmount = payerBalance.abs().min(payeeBalance);
            if (request.getAmount().compareTo(maxAmount) > 0) {
                throw ApiException.badRequest("OVERPAYMENT",
                        "Settlement amount cannot exceed the payer's debt or the payee's credit");
            }

            User payer = userRepository.getReferenceById(request.getPayerId());
            User payee = userRepository.getReferenceById(request.getPayeeId());
            Settlement settlement = Settlement.builder()
                    .group(group)
                    .payer(payer)
                    .payee(payee)
                    .amount(request.getAmount())
                    .notes(request.getNotes())
                    .settledAt(Instant.now())
                    .build();
            Settlement saved = settlementRepository.save(settlement);
            activityLogService.record(groupId, currentUserId, ActivityType.SETTLEMENT_CREATED,
                    "SETTLEMENT", saved.getId(), "Settlement recorded");
            return toResponse(saved);
        };
        if (idempotencyKey == null) {
            return new IdempotencyResult<>(200, action.get());
        }
        return idempotencyService.execute(
                currentUserId,
                idempotencyKey,
                "/v1/groups/" + groupId + "/settlements",
                request,
                SettlementResponse.class,
                action);
    }

    public PageEnvelope<SettlementResponse> getSettlements(
            Long groupId,
            Long currentUserId,
            Pagination pagination) {
        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }
        var page = settlementRepository.findIdsByGroupId(groupId, pagination.pageable());
        Map<Long, Settlement> settlementsById = settlementRepository.findPageWithUsersByIdIn(page.getContent())
                .stream()
                .collect(Collectors.toMap(Settlement::getId, Function.identity()));
        List<SettlementResponse> content = page.getContent().stream()
                .map(settlementsById::get)
                .map(this::toResponse)
                .toList();
        return PageEnvelope.of(content, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    public BalancesResponse getBalances(Long groupId, Long currentUserId) {
        if (!groupMemberRepository.existsByGroupIdAndUserId(groupId, currentUserId)) {
            throw ApiException.forbidden("NOT_MEMBER", "You are not a member of this group");
        }

        List<GroupMember> members = groupMemberRepository.findByGroupId(groupId);
        List<BalanceResponse> balanceResponses = calculateMemberBalances(groupId, members);

        List<CategorySummaryResponse> categorySummary = expenseRepository.categorySummary(groupId).stream()
                .map(row -> CategorySummaryResponse.builder()
                        .category((String) row[0])
                        .total((BigDecimal) row[1])
                        .build())
                .toList();

        return BalancesResponse.builder()
                .members(balanceResponses)
                .categorySummary(categorySummary)
                .build();
    }

    /**
     * Fetches each group member's net balance as a {@link MemberBalanceDto} list,
     * suitable for debt simplification. Does NOT perform auth checks (caller is
     * responsible for authorization).
     */
    public List<MemberBalanceDto> getMemberBalances(Long groupId) {
        List<GroupMember> members = groupMemberRepository.findByGroupId(groupId);
        return calculateMemberBalances(groupId, members).stream()
                .map(balance -> MemberBalanceDto.builder()
                        .userId(balance.getUserId())
                        .name(balance.getName())
                        .netBalance(balance.getNetBalance())
                        .build())
                .toList();
    }

    private List<BalanceResponse> calculateMemberBalances(Long groupId, List<GroupMember> members) {
        if (members.isEmpty()) {
            return List.of();
        }

        List<Long> memberIds = members.stream().map(GroupMember::getUserId).toList();
        Map<Long, User> usersById = new HashMap<>();
        userRepository.findAllById(memberIds)
                .forEach(user -> usersById.put(user.getId(), user));

        Map<Long, BigDecimal> totalPaid = totalsByMember(expenseRepository.totalPaidByMember(groupId));
        Map<Long, BigDecimal> totalOwed = totalsByMember(expenseSplitRepository.totalOwedByMember(groupId));
        Map<Long, BigDecimal> settlementsPaid = totalsByMember(settlementRepository.totalPaidByMember(groupId));
        Map<Long, BigDecimal> settlementsReceived = totalsByMember(settlementRepository.totalReceivedByMember(groupId));

        return members.stream()
                .map(member -> {
                    Long userId = member.getUserId();
                    User user = usersById.get(userId);
                    if (user == null) {
                        throw new IllegalStateException("Missing user for group member " + userId);
                    }

                    BigDecimal paid = totalPaid.getOrDefault(userId, BigDecimal.ZERO);
                    BigDecimal owed = totalOwed.getOrDefault(userId, BigDecimal.ZERO);
                    BigDecimal settledPaid = settlementsPaid.getOrDefault(userId, BigDecimal.ZERO);
                    BigDecimal settledReceived = settlementsReceived.getOrDefault(userId, BigDecimal.ZERO);
                    BigDecimal netBalance = paid.add(settledPaid).subtract(owed.add(settledReceived));

                    return BalanceResponse.builder()
                            .userId(userId)
                            .name(user.getName())
                            .totalPaid(paid)
                            .totalOwed(owed)
                            .netBalance(netBalance)
                            .build();
                })
                .sorted((a, b) -> b.getNetBalance().compareTo(a.getNetBalance()))
                .toList();
    }

    private Map<Long, BigDecimal> totalsByMember(List<Object[]> rows) {
        Map<Long, BigDecimal> totals = new HashMap<>();
        for (Object[] row : rows) {
            totals.put(((Number) row[0]).longValue(), (BigDecimal) row[1]);
        }
        return totals;
    }

    /**
     * Runs the greedy min-cash-flow heuristic for a group.
     */
    public DebtSimplificationResult simplifyGroupDebts(Long groupId) {
        List<MemberBalanceDto> balances = getMemberBalances(groupId);
        List<PairwiseDebt> pairwiseDebts = new ArrayList<>(
                expenseSplitRepository.pairwiseDebtsByGroup(groupId));
        pairwiseDebts.addAll(settlementRepository.pairwiseSettlementsByGroup(groupId));
        return debtSimplificationService.simplifyDebts(balances, pairwiseDebts);
    }

    public boolean isMember(Long groupId, Long userId) {
        return groupMemberRepository.existsByGroupIdAndUserId(groupId, userId);
    }

    /* ------------------------- Response mapping ------------------------- */

    private SettlementResponse toResponse(Settlement settlement) {
        return SettlementResponse.builder()
                .id(settlement.getId())
                .payerId(settlement.getPayer().getId())
                .payerName(settlement.getPayer().getName())
                .payeeId(settlement.getPayee().getId())
                .payeeName(settlement.getPayee().getName())
                .amount(settlement.getAmount())
                .notes(settlement.getNotes())
                .settledAt(settlement.getSettledAt())
                .build();
    }
}