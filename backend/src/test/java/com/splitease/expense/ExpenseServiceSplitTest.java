package com.splitease.expense;

import com.splitease.common.exception.ApiException;
import com.splitease.expense.dto.CreateExpenseRequest;
import com.splitease.expense.dto.CreateExpenseSplitRequest;
import com.splitease.expense.dto.ExpenseResponse;
import com.splitease.group.ExpenseGroup;
import com.splitease.group.ExpenseGroupRepository;
import com.splitease.group.GroupMember;
import com.splitease.group.GroupMemberRepository;
import com.splitease.group.GroupRole;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ExpenseServiceSplitTest {

    @Mock private ExpenseRepository expenseRepository;
    @Mock private ExpenseSplitRepository expenseSplitRepository;
    @Mock private ExpenseGroupRepository groupRepository;
    @Mock private GroupMemberRepository groupMemberRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks
    private ExpenseService expenseService;

    private static final Long GROUP_ID = 1L;
    private static final Long U1 = 101L; // paidBy / current user
    private static final Long U2 = 102L;
    private static final Long U3 = 103L;

    private void mockGroupAndMembers() {
        ExpenseGroup group = ExpenseGroup.builder().id(GROUP_ID).name("Test Group").build();
        when(groupRepository.findById(GROUP_ID)).thenReturn(Optional.of(group));

        when(groupMemberRepository.existsByGroupIdAndUserId(GROUP_ID, U1)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(GROUP_ID, U2)).thenReturn(true);
        when(groupMemberRepository.existsByGroupIdAndUserId(GROUP_ID, U3)).thenReturn(true);

        GroupMember m1 = GroupMember.builder().id(1L).groupId(GROUP_ID).userId(U1).role(GroupRole.ADMIN).build();
        GroupMember m2 = GroupMember.builder().id(2L).groupId(GROUP_ID).userId(U2).role(GroupRole.MEMBER).build();
        GroupMember m3 = GroupMember.builder().id(3L).groupId(GROUP_ID).userId(U3).role(GroupRole.MEMBER).build();
        when(groupMemberRepository.findByGroupId(GROUP_ID)).thenReturn(List.of(m1, m2, m3));

        when(userRepository.getReferenceById(U1)).thenReturn(User.builder().id(U1).name("Alice").email("alice@test.com").build());
        when(userRepository.getReferenceById(U2)).thenReturn(User.builder().id(U2).name("Bob").email("bob@test.com").build());
        when(userRepository.getReferenceById(U3)).thenReturn(User.builder().id(U3).name("Carol").email("carol@test.com").build());

        when(expenseRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private CreateExpenseRequest request(SplitType splitType, BigDecimal totalAmount,
                                         List<CreateExpenseSplitRequest> splits) {
        return CreateExpenseRequest.builder()
                .description("Test expense")
                .totalAmount(totalAmount)
                .splitType(splitType)
                .category("Food")
                .paidBy(U1)
                .splits(splits)
                .build();
    }

    private CreateExpenseSplitRequest split(Long userId, BigDecimal owedAmount, BigDecimal percentage) {
        return CreateExpenseSplitRequest.builder()
                .userId(userId)
                .owedAmount(owedAmount)
                .percentage(percentage)
                .build();
    }

    private void assertBadRequest(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, String code) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(400);
                    assertThat(exception.getCode()).isEqualTo(code);
                });
    }

    @Test
    @DisplayName("EQUAL split ₹100.00 across 3 users → 33.34, 33.33, 33.33, exact sum ₹100.00")
    void equalSplitDistributesRemainderToFirstParticipant() {
        mockGroupAndMembers();

        CreateExpenseRequest request = CreateExpenseRequest.builder()
                .description("Dinner")
                .totalAmount(new BigDecimal("100.00"))
                .splitType(com.splitease.expense.SplitType.EQUAL)
                .category("Food")
                .paidBy(U1)
                .splits(List.of())
                .build();

        ExpenseResponse response = expenseService.createExpense(GROUP_ID, U1, request);

        assertThat(response.getTotalAmount()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(response.getSplitType()).isEqualTo(com.splitease.expense.SplitType.EQUAL);
        assertThat(response.getSplits()).hasSize(3);

        List<BigDecimal> amounts = response.getSplits().stream()
                .map(com.splitease.expense.dto.ExpenseSplitResponse::getOwedAmount)
                .toList();
        assertThat(amounts).containsExactlyInAnyOrder(
                new BigDecimal("33.34"),
                new BigDecimal("33.33"),
                new BigDecimal("33.33"));

        BigDecimal sum = amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    @Test
    @DisplayName("EQUAL splits preserve the exact total for a five-paisa amount")
    void equalSplitPreservesSmallAwkwardTotal() {
        mockGroupAndMembers();
        CreateExpenseRequest request = request(SplitType.EQUAL, new BigDecimal("0.05"), List.of());

        ExpenseResponse response = expenseService.createExpense(GROUP_ID, U1, request);

        List<BigDecimal> amounts = response.getSplits().stream()
                .map(com.splitease.expense.dto.ExpenseSplitResponse::getOwedAmount)
                .toList();
        assertThat(amounts).containsExactly(
                new BigDecimal("0.01"), new BigDecimal("0.02"), new BigDecimal("0.02"));
        assertThat(amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(request.getTotalAmount());
    }

    @Test
    @DisplayName("EQUAL split ignores request amounts and percentages")
    void equalSplitIgnoresAmountsAndPercentages() {
        mockGroupAndMembers();
        CreateExpenseRequest request = request(SplitType.EQUAL, new BigDecimal("90.00"), List.of(
                split(U1, new BigDecimal("-1.00"), new BigDecimal("200")),
                split(U2, BigDecimal.ZERO, BigDecimal.ZERO),
                split(U3, null, null)));

        ExpenseResponse response = expenseService.createExpense(GROUP_ID, U1, request);

        assertThat(response.getSplits()).allSatisfy(split -> {
            assertThat(split.getOwedAmount()).isEqualByComparingTo("30.00");
            assertThat(split.getPercentage()).isNull();
        });
    }

    @Test
    @DisplayName("Duplicate participants are rejected before persistence")
    void duplicateParticipantsReturnBadRequest() {
        CreateExpenseRequest request = request(SplitType.EQUAL, new BigDecimal("10.00"), List.of(
                split(U1, null, null), split(U1, null, null)));

        assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1, request),
                "DUPLICATE_PARTICIPANT");
    }

    @Test
    @DisplayName("Invalid split type, missing non-equal splits, and missing participant are rejected")
    void requiredSplitInputIsValidated() {
        assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1,
                request(null, new BigDecimal("10.00"), List.of())), "INVALID_SPLIT_TYPE");

        assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1,
                request(SplitType.EXACT, new BigDecimal("10.00"), List.of())), "SPLITS_REQUIRED");
        assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1,
                request(SplitType.PERCENTAGE, new BigDecimal("10.00"), List.of())), "SPLITS_REQUIRED");

        assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1,
                request(SplitType.EQUAL, new BigDecimal("10.00"), List.of(split(null, null, null)))),
                "INVALID_PARTICIPANT");
    }

    @Test
    @DisplayName("EXACT split with matching sum → succeeds")
    void exactSplitValidSumSucceeds() {
        mockGroupAndMembers();

        CreateExpenseRequest request = CreateExpenseRequest.builder()
                .description("Groceries")
                .totalAmount(new BigDecimal("100.00"))
                .splitType(com.splitease.expense.SplitType.EXACT)
                .category("Food")
                .paidBy(U1)
                .splits(List.of(
                        CreateExpenseSplitRequest.builder().userId(U1).owedAmount(new BigDecimal("50.00")).build(),
                        CreateExpenseSplitRequest.builder().userId(U2).owedAmount(new BigDecimal("30.00")).build(),
                        CreateExpenseSplitRequest.builder().userId(U3).owedAmount(new BigDecimal("20.00")).build()
                ))
                .build();

        ExpenseResponse response = expenseService.createExpense(GROUP_ID, U2, request);

        assertThat(response.getSplits()).hasSize(3);
        assertThat(response.getPaidBy()).isEqualTo(U1);
        assertThat(response.getCreatedBy().getId()).isEqualTo(U2);
        assertThat(response.getCreatedBy().getName()).isEqualTo("Bob");
        List<BigDecimal> amounts = response.getSplits().stream()
                .map(com.splitease.expense.dto.ExpenseSplitResponse::getOwedAmount)
                .toList();
        assertThat(amounts).containsExactlyInAnyOrder(
                new BigDecimal("50.00"),
                new BigDecimal("30.00"),
                new BigDecimal("20.00"));
    }

    @Test
    @DisplayName("EXACT split with mismatched sum → throws ApiException 400")
    void exactSplitMismatchedSumThrows() {
        mockGroupAndMembers();

        CreateExpenseRequest request = CreateExpenseRequest.builder()
                .description("Groceries")
                .totalAmount(new BigDecimal("100.00"))
                .splitType(com.splitease.expense.SplitType.EXACT)
                .category("Food")
                .paidBy(U1)
                .splits(List.of(
                        CreateExpenseSplitRequest.builder().userId(U1).owedAmount(new BigDecimal("50.00")).build(),
                        CreateExpenseSplitRequest.builder().userId(U2).owedAmount(new BigDecimal("30.00")).build(),
                        CreateExpenseSplitRequest.builder().userId(U3).owedAmount(new BigDecimal("10.00")).build()
                ))
                .build();

        assertThatThrownBy(() -> expenseService.createExpense(GROUP_ID, U1, request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus().value()).isEqualTo(400));
    }

    @Test
    @DisplayName("EXACT split rejects null, zero, and negative amounts")
    void exactSplitRejectsNonPositiveAmounts() {
        for (BigDecimal owedAmount : List.of(
                new BigDecimal("0.00"), new BigDecimal("-0.01"))) {
            CreateExpenseRequest request = request(SplitType.EXACT, new BigDecimal("10.00"),
                    List.of(split(U1, owedAmount, null)));
            assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1, request),
                    "INVALID_SPLIT_AMOUNT");
        }

        CreateExpenseRequest nullAmountRequest = request(SplitType.EXACT, new BigDecimal("10.00"),
                List.of(split(U1, null, null)));
        assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1, nullAmountRequest),
                "INVALID_SPLIT_AMOUNT");
    }

    @Test
    @DisplayName("PERCENTAGE split 50/30/20 → succeeds with correct amounts")
    void percentageSplitValidSucceeds() {
        mockGroupAndMembers();

        CreateExpenseRequest request = CreateExpenseRequest.builder()
                .description("Trip")
                .totalAmount(new BigDecimal("100.00"))
                .splitType(com.splitease.expense.SplitType.PERCENTAGE)
                .category("Travel")
                .paidBy(U1)
                .splits(List.of(
                        CreateExpenseSplitRequest.builder().userId(U1).percentage(new BigDecimal("50.00")).build(),
                        CreateExpenseSplitRequest.builder().userId(U2).percentage(new BigDecimal("30.00")).build(),
                        CreateExpenseSplitRequest.builder().userId(U3).percentage(new BigDecimal("20.00")).build()
                ))
                .build();

        ExpenseResponse response = expenseService.createExpense(GROUP_ID, U1, request);

        assertThat(response.getSplits()).hasSize(3);
        List<BigDecimal> amounts = response.getSplits().stream()
                .map(com.splitease.expense.dto.ExpenseSplitResponse::getOwedAmount)
                .toList();
        assertThat(amounts).containsExactlyInAnyOrder(
                new BigDecimal("50.00"),
                new BigDecimal("30.00"),
                new BigDecimal("20.00"));

        BigDecimal sum = amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sum).isEqualByComparingTo(new BigDecimal("100.00"));
    }

    @Test
    @DisplayName("PERCENTAGE split summing to 90% → throws ApiException 400")
    void percentageSplitInvalidSumThrows() {
        mockGroupAndMembers();

        CreateExpenseRequest request = CreateExpenseRequest.builder()
                .description("Trip")
                .totalAmount(new BigDecimal("100.00"))
                .splitType(com.splitease.expense.SplitType.PERCENTAGE)
                .category("Travel")
                .paidBy(U1)
                .splits(List.of(
                        CreateExpenseSplitRequest.builder().userId(U1).percentage(new BigDecimal("50.00")).build(),
                        CreateExpenseSplitRequest.builder().userId(U2).percentage(new BigDecimal("40.00")).build()
                ))
                .build();

        assertThatThrownBy(() -> expenseService.createExpense(GROUP_ID, U1, request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus().value()).isEqualTo(400));
    }

    @Test
    @DisplayName("PERCENTAGE split rejects null, non-positive, and over-100 percentages")
    void percentageSplitRejectsInvalidPercentages() {
        List<BigDecimal> invalidPercentages = java.util.Arrays.asList(
                null, BigDecimal.ZERO, new BigDecimal("-0.01"), new BigDecimal("100.01"));
        for (BigDecimal percentage : invalidPercentages) {
            CreateExpenseRequest request = request(SplitType.PERCENTAGE, new BigDecimal("10.00"),
                    List.of(split(U1, null, percentage)));
            assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1, request),
                    "INVALID_SPLIT_PERCENTAGE");
        }
    }

    @Test
    @DisplayName("Total amount rejects excessive precision, non-positive, and over-limit values")
    void totalAmountRejectsInvalidValues() {
        List<BigDecimal> invalidAmounts = java.util.Arrays.asList(
                null, BigDecimal.ZERO, new BigDecimal("-0.01"),
                new BigDecimal("10.999"), new BigDecimal("10000000.01"));
        for (BigDecimal totalAmount : invalidAmounts) {
            CreateExpenseRequest request = request(SplitType.EQUAL, totalAmount, List.of());
            assertBadRequest(() -> expenseService.createExpense(GROUP_ID, U1, request),
                    "INVALID_TOTAL_AMOUNT");
        }
    }

    @Test
    @DisplayName("Only the actual creator, not merely the payer, can delete as a member")
    void payerWhoDidNotCreateExpenseCannotDelete() {
        Expense expense = Expense.builder()
                .id(99L)
                .paidBy(User.builder().id(U1).name("Alice").build())
                .createdBy(User.builder().id(U2).name("Bob").build())
                .build();
        when(expenseRepository.findByIdAndGroupId(99L, GROUP_ID)).thenReturn(Optional.of(expense));
        when(groupMemberRepository.findByGroupIdAndUserId(GROUP_ID, U1))
                .thenReturn(Optional.of(GroupMember.builder().role(GroupRole.MEMBER).build()));

        assertThatThrownBy(() -> expenseService.deleteExpense(GROUP_ID, 99L, U1))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus().value()).isEqualTo(403);
                    assertThat(exception.getCode()).isEqualTo("NOT_ALLOWED");
                });
        verify(expenseRepository, never()).delete(expense);
    }

    @Test
    @DisplayName("Expense creator can delete even when someone else paid")
    void creatorCanDeleteExpenseTheyDidNotPay() {
        Expense expense = Expense.builder()
                .id(99L)
                .paidBy(User.builder().id(U1).name("Alice").build())
                .createdBy(User.builder().id(U2).name("Bob").build())
                .build();
        when(expenseRepository.findByIdAndGroupId(99L, GROUP_ID)).thenReturn(Optional.of(expense));
        when(groupMemberRepository.findByGroupIdAndUserId(GROUP_ID, U2))
                .thenReturn(Optional.of(GroupMember.builder().role(GroupRole.MEMBER).build()));

        expenseService.deleteExpense(GROUP_ID, 99L, U2);

        verify(expenseRepository).delete(expense);
    }

    @Test
    @DisplayName("Group admin can delete an expense created by another member")
    void adminCanDeleteAnotherMembersExpense() {
        Expense expense = Expense.builder()
                .id(99L)
                .paidBy(User.builder().id(U1).name("Alice").build())
                .createdBy(User.builder().id(U2).name("Bob").build())
                .build();
        when(expenseRepository.findByIdAndGroupId(99L, GROUP_ID)).thenReturn(Optional.of(expense));
        when(groupMemberRepository.findByGroupIdAndUserId(GROUP_ID, U3))
                .thenReturn(Optional.of(GroupMember.builder().role(GroupRole.ADMIN).build()));

        expenseService.deleteExpense(GROUP_ID, 99L, U3);

        verify(expenseRepository).delete(expense);
    }
}