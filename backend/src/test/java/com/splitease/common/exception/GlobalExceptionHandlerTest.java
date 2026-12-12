package com.splitease.common.exception;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ExceptionTriggerController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void mapsApiExceptionsToTheirStatusAndCode() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GROUP_NOT_FOUND"));
        mockMvc.perform(get("/test/rate-limit"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
    }

    @Test
    void mapsBeanAndConstraintValidationFailures() throws Exception {
        mockMvc.perform(post("/test/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.validationErrors.name").exists());
        mockMvc.perform(get("/test/constraint"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void mapsMalformedJsonAndTypeMismatch() throws Exception {
        mockMvc.perform(post("/test/validated")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mockMvc.perform(get("/test/type-mismatch").param("count", "not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TYPE_MISMATCH"));
    }

    @Test
    void mapsAuthenticationAuthorizationAndLockFailures() throws Exception {
        mockMvc.perform(get("/test/unauthorized"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        mockMvc.perform(get("/test/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/test/optimistic-lock"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EXPENSE_VERSION_CONFLICT"));
        mockMvc.perform(get("/test/pessimistic-lock"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("GROUP_BUSY"));
    }

    @Test
    void mapsIntegrityConflicts() throws Exception {
        mockMvc.perform(get("/test/integrity").param("message", "Duplicate entry uk_idempotency_user_key_endpoint"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_IN_PROGRESS"));
        mockMvc.perform(get("/test/integrity").param("message", "Duplicate entry email"))
                .andExpect(jsonPath("$.code").value("EMAIL_EXISTS"));
        mockMvc.perform(get("/test/integrity").param("message", "Duplicate entry invite_code"))
                .andExpect(jsonPath("$.code").value("INVITE_CODE_CONFLICT"));
        mockMvc.perform(get("/test/integrity").param("message", "Duplicate entry uk_group_user"))
                .andExpect(jsonPath("$.code").value("ALREADY_MEMBER"));
        mockMvc.perform(get("/test/integrity").param("message", "foreign key"))
                .andExpect(jsonPath("$.code").value("DATA_INTEGRITY_ERROR"));
    }

    @Test
    void genericFailureDoesNotLeakExceptionDetails() throws Exception {
        mockMvc.perform(get("/test/internal"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value(not(containsString("sensitive"))))
                .andExpect(jsonPath("$.message").value(not(containsString("IllegalStateException"))))
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @RestController
    static class ExceptionTriggerController {
        @GetMapping("/test/not-found")
        void notFound() {
            throw ApiException.notFound("GROUP_NOT_FOUND", "Group not found");
        }

        @GetMapping("/test/rate-limit")
        void rateLimit() {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS", "Try again later");
        }

        @PostMapping("/test/validated")
        void validated(@Valid @RequestBody TestRequest body) {
        }

        @GetMapping("/test/constraint")
        void constraint() {
            throw new ConstraintViolationException("invalid", Set.of());
        }

        @GetMapping("/test/type-mismatch")
        void typeMismatch(@RequestParam Integer count) {
        }

        @GetMapping("/test/unauthorized")
        void unauthorized() {
            throw new BadCredentialsException("sensitive credential detail");
        }

        @GetMapping("/test/forbidden")
        void forbidden() {
            throw new AccessDeniedException("sensitive authorization detail");
        }

        @GetMapping("/test/optimistic-lock")
        void optimisticLock() {
            throw new ObjectOptimisticLockingFailureException(ExceptionTriggerController.class, 1L);
        }

        @GetMapping("/test/pessimistic-lock")
        void pessimisticLock() {
            throw new PessimisticLockingFailureException("database lock detail");
        }

        @GetMapping("/test/integrity")
        void integrity(@RequestParam String message) {
            throw new DataIntegrityViolationException(message);
        }

        @GetMapping("/test/internal")
        void internal() {
            throw new IllegalStateException("sensitive stack detail");
        }
    }

    record TestRequest(@NotBlank String name) {
    }
}
