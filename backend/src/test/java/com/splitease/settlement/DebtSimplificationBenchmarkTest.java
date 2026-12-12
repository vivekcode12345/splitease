package com.splitease.settlement;

import com.splitease.settlement.dto.DebtSimplificationResult;
import com.splitease.settlement.dto.MemberBalanceDto;
import com.splitease.settlement.dto.SimplifiedTransactionDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DebtSimplificationBenchmarkTest {

    private static final long SEED = 20261212L;
    private static final int GROUPS_PER_SIZE = 1_000;
    private static final int[] MEMBER_COUNTS = {4, 6, 8, 12};
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final DebtSimplificationService service = new DebtSimplificationService();

    @Test
    void benchmarksRandomExpenseAndSettlementGroups() {
        Random random = new Random(SEED);
        List<String> rows = new ArrayList<>();

        for (int memberCount : MEMBER_COUNTS) {
            long baselineTotal = 0;
            long simplifiedTotal = 0;
            BigDecimal reductionPercentTotal = BigDecimal.ZERO;
            long worstExcess = 0;
            String worstCase = "none";
            long worstNonReductionExcess = -1;
            long worstNonReductionBaseline = -1;
            String worstNonReductionCase = "none";

            for (int sample = 1; sample <= GROUPS_PER_SIZE; sample++) {
                SimulatedGroup group = generateGroup(random, memberCount);
                int baseline = countNettedPairwiseDebts(group.pairwiseDebts());
                DebtSimplificationResult result =
                        service.simplifyDebts(group.balances(), group.pairwiseDebts());
                int simplified = result.getSimplifiedTransactionCount();

                assertThat(result.getRawTransactionCount()).isEqualTo(baseline);
                assertThat(simplified).isEqualTo(result.getTransactions().size());
                assertTransfersConserveBalances(group.balances(), result.getTransactions());

                baselineTotal += baseline;
                simplifiedTotal += simplified;
                BigDecimal sampleReduction = baseline == 0
                        ? BigDecimal.ZERO
                        : BigDecimal.valueOf(baseline - simplified)
                                .multiply(BigDecimal.valueOf(100))
                                .divide(BigDecimal.valueOf(baseline), 12, RoundingMode.DOWN);
                reductionPercentTotal = reductionPercentTotal.add(sampleReduction);

                long excess = simplified - baseline;
                if (excess > worstExcess) {
                    worstExcess = excess;
                    worstCase = String.format(
                            Locale.ROOT, "sample %d (baseline %d, simplified %d)",
                            sample, baseline, simplified);
                }
                if (excess >= 0
                        && (excess > worstNonReductionExcess
                        || (excess == worstNonReductionExcess
                        && baseline > worstNonReductionBaseline))) {
                    worstNonReductionExcess = excess;
                    worstNonReductionBaseline = baseline;
                    worstNonReductionCase = String.format(
                            Locale.ROOT, "sample %d (baseline %d, simplified %d)",
                            sample, baseline, simplified);
                }
            }

            BigDecimal meanBaseline = BigDecimal.valueOf(baselineTotal)
                    .divide(BigDecimal.valueOf(GROUPS_PER_SIZE), 3, RoundingMode.UNNECESSARY);
            BigDecimal meanSimplified = BigDecimal.valueOf(simplifiedTotal)
                    .divide(BigDecimal.valueOf(GROUPS_PER_SIZE), 3, RoundingMode.UNNECESSARY);
            BigDecimal meanReduction = reductionPercentTotal
                    .divide(BigDecimal.valueOf(GROUPS_PER_SIZE), 2, RoundingMode.FLOOR);

            rows.add(String.format(Locale.ROOT,
                    "| %d | %d | %s | %s | %s%% | %s | %s |",
                    memberCount, GROUPS_PER_SIZE, meanBaseline.toPlainString(),
                    meanSimplified.toPlainString(), meanReduction.toPlainString(),
                    worstCase, worstNonReductionCase));
        }

        System.out.printf("%nDebt simplification benchmark (seed=%d, groups per size=%d)%n",
                SEED, GROUPS_PER_SIZE);
        System.out.println("| Members | Groups | Mean baseline | Mean simplified | Mean reduction | Worst simplified > baseline | Worst non-reduction (simplified >= baseline) |");
        System.out.println("| ---: | ---: | ---: | ---: | ---: | --- | --- |");
        rows.forEach(System.out::println);
    }

    private SimulatedGroup generateGroup(Random random, int memberCount) {
        List<Long> userIds = new ArrayList<>(memberCount);
        Map<Long, Long> netCents = new HashMap<>();
        for (long userId = 1; userId <= memberCount; userId++) {
            userIds.add(userId);
            netCents.put(userId, 0L);
        }

        List<PairwiseDebt> debts = new ArrayList<>();
        int expenseCount = 5 + random.nextInt(16);
        List<Integer> splitTypes = new ArrayList<>(List.of(0, 1, 2));
        Collections.shuffle(splitTypes, random);
        while (splitTypes.size() < expenseCount) {
            splitTypes.add(random.nextInt(3));
        }
        for (int expense = 0; expense < expenseCount; expense++) {
            List<Long> participants = randomParticipants(random, userIds);
            long payerId = userIds.get(random.nextInt(memberCount));
            int splitType = splitTypes.get(expense);

            if (splitType == 0) {
                addEqualExpense(random, participants, payerId, debts, netCents);
            } else if (splitType == 1) {
                addExactExpense(random, participants, payerId, debts, netCents);
            } else {
                addPercentageExpense(random, participants, payerId, debts, netCents);
            }
        }

        int settlementCount = 1 + random.nextInt(4);
        for (int settlement = 0; settlement < settlementCount; settlement++) {
            List<Long> debtors = netCents.entrySet().stream()
                    .filter(entry -> entry.getValue() < 0)
                    .map(Map.Entry::getKey)
                    .toList();
            List<Long> creditors = netCents.entrySet().stream()
                    .filter(entry -> entry.getValue() > 0)
                    .map(Map.Entry::getKey)
                    .toList();
            if (debtors.isEmpty() || creditors.isEmpty()) {
                break;
            }

            long payerId = debtors.get(random.nextInt(debtors.size()));
            long payeeId = creditors.get(random.nextInt(creditors.size()));
            long limitCents = Math.min(-netCents.get(payerId), netCents.get(payeeId));
            long amountCents = 1 + random.nextLong(limitCents);
            addDebt(payeeId, payerId, amountCents, debts, netCents);
        }

        List<MemberBalanceDto> balances = userIds.stream()
                .map(userId -> MemberBalanceDto.builder()
                        .userId(userId)
                        .name("Member " + userId)
                        .netBalance(BigDecimal.valueOf(netCents.get(userId), 2))
                        .build())
                .toList();
        return new SimulatedGroup(balances, debts);
    }

    private List<Long> randomParticipants(Random random, List<Long> userIds) {
        List<Long> shuffled = new ArrayList<>(userIds);
        Collections.shuffle(shuffled, random);
        int count = 1 + random.nextInt(userIds.size());
        return new ArrayList<>(shuffled.subList(0, count));
    }

    private void addEqualExpense(
            Random random, List<Long> participants, long payerId,
            List<PairwiseDebt> debts, Map<Long, Long> netCents) {
        long totalCents = 100 + random.nextInt(99_901);
        long baseCents = totalCents / participants.size();
        long remainderCents = totalCents % participants.size();
        for (int index = 0; index < participants.size(); index++) {
            long shareCents = baseCents + (index == 0 ? remainderCents : 0);
            if (participants.get(index) != payerId) {
                addDebt(participants.get(index), payerId, shareCents, debts, netCents);
            }
        }
    }

    private void addExactExpense(
            Random random, List<Long> participants, long payerId,
            List<PairwiseDebt> debts, Map<Long, Long> netCents) {
        for (long participantId : participants) {
            long shareCents = 1 + random.nextInt(20_000);
            if (participantId != payerId) {
                addDebt(participantId, payerId, shareCents, debts, netCents);
            }
        }
    }

    private void addPercentageExpense(
            Random random, List<Long> participants, long payerId,
            List<PairwiseDebt> debts, Map<Long, Long> netCents) {
        long totalCents = 10_000 + random.nextInt(90_001);
        List<Integer> percentages = randomPositivePercentages(random, participants.size());
        long allocatedCents = 0;
        for (int index = 0; index < participants.size(); index++) {
            long shareCents;
            if (index == participants.size() - 1) {
                shareCents = totalCents - allocatedCents;
            } else {
                shareCents = (totalCents * percentages.get(index) + 50) / 100;
                allocatedCents += shareCents;
            }
            long participantId = participants.get(index);
            if (participantId != payerId) {
                addDebt(participantId, payerId, shareCents, debts, netCents);
            }
        }
    }

    private List<Integer> randomPositivePercentages(Random random, int count) {
        if (count == 1) {
            return List.of(100);
        }

        Set<Integer> cuts = new HashSet<>();
        while (cuts.size() < count - 1) {
            cuts.add(1 + random.nextInt(99));
        }
        List<Integer> orderedCuts = cuts.stream().sorted().toList();
        List<Integer> percentages = new ArrayList<>(count);
        int previous = 0;
        for (int cut : orderedCuts) {
            percentages.add(cut - previous);
            previous = cut;
        }
        percentages.add(100 - previous);
        return percentages;
    }

    private void addDebt(
            long debtorId, long creditorId, long amountCents,
            List<PairwiseDebt> debts, Map<Long, Long> netCents) {
        if (debtorId == creditorId || amountCents == 0) {
            return;
        }
        debts.add(new PairwiseDebt(debtorId, creditorId, BigDecimal.valueOf(amountCents, 2)));
        netCents.compute(debtorId, (ignored, balance) -> balance - amountCents);
        netCents.compute(creditorId, (ignored, balance) -> balance + amountCents);
    }

    private int countNettedPairwiseDebts(List<PairwiseDebt> debts) {
        Map<MemberPair, BigDecimal> nettedDebts = new HashMap<>();
        for (PairwiseDebt debt : debts) {
            if (debt.debtorId().equals(debt.creditorId())) {
                continue;
            }
            long firstId = Math.min(debt.debtorId(), debt.creditorId());
            long secondId = Math.max(debt.debtorId(), debt.creditorId());
            BigDecimal signedAmount = debt.debtorId() == firstId
                    ? debt.amount()
                    : debt.amount().negate();
            nettedDebts.merge(new MemberPair(firstId, secondId), signedAmount, BigDecimal::add);
        }
        return (int) nettedDebts.values().stream()
                .filter(amount -> amount.compareTo(ZERO) != 0)
                .count();
    }

    private void assertTransfersConserveBalances(
            List<MemberBalanceDto> balances, List<SimplifiedTransactionDto> transactions) {
        BigDecimal sumPaid = transactions.stream()
                .map(SimplifiedTransactionDto::getAmount)
                .reduce(ZERO, BigDecimal::add);
        BigDecimal sumReceived = transactions.stream()
                .map(SimplifiedTransactionDto::getAmount)
                .reduce(ZERO, BigDecimal::add);
        assertThat(sumPaid).isEqualByComparingTo(sumReceived);

        for (MemberBalanceDto member : balances) {
            BigDecimal paid = transactions.stream()
                    .filter(transaction -> transaction.getFromUserId().equals(member.getUserId()))
                    .map(SimplifiedTransactionDto::getAmount)
                    .reduce(ZERO, BigDecimal::add);
            BigDecimal received = transactions.stream()
                    .filter(transaction -> transaction.getToUserId().equals(member.getUserId()))
                    .map(SimplifiedTransactionDto::getAmount)
                    .reduce(ZERO, BigDecimal::add);
            assertThat(member.getNetBalance().add(paid).subtract(received))
                    .as("remaining net balance for member %s", member.getUserId())
                    .isEqualByComparingTo(ZERO);
        }
    }

    private record SimulatedGroup(
            List<MemberBalanceDto> balances,
            List<PairwiseDebt> pairwiseDebts) {
    }

    private record MemberPair(long firstId, long secondId) {
    }
}
