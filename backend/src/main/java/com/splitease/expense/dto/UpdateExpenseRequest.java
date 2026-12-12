package com.splitease.expense.dto;

import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class UpdateExpenseRequest extends CreateExpenseRequest {

    @NotNull(message = "Expense version is required")
    @Schema(description = "Version returned when the client loaded the expense.", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long version;
}
