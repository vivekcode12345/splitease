package com.splitease.expense;

import com.splitease.common.exception.ApiException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public record ExpenseFilters(
        String q,
        String category,
        Long paidBy,
        LocalDate from,
        LocalDate to,
        BigDecimal minAmount,
        BigDecimal maxAmount) {

    public static ExpenseFilters parse(
            String q,
            String category,
            String paidBy,
            String from,
            String to,
            String minAmount,
            String maxAmount) {
        String normalizedQuery = blankToNull(q);
        String normalizedCategory = blankToNull(category);
        if (normalizedQuery != null && normalizedQuery.length() > 255) {
            throw invalid("q must be at most 255 characters");
        }
        if (normalizedCategory != null && normalizedCategory.length() > 50) {
            throw invalid("category must be at most 50 characters");
        }

        Long paidById = parseLong(paidBy, "paidBy");
        LocalDate fromDate = parseDate(from, "from");
        LocalDate toDate = parseDate(to, "to");
        BigDecimal minimum = parseDecimal(minAmount, "minAmount");
        BigDecimal maximum = parseDecimal(maxAmount, "maxAmount");

        if (paidById != null && paidById <= 0) {
            throw invalid("paidBy must be a positive user ID");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw invalid("from must be on or before to");
        }
        if (minimum != null && maximum != null && minimum.compareTo(maximum) > 0) {
            throw invalid("minAmount must be less than or equal to maxAmount");
        }

        return new ExpenseFilters(normalizedQuery, normalizedCategory, paidById,
                fromDate, toDate, minimum, maximum);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Long parseLong(String value, String name) {
        if (value == null || value.isBlank()) return null;
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            throw invalid(name + " must be an integer");
        }
    }

    private static BigDecimal parseDecimal(String value, String name) {
        if (value == null || value.isBlank()) return null;
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            throw invalid(name + " must be a decimal amount");
        }
    }

    private static LocalDate parseDate(String value, String name) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ex) {
            throw invalid(name + " must be an ISO date (YYYY-MM-DD)");
        }
    }

    private static ApiException invalid(String message) {
        return ApiException.badRequest("INVALID_QUERY_PARAM", message);
    }
}
