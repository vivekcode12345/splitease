package com.splitease.common.idempotency;

public record IdempotencyResult<T>(int status, T body) {
}
