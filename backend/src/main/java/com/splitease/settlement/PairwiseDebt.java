package com.splitease.settlement;

import java.math.BigDecimal;

public record PairwiseDebt(Long debtorId, Long creditorId, BigDecimal amount) {
}
