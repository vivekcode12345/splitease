package com.splitease.common.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.splitease.common.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyRepository idempotencyRepository;
    private final ObjectMapper objectMapper;

    public static String normalizeKey(String key) {
        if (key == null) {
            return null;
        }
        try {
            String normalized = UUID.fromString(key).toString();
            if (!normalized.equalsIgnoreCase(key)) {
                throw invalidKey();
            }
            return normalized;
        } catch (IllegalArgumentException exception) {
            throw invalidKey();
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public <T> IdempotencyResult<T> execute(
            Long userId,
            String key,
            String endpoint,
            Object request,
            Class<T> responseType,
            Supplier<T> action) {
        String normalizedKey = normalizeKey(key);
        if (normalizedKey == null) {
            return new IdempotencyResult<>(200, action.get());
        }

        String requestHash = hashRequest(request);
        IdempotencyRecord record = idempotencyRepository
                .findByUserIdAndIdempotencyKeyAndEndpoint(userId, normalizedKey, endpoint)
                .orElse(null);
        if (record != null) {
            if (!record.getRequestHash().equals(requestHash)) {
                throw ApiException.unprocessableEntity(
                        "IDEMPOTENCY_KEY_REUSED",
                        "This idempotency key was already used with a different request");
            }
            if (record.getResponseStatus() == null || record.getResponseBody() == null) {
                throw ApiException.conflict(
                        "IDEMPOTENCY_IN_PROGRESS",
                        "A request with this idempotency key is still in progress");
            }
            return replay(record, responseType);
        }

        record = idempotencyRepository.saveAndFlush(IdempotencyRecord.builder()
                .userId(userId)
                .idempotencyKey(normalizedKey)
                .endpoint(endpoint)
                .requestHash(requestHash)
                .build());

        T response = action.get();
        record.setResponseStatus(200);
        record.setResponseBody(writeJson(response));
        idempotencyRepository.save(record);
        return new IdempotencyResult<>(record.getResponseStatus(), response);
    }

    private <T> IdempotencyResult<T> replay(IdempotencyRecord record, Class<T> responseType) {
        try {
            return new IdempotencyResult<>(
                    record.getResponseStatus(),
                    objectMapper.readValue(record.getResponseBody(), responseType));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not deserialize stored idempotency response", exception);
        }
    }

    private String hashRequest(Object request) {
        String canonicalJson = canonicalJson(objectMapper.valueToTree(request));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonicalJson.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String canonicalJson(JsonNode node) {
        if (node.isObject()) {
            ObjectNode sorted = objectMapper.createObjectNode();
            for (String name : sortedFieldNames(node)) {
                sorted.set(name, canonicalNode(node.get(name)));
            }
            return writeJson(sorted);
        }
        if (node.isArray()) {
            ArrayNode array = objectMapper.createArrayNode();
            node.forEach(value -> array.add(canonicalNode(value)));
            return writeJson(array);
        }
        return writeJson(canonicalNode(node));
    }

    private JsonNode canonicalNode(JsonNode node) {
        if (node.isObject()) {
            ObjectNode sorted = objectMapper.createObjectNode();
            for (String name : sortedFieldNames(node)) {
                sorted.set(name, canonicalNode(node.get(name)));
            }
            return sorted;
        }
        if (node.isArray()) {
            ArrayNode array = objectMapper.createArrayNode();
            node.forEach(value -> array.add(canonicalNode(value)));
            return array;
        }
        if (node.isFloatingPointNumber()) {
            BigDecimal normalized = node.decimalValue().stripTrailingZeros();
            return objectMapper.getNodeFactory().numberNode(normalized);
        }
        return node;
    }

    private List<String> sortedFieldNames(JsonNode node) {
        List<String> names = new ArrayList<>();
        node.fieldNames().forEachRemaining(names::add);
        names.sort(String::compareTo);
        return names;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize idempotency response", exception);
        }
    }

    private static ApiException invalidKey() {
        return ApiException.badRequest(
                "INVALID_IDEMPOTENCY_KEY",
                "Idempotency-Key must be a canonical UUID");
    }
}
