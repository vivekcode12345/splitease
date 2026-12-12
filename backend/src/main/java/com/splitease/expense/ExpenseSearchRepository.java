package com.splitease.expense;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface ExpenseSearchRepository {
    Page<Long> searchIds(Long groupId, ExpenseFilters filters, Pageable pageable);

    List<Expense> findPageWithDetails(List<Long> ids);
}
