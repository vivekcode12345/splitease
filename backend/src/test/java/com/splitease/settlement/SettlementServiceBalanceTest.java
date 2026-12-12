package com.splitease.settlement;

import com.splitease.expense.ExpenseRepository;
import com.splitease.expense.ExpenseSplitRepository;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMember;
import com.splitease.group.GroupMemberRepository;
import com.splitease.group.GroupRole;
import com.splitease.settlement.dto.BalancesResponse;
import com.splitease.settlement.dto.MemberBalanceDto;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SettlementServiceBalanceTest {

    private static final Long GROUP_ID = 10L;
    private static final Long USER_A = 1L;
    private static final Long USER_B = 2L;

    @Mock private SettlementRepository settlementRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private ExpenseSplitRepository expenseSplitRepository;
    @Mock private GroupMemberRepository groupMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private ExpenseGroupRepository groupRepository;
    @Mock private DebtSimplificationService debtSimplificationService;

    @InjectMocks
    private SettlementService settlementService;

    @Test
    void balanceViewsUseTheSameCalculationAndLoadAllUsersAtOnce() {
        List<GroupMember> members = List.of(
                GroupMember.builder().groupId(GROUP_ID).userId(USER_A).role(GroupRole.ADMIN).build(),
                GroupMember.builder().groupId(GROUP_ID).userId(USER_B).role(GroupRole.MEMBER).build());
        when(groupMemberRepository.existsByGroupIdAndUserId(GROUP_ID, USER_A)).thenReturn(true);
        when(groupMemberRepository.findByGroupId(GROUP_ID)).thenReturn(members);
        when(userRepository.findAllById(List.of(USER_A, USER_B))).thenReturn(List.of(
                user(USER_A, "Alice"), user(USER_B, "Bob")));

        when(expenseRepository.totalPaidByMember(GROUP_ID)).thenReturn(List.<Object[]>of(
                row(USER_A, "100.00"), row(USER_B, "50.00")));
        when(expenseSplitRepository.totalOwedByMember(GROUP_ID)).thenReturn(List.<Object[]>of(
                row(USER_A, "70.00"), row(USER_B, "80.00")));
        when(settlementRepository.totalPaidByMember(GROUP_ID))
                .thenReturn(List.<Object[]>of(row(USER_A, "10.00")));
        when(settlementRepository.totalReceivedByMember(GROUP_ID))
                .thenReturn(List.<Object[]>of(row(USER_B, "10.00")));
        when(expenseRepository.categorySummary(GROUP_ID))
                .thenReturn(List.<Object[]>of(new Object[]{"Food", new BigDecimal("150.00")}));

        BalancesResponse balances = settlementService.getBalances(GROUP_ID, USER_A);
        List<MemberBalanceDto> memberBalances = settlementService.getMemberBalances(GROUP_ID);

        assertThat(balances.getMembers()).hasSize(2);
        assertThat(balances.getMembers().get(0).getUserId()).isEqualTo(USER_A);
        assertThat(balances.getMembers().get(0).getTotalPaid()).isEqualByComparingTo("100.00");
        assertThat(balances.getMembers().get(0).getTotalOwed()).isEqualByComparingTo("70.00");
        assertThat(balances.getMembers().get(0).getNetBalance()).isEqualByComparingTo("40.00");
        assertThat(balances.getMembers().get(1).getUserId()).isEqualTo(USER_B);
        assertThat(balances.getMembers().get(1).getNetBalance()).isEqualByComparingTo("-40.00");

        assertThat(memberBalances).extracting(MemberBalanceDto::getUserId)
                .containsExactly(USER_A, USER_B);
        assertThat(memberBalances).extracting(MemberBalanceDto::getName)
                .containsExactly("Alice", "Bob");
        assertThat(memberBalances).extracting(MemberBalanceDto::getNetBalance)
                .containsExactly(new BigDecimal("40.00"), new BigDecimal("-40.00"));
        assertThat(balances.getCategorySummary()).hasSize(1);
        assertThat(balances.getCategorySummary().get(0).getCategory()).isEqualTo("Food");

        verify(userRepository, times(2)).findAllById(List.of(USER_A, USER_B));
        verify(userRepository, never()).getReferenceById(any());
    }

    private static Object[] row(Long userId, String amount) {
        return new Object[]{userId, new BigDecimal(amount)};
    }

    private static User user(Long id, String name) {
        return User.builder().id(id).name(name).email(name.toLowerCase() + "@test.com").build();
    }
}
