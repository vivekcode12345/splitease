package com.splitease.expense;

import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

public record ExpenseCsvExport(String filename, StreamingResponseBody body) {
}
