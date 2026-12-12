package com.splitease.expense.dto;

import com.splitease.expense.SplitType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExpenseResponse {

    private Long id;
    private String description;
    private BigDecimal totalAmount;
    private SplitType splitType;
    private String category;
    private Long paidBy;
    private String paidByName;
    private Creator createdBy;
    private List<ExpenseSplitResponse> splits;
    private Instant createdAt;
    private Long version;
    private Instant updatedAt;
    private Updater updatedBy;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Creator {
        private Long id;
        private String name;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Updater {
        private Long id;
        private String name;
    }
}