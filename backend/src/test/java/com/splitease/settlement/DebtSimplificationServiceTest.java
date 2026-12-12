package com.splitease.settlement;

import com.splitease.settlement.dto.DebtSimplificationResult;
import com.splitease.settlement.dto.MemberBalanceDto;
import com.splitease.settlement.dto.SimplifiedTransactionDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class DebtSimplificationServiceTest {

    private final DebtSimplificationService service = new DebtSimplificationService();
    private MemberBalanceDto b(Long id, String name, BigDecimal net) {
        return MemberBalanceDto.builder().userId(id).name(name).netBalance(net).build();
    }

    private PairwiseDebt d(Long debtorId, Long creditorId, String amount) {
        return new PairwiseDebt(debtorId, creditorId, new BigDecimal(amount));
    }

    @Test
    @DisplayName("Transitive chain: A owes B ₹500, B owes C ₹500 → simplifies to A pays C ₹500")
    void transitiveChainSimplifiesToOneTransaction() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "A", new BigDecimal("-500.00")),
                b(2L, "B", BigDecimal.ZERO),
                b(3L, "C", new BigDecimal("500.00"))
        );

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of(
                d(1L, 2L, "500.00"), d(2L, 3L, "500.00")));

        assertThat(result.getRawTransactionCount()).isEqualTo(2);
        assertThat(result.getSimplifiedTransactionCount()).isEqualTo(1);
        assertThat(result.getTransactionsSaved()).isEqualTo(1);

        List<SimplifiedTransactionDto> txs = result.getTransactions();
        assertThat(txs).hasSize(1);
        SimplifiedTransactionDto tx = txs.get(0);
        assertThat(tx.getFromUserId()).isEqualTo(1L);
        assertThat(tx.getFromUserName()).isEqualTo("A");
        assertThat(tx.getToUserId()).isEqualTo(3L);
        assertThat(tx.getToUserName()).isEqualTo("C");
        assertThat(tx.getAmount()).isEqualByComparingTo(new BigDecimal("500.00"));

        BigDecimal totalTransferred = txs.stream()
                .map(SimplifiedTransactionDto::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalTransferred).isEqualByComparingTo(new BigDecimal("500.00"));
    }

    @Test
    @DisplayName("Multi-party circular debt: A→B→C→A equal amounts → 0 transactions")
    void circularDebtSimplifiesToZeroTransactions() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "A", BigDecimal.ZERO),
                b(2L, "B", BigDecimal.ZERO),
                b(3L, "C", BigDecimal.ZERO)
        );

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of(
                d(1L, 2L, "100.00"), d(2L, 3L, "100.00"), d(3L, 1L, "100.00")));

        assertThat(result.getRawTransactionCount()).isEqualTo(3);
        assertThat(result.getSimplifiedTransactionCount()).isEqualTo(0);
        assertThat(result.getTransactionsSaved()).isEqualTo(3);
        assertThat(result.getTransactions()).isEmpty();
    }

    @Test
    @DisplayName("Complex 4-person mixed balances with paisa precision → conservation holds")
    void complexFourPersonBalancesConserveMoney() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "A", new BigDecimal("100.00")),
                b(2L, "B", new BigDecimal("-50.00")),
                b(3L, "C", new BigDecimal("-30.00")),
                b(4L, "D", new BigDecimal("-20.00"))
        );

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of(
                d(2L, 1L, "50.00"), d(3L, 1L, "30.00"), d(4L, 1L, "20.00")));

        assertThat(result.getRawTransactionCount()).isEqualTo(3);
        assertThat(result.getSimplifiedTransactionCount()).isEqualTo(3);
        assertThat(result.getTransactionsSaved()).isEqualTo(0);

        List<SimplifiedTransactionDto> txs = result.getTransactions();

        BigDecimal totalTransferred = txs.stream()
                .map(SimplifiedTransactionDto::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalTransferred).isEqualByComparingTo(new BigDecimal("100.00"));

        for (MemberBalanceDto initial : balances) {
            Long uid = initial.getUserId();
            BigDecimal received = txs.stream()
                    .filter(t -> t.getToUserId().equals(uid))
                    .map(SimplifiedTransactionDto::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal paid = txs.stream()
                    .filter(t -> t.getFromUserId().equals(uid))
                    .map(SimplifiedTransactionDto::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal delta = initial.getNetBalance().subtract(received).add(paid);
            assertThat(delta.abs().compareTo(new BigDecimal("0.01"))).isLessThan(0);
        }
    }

    @Test
    @DisplayName("Already settled group (all 0.00 balances) → empty transaction list")
    void alreadySettledGroupReturnsEmpty() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "A", BigDecimal.ZERO),
                b(2L, "B", new BigDecimal("0.00")),
                b(3L, "C", new BigDecimal("-0.00"))
        );

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of());

        assertThat(result.getRawTransactionCount()).isEqualTo(0);
        assertThat(result.getSimplifiedTransactionCount()).isEqualTo(0);
        assertThat(result.getTransactionsSaved()).isEqualTo(0);
        assertThat(result.getTransactions()).isEmpty();
    }

    @Test
    @DisplayName("Balances within 1 paisa are treated as settled and ignored")
    void smallPaisaBalancesAreIgnored() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "A", new BigDecimal("0.005")),
                b(2L, "B", new BigDecimal("-0.005")),
                b(3L, "C", new BigDecimal("10.00"))
        );

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of(d(1L, 3L, "0.01")));

        assertThat(result.getRawTransactionCount()).isEqualTo(1);
        assertThat(result.getSimplifiedTransactionCount()).isEqualTo(0);
        assertThat(result.getTransactions()).isEmpty();
    }

    @Test
    @DisplayName("Opposing debts between the same pair are netted before counting")
    void opposingPairwiseDebtsCountAsOneNetDebt() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "A", new BigDecimal("-50.00")),
                b(2L, "B", new BigDecimal("50.00")));

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of(
                d(1L, 2L, "80.00"), d(2L, 1L, "30.00")));

        assertThat(result.getRawTransactionCount()).isEqualTo(1);
        assertThat(result.getSimplifiedTransactionCount()).isEqualTo(1);
        assertThat(result.getTransactionsSaved()).isZero();
    }

    @Test
    void oneDebtorCanSettleWithManyCreditors() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "Debtor", new BigDecimal("-100.00")),
                b(2L, "A", new BigDecimal("30.00")),
                b(3L, "B", new BigDecimal("30.00")),
                b(4L, "C", new BigDecimal("40.00")));

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of());

        assertThat(result.getTransactions()).hasSize(3);
        assertTransfersConserveBalances(balances, result.getTransactions());
    }

    @Test
    void manyDebtorsCanSettleWithOneCreditor() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "Creditor", new BigDecimal("100.00")),
                b(2L, "A", new BigDecimal("-10.00")),
                b(3L, "B", new BigDecimal("-20.00")),
                b(4L, "C", new BigDecimal("-70.00")));

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of());

        assertThat(result.getTransactions()).hasSize(3);
        assertTransfersConserveBalances(balances, result.getTransactions());
    }

    @Test
    void onePaisaBalanceProducesAnExactOnePaisaTransfer() {
        List<MemberBalanceDto> balances = List.of(
                b(1L, "Creditor", new BigDecimal("0.01")),
                b(2L, "Debtor", new BigDecimal("-0.01")));

        DebtSimplificationResult result = service.simplifyDebts(balances, List.of());

        assertThat(result.getTransactions()).hasSize(1);
        assertThat(result.getTransactions().get(0).getAmount()).isEqualByComparingTo("0.01");
        assertTransfersConserveBalances(balances, result.getTransactions());
    }

    @Test
    void emptyBalancesProduceNoTransactions() {
        DebtSimplificationResult result = service.simplifyDebts(List.of(), List.of());

        assertThat(result.getRawTransactionCount()).isZero();
        assertThat(result.getSimplifiedTransactionCount()).isZero();
        assertThat(result.getTransactions()).isEmpty();
    }

    @Test
    void twoHundredRandomBalancedSetsConserveEveryMemberBalance() {
        Random random = new Random(20261212L);

        for (int sample = 0; sample < 200; sample++) {
            int memberCount = random.nextInt(9) + 2;
            List<MemberBalanceDto> balances = new ArrayList<>(memberCount);
            long totalCents = 0;
            for (int i = 0; i < memberCount - 1; i++) {
                long cents = random.nextInt(200_001) - 100_000;
                totalCents += cents;
                balances.add(b((long) i + 1, "Member " + i,
                        BigDecimal.valueOf(cents, 2)));
            }
            balances.add(b((long) memberCount, "Final member",
                    BigDecimal.valueOf(-totalCents, 2)));

            assertThat(balances.stream()
                    .map(MemberBalanceDto::getNetBalance)
                    .reduce(BigDecimal.ZERO, BigDecimal::add))
                    .isEqualByComparingTo(BigDecimal.ZERO);

            DebtSimplificationResult result = service.simplifyDebts(balances, List.of());
            assertTransfersConserveBalances(balances, result.getTransactions());
        }
    }

    private void assertTransfersConserveBalances(List<MemberBalanceDto> balances,
                                                 List<SimplifiedTransactionDto> transactions) {
        for (MemberBalanceDto member : balances) {
            BigDecimal received = transactions.stream()
                    .filter(transaction -> transaction.getToUserId().equals(member.getUserId()))
                    .map(SimplifiedTransactionDto::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal paid = transactions.stream()
                    .filter(transaction -> transaction.getFromUserId().equals(member.getUserId()))
                    .map(SimplifiedTransactionDto::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(received.subtract(paid))
                    .as("net transfer for member %s", member.getUserId())
                    .isEqualByComparingTo(member.getNetBalance());
        }
    }
}