package com.splitease.auth;

import com.splitease.auth.dto.AuthResponse;
import com.splitease.auth.dto.ChangePasswordRequest;
import com.splitease.auth.dto.LoginRequest;
import com.splitease.auth.dto.RegisterRequest;
import com.splitease.common.dto.ErrorResponse;
import com.splitease.common.exception.ApiException;
import com.splitease.security.JwtService;
import com.splitease.security.RefreshTokenService;
import com.splitease.user.User;
import com.splitease.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Account registration, login, current-user details, refresh-token rotation, logout, and password change.")
public class AuthController {

    static final String REFRESH_COOKIE_NAME = "splitease_refresh_token";
    static final String REFRESH_COOKIE_PATH = "/api/auth";

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    @Value("${app.jwt.refresh-expiration}")
    private long refreshExpirationMs;

    @Value("${app.security.cookie-secure:true}")
    private boolean cookieSecure;

    @Value("${app.security.trust-forwarded-headers:false}")
    private boolean trustForwardedHeaders;

    @PostMapping("/register")
    @Operation(summary = "Register a user, return an access token, and set the refresh-token cookie.")
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw ApiException.conflict("EMAIL_EXISTS", "Email already registered");
        }

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .build();

        userRepository.save(user);

        return sessionResponse(user, httpRequest);
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password, return an access token, and set the refresh-token cookie.")
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);
        User user = (User) authentication.getPrincipal();

        return sessionResponse(user, httpRequest);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate the refresh-token cookie and return a new access token.",
            description = "Requires header X-Requested-With: splitease and a JSON content type. "
                    + "Reusing a rotated token after the 10-second grace window revokes its whole family.")
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AuthResponse> refresh(
            @CookieValue(value = REFRESH_COOKIE_NAME, required = false) String refreshToken,
            HttpServletRequest httpRequest) {
        requireCsrfChecked(httpRequest);
        if (refreshToken == null || refreshToken.isBlank()) {
            throw ApiException.unauthorized("INVALID_REFRESH_TOKEN", "Refresh token is missing");
        }
        RefreshTokenService.RotationResult result = refreshTokenService.rotate(
                refreshToken, httpRequest.getHeader("User-Agent"), clientIp(httpRequest));
        switch (result.status()) {
            case INVALID -> throw ApiException.unauthorized(
                    "INVALID_REFRESH_TOKEN", "Refresh token is invalid");
            case EXPIRED -> throw ApiException.unauthorized(
                    "REFRESH_TOKEN_EXPIRED", "Refresh token has expired; please sign in again");
            case GRACE -> throw ApiException.conflict(
                    "REFRESH_IN_PROGRESS", "Refresh token rotation is still in progress");
            case REUSE -> throw ApiException.unauthorized(
                    "TOKEN_REUSE_DETECTED", "Refresh token reuse detected; please sign in again");
            case SUCCESS -> {
            }
        }
        RefreshTokenService.IssuedRefreshToken issued = result.issued();
        User user = issued.token().getUser();
        String accessToken = jwtService.generateToken(user);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(issued.rawToken()).toString())
                .body(AuthResponse.from(accessToken, user));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the current refresh-token family and clear the cookie.",
            description = "Requires header X-Requested-With: splitease and a JSON content type.")
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> logout(
            @CookieValue(value = REFRESH_COOKIE_NAME, required = false) String refreshToken,
            HttpServletRequest httpRequest) {
        requireCsrfChecked(httpRequest);
        refreshTokenService.revokeFamilyForToken(refreshToken);
        return clearedCookieResponse();
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Revoke every refresh-token family for the authenticated user.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> logoutAll(Authentication authentication) {
        User currentUser = (User) authentication.getPrincipal();
        refreshTokenService.revokeAllForUser(currentUser.getId());
        return clearedCookieResponse();
    }

    @PostMapping("/change-password")
    @Transactional
    @Operation(summary = "Change the authenticated user's password and revoke all refresh-token families.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request, Authentication authentication) {
        User principal = (User) authentication.getPrincipal();
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
            throw ApiException.unauthorized(
                    "CURRENT_PASSWORD_INCORRECT", "Current password is incorrect");
        }
        String newPassword = request.getNewPassword();
        if (newPassword.length() < 10) {
            throw ApiException.badRequest(
                    "PASSWORD_TOO_SHORT", "New password must be at least 10 characters");
        }
        if (newPassword.equals(request.getCurrentPassword())) {
            throw ApiException.badRequest(
                    "PASSWORD_REUSED", "New password must differ from the current password");
        }
        if (newPassword.equalsIgnoreCase(user.getEmail())) {
            throw ApiException.badRequest(
                    "PASSWORD_EQUALS_EMAIL", "New password must differ from your email");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        refreshTokenService.revokeAllForUser(user.getId());
        return clearedCookieResponse();
    }

    @GetMapping("/me")
    @Operation(summary = "Get the authenticated user's account details.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "default", description = "Structured error response; see ErrorResponse.code for codes.",
            content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    public ResponseEntity<AuthResponse.UserInfo> getCurrentUser(Authentication authentication) {
        User user = (User) authentication.getPrincipal();
        return ResponseEntity.ok(AuthResponse.UserInfo.from(user));
    }

    private ResponseEntity<AuthResponse> sessionResponse(User user, HttpServletRequest httpRequest) {
        RefreshTokenService.IssuedRefreshToken issued = refreshTokenService.issue(
                user, httpRequest.getHeader("User-Agent"), clientIp(httpRequest));
        String accessToken = jwtService.generateToken(user);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(issued.rawToken()).toString())
                .body(AuthResponse.from(accessToken, user));
    }

    private ResponseEntity<Void> clearedCookieResponse() {
        ResponseCookie cleared = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .path(REFRESH_COOKIE_PATH)
                .sameSite("Lax")
                .maxAge(Duration.ZERO)
                .secure(cookieSecure)
                .build();
        return ResponseEntity.status(HttpStatus.NO_CONTENT)
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .build();
    }

    private ResponseCookie refreshCookie(String rawToken) {
        return ResponseCookie.from(REFRESH_COOKIE_NAME, rawToken)
                .httpOnly(true)
                .path(REFRESH_COOKIE_PATH)
                .sameSite("Lax")
                .maxAge(Duration.ofMillis(refreshExpirationMs))
                .secure(cookieSecure)
                .build();
    }

    private void requireCsrfChecked(HttpServletRequest request) {
        String contentType = request.getContentType();
        boolean jsonContent = contentType != null
                && contentType.toLowerCase().contains("application/json");
        if (!jsonContent || !"splitease".equals(request.getHeader("X-Requested-With"))) {
            throw ApiException.forbidden(
                    "CSRF_CHECK_FAILED", "Refresh and logout requests require the X-Requested-With header");
        }
    }

    private String clientIp(HttpServletRequest request) {
        if (trustForwardedHeaders) {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                String firstAddress = forwardedFor.split(",", 2)[0].trim();
                if (!firstAddress.isEmpty()) {
                    return firstAddress;
                }
            }
        }
        return request.getRemoteAddr();
    }
}
