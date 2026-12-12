package com.splitease.common.dto;

import com.splitease.common.exception.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public record Pagination(int page, int size, String sortField, Sort.Direction direction) {
    public static Pagination expense(String page, String size, String sort) {
        String[] parts = (sort == null || sort.isBlank() ? "createdAt,desc" : sort.trim()).split(",", -1);
        if (parts.length < 1 || parts.length > 2) {
            throw invalid("sort must be createdAt|totalAmount|description[,asc|desc]");
        }
        String field = parts[0].trim();
        if (!field.equals("createdAt") && !field.equals("totalAmount") && !field.equals("description")) {
            throw invalid("sort must be createdAt, totalAmount, or description");
        }
        Sort.Direction direction = parseDirection(parts.length == 1 ? "desc" : parts[1]);
        return parse(page, size, field, direction);
    }

    public static Pagination settlements(String page, String size) {
        return parse(page, size, "settledAt", Sort.Direction.DESC);
    }

    public static Pagination custom(String page, String size, String sortField, Sort.Direction direction) {
        return parse(page, size, sortField, direction);
    }

    public Pageable pageable() {
        try {
            return PageRequest.of(page, size,
                    Sort.by(direction, sortField).and(Sort.by(direction, "id")));
        } catch (IllegalArgumentException ex) {
            throw invalid("page and size are outside the supported range");
        }
    }

    private static Pagination parse(String pageValue, String sizeValue, String sortField, Sort.Direction direction) {
        int page = parseInteger(pageValue, 0, "page");
        int requestedSize = parseInteger(sizeValue, 20, "size");
        if (page < 0) throw invalid("page must be zero or greater");
        if (requestedSize < 1) throw invalid("size must be at least 1");
        if ((long) page * Math.min(requestedSize, 100) > Integer.MAX_VALUE) {
            throw invalid("page is outside the supported range");
        }
        return new Pagination(page, Math.min(requestedSize, 100), sortField, direction);
    }

    private static int parseInteger(String value, int defaultValue, String name) {
        if (value == null || value.isBlank()) return defaultValue;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw invalid(name + " must be an integer");
        }
    }

    private static Sort.Direction parseDirection(String value) {
        try {
            return Sort.Direction.fromString(value.trim());
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw invalid("sort direction must be asc or desc");
        }
    }

    private static ApiException invalid(String message) {
        return ApiException.badRequest("INVALID_QUERY_PARAM", message);
    }
}
