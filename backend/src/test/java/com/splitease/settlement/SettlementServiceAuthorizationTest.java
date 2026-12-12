package com.splitease.settlement;

import com.splitease.common.exception.ApiException;
import com.splitease.activity.ActivityLogService;
import com.splitease.expense.ExpenseRepository;
import com.splitease.expense.ExpenseSplitRepository;
import com.splitease.group.ExpenseGroup;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMember;
import com.splitease.group.GroupMemberRepository;
import com.splitease.group.GroupRole;
import com.splitease.settlement.dto.CreateSettlementRequest;
import com.splitease.settlement.dto.SettlementResponse;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettlementServiceAuthorizationTest {

    private static final Long GROUP_ID = 10L;
    private static final Long PAYER_ID = 1L;
    private static final Long PAYEE_ID = 2L;
    private static final Long ADMIN_ID = 3L;

    @Mock private SettlementRepository settlementRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private ExpenseSplitRepository expenseSplitRepository;
    @Mock private ExpenseGroupRepository groupRepository;
    @Mock private GroupMemberRepository groupMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private DebtSimplificationService debtSimplificationService;
    @Mock private ActivityLogService activityLogService;

    @InjectMocks
    private SettlementService settlementService;

    private void arrangeMembership(Long actorId, GroupRole actorRole) {
        when(groupRepository.findByIdForUpdate(GROUP_ID))
                .thenReturn(Optional.of(ExpenseGroup.builder().id(GROUP_ID).name("Test").build()));
        when(groupMemberRepository.findByGroupIdAndUserId(GROUP_ID, actorId))
                .thenReturn(Optional.of(GroupMember.builder()
                        .groupId(GROUP_ID).userId(actorId).role(actorRole).build()));
        when(groupMemberRepository.existsByGroupIdAndUserId(GROUP_ID, PAYER_ID)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(GROUP_ID, PAYEE_ID)).thenReturn(true);
    }

    private void arrangeBalances(BigDecimal payerBalance, BigDecimal payeeBalance) {
        when(groupMemberRepository.findByGroupId(GROUP_ID)).thenReturn(List.of(
                GroupMember.builder().groupId(GROUP_ID).userId(PAYER_ID).role(GroupRole.MEMBER).build(),
                GroupMember.builder().groupId(GROUP_ID).userId(PAYEE_ID).role(GroupRole.MEMBER).build()));
        List<Object[]> paidRows = new ArrayList<>();
        List<Object[]> owedRows = new ArrayList<>();
        addBalanceRows(PAYER_ID, payerBalance, paidRows, owedRows);
        addBalanceRows(PAYEE_ID, payeeBalance, paidRows, owedRows);
        when(expenseRepository.totalPaidByMember(GROUP_ID)).thenReturn(paidRows);
        when(expenseSplitRepository.totalOwedByMember(GROUP_ID)).thenReturn(owedRows);
        when(settlementRepository.totalPaidByMember(GROUP_ID)).thenReturn(List.of());
        when(settlementRepository.totalReceivedByMember(GROUP_ID)).thenReturn(List.of());
        when(userRepository.findAllById(List.of(PAYER_ID, PAYEE_ID)))
                .thenReturn(List.of(user(PAYER_ID, "Payer"), user(PAYEE_ID, "Payee")));
    }

    private void arrangeSettlementUsers() {
        when(userRepository.getReferenceById(PAYER_ID)).thenReturn(user(PAYER_ID, "Payer"));
        when(userRepository.getReferenceById(PAYEE_ID)).thenReturn(user(PAYEE_ID, "Payee"));
    }

    private void arrangeSettlementSave() {
        when(settlementRepository.save(any(Settlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static void addBalanceRows(Long userId, BigDecimal netBalance,
                                       List<Object[]> paidRows, List<Object[]> owedRows) {
        if (netBalance.signum() > 0) {
            paidRows.add(new Object[]{userId, netBalance});
        } else if (netBalance.signum() < 0) {
            owedRows.add(new Object[]{userId, netBalance.abs()});
        }
    }

    private static User user(Long id, String name) {
        return User.builder().id(id).name(name).email(name.toLowerCase() + "@test.com").build();
    }

    private static CreateSettlementRequest request(String amount) {
        return CreateSettlementRequest.builder()
                .payerId(PAYER_ID)
                .payeeId(PAYEE_ID)
                .amount(new BigDecimal(amount))
                .build();
    }

    private void assertApiError(Runnable action, int status, String code) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(status);
                    assertThat(exception.getCode()).isEqualTo(code);
                });
    }

    @Test
    void payerCanRecordSettlementUpToTheSmallerCurrentBalance() {
        arrangeMembership(PAYER_ID, GroupRole.MEMBER);
        arrangeBalances(new BigDecimal("-50.00"), new BigDecimal("40.00"));
        arrangeSettlementUsers();
        arrangeSettlementSave();

        SettlementResponse response = settlementService.createSettlement(
                GROUP_ID, PAYER_ID, request("40.00"));

        assertThat(response.getAmount()).isEqualByComparingTo("40.00");
        verify(settlementRepository).save(any(Settlement.class));
    }

    @Test
    void payeeCanRecordSettlement() {
        arrangeMembership(PAYEE_ID, GroupRole.MEMBER);
        arrangeBalances(new BigDecimal("-50.00"), new BigDecimal("40.00"));
        arrangeSettlementUsers();
        arrangeSettlementSave();

        SettlementResponse response = settlementService.createSettlement(
                GROUP_ID, PAYEE_ID, request("20.00"));

        assertThat(response.getAmount()).isEqualByComparingTo("20.00");
        verify(settlementRepository).save(any(Settlement.class));
    }

    @Test
    void adminCanRecordSettlementForOtherMembers() {
        arrangeMembership(ADMIN_ID, GroupRole.ADMIN);
        arrangeBalances(new BigDecimal("-50.00"), new BigDecimal("40.00"));
        arrangeSettlementUsers();
        arrangeSettlementSave();

        settlementService.createSettlement(GROUP_ID, ADMIN_ID, request("20.00"));

        verify(settlementRepository).save(any(Settlement.class));
    }

    @Test
    void unrelatedMemberCannotRecordSettlement() {
        arrangeMembership(ADMIN_ID, GroupRole.MEMBER);

        assertApiError(() -> settlementService.createSettlement(
                GROUP_ID, ADMIN_ID, request("20.00")), 403, "NOT_ALLOWED");
        verify(settlementRepository, never()).save(any(Settlement.class));
    }

    @Test
    void settlementIsRejectedWhenPayerDoesNotOwe() {
        arrangeMembership(PAYER_ID, GroupRole.MEMBER);
        arrangeBalances(BigDecimal.ZERO, new BigDecimal("40.00"));

        assertApiError(() -> settlementService.createSettlement(
                GROUP_ID, PAYER_ID, request("10.00")), 400, "NOTHING_OWED");
        verify(settlementRepository, never()).save(any(Settlement.class));
    }

    @Test
    void settlementIsRejectedWhenPayeeIsNotOwed() {
        arrangeMembership(PAYER_ID, GroupRole.MEMBER);
        arrangeBalances(new BigDecimal("-50.00"), BigDecimal.ZERO);

        assertApiError(() -> settlementService.createSettlement(
                GROUP_ID, PAYER_ID, request("10.00")), 400, "NOTHING_OWED");
        verify(settlementRepository, never()).save(any(Settlement.class));
    }

    @Test
    void settlementCannotExceedEitherCurrentBalance() {
        arrangeMembership(PAYER_ID, GroupRole.MEMBER);
        arrangeBalances(new BigDecimal("-50.00"), new BigDecimal("40.00"));

        assertApiError(() -> settlementService.createSettlement(
                GROUP_ID, PAYER_ID, request("40.01")), 400, "OVERPAYMENT");
        verify(settlementRepository, never()).save(any(Settlement.class));
    }

    @Test
    void settlementCannotExceedPayerDebtWhenItIsTheSmallerLimit() {
        arrangeMembership(PAYER_ID, GroupRole.MEMBER);
        arrangeBalances(new BigDecimal("-25.00"), new BigDecimal("40.00"));

        assertApiError(() -> settlementService.createSettlement(
                GROUP_ID, PAYER_ID, request("25.01")), 400, "OVERPAYMENT");
        verify(settlementRepository, never()).save(any(Settlement.class));
    }

    @Test
    void settlementAmountMustBePositive() {
        CreateSettlementRequest zeroAmount = request("0.00");
        assertApiError(() -> settlementService.createSettlement(
                GROUP_ID, PAYER_ID, zeroAmount), 400, "INVALID_SETTLEMENT_AMOUNT");
        verify(settlementRepository, never()).save(any(Settlement.class));
    }
}
