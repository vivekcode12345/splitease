package com.splitease.expense.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class UpdateExpenseRequest extends CreateExpenseRequest {

    @NotNull(message = "Expense version is required")
    private Long version;
}
