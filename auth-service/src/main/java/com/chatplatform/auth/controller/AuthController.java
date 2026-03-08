package com.chatplatform.auth.controller;

import com.chatplatform.auth.dto.LoginRequest;
import com.chatplatform.auth.dto.RefreshTokenRequest;
import com.chatplatform.auth.dto.TokenResponse;
import com.chatplatform.auth.dto.ValidateTokenRequest;
import com.chatplatform.auth.dto.ValidateTokenResponse;
import com.chatplatform.auth.service.JwtService;
import com.chatplatform.auth.service.RateLimitService;
import com.chatplatform.auth.service.UserService;
import com.chatplatform.auth.service.UserService.UserInfo;
import com.chatplatform.common.dto.ApiResponse;
import com.chatplatform.common.exception.AuthenticationException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Authentication Controller
 * Provides login, registration, token refresh, and validation endpoints
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final JwtService jwtService;
    private final RateLimitService rateLimitService;

    /**
     * User login
     */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<TokenResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {

        String clientIp = getClientIp(httpRequest);
        String identifier = request.getUsername() + ":" + clientIp;

        // Check rate limit
        if (rateLimitService.isLoginRateLimited(identifier)) {
            long remainingTime = rateLimitService.getRemainingTime("login", identifier);
            log.warn("Login rate limited for user: {}, IP: {}", request.getUsername(), clientIp);
            throw new AuthenticationException(
                    String.format("Too many login attempts. Please try again in %d seconds.", remainingTime),
                    "RATE_LIMITED"
            );
        }

        log.info("Login request for user: {} from IP: {}", request.getUsername(), clientIp);

        UserInfo user = userService.authenticate(request.getUsername(), request.getPassword());

        if (user == null) {
            // Record failed attempt
            rateLimitService.recordLoginAttempt(identifier);
            long remaining = rateLimitService.getRemainingLoginAttempts(identifier);
            log.warn("Login failed for user: {}, remaining attempts: {}", request.getUsername(), remaining);
            throw AuthenticationException.invalidCredentials();
        }

        // Reset rate limit on successful login
        rateLimitService.resetLoginRateLimit(identifier);

        TokenResponse tokens = jwtService.generateTokens(user.userId(), user.tenantId());

        log.info("User logged in successfully: userId={}", user.userId());

        return ResponseEntity.ok(ApiResponse.success("Login successful", tokens));
    }

    /**
     * User registration
     * Note: In production, this should require admin privileges or invitation
     */
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<TokenResponse>> register(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {

        String clientIp = getClientIp(httpRequest);

        // Check rate limit
        if (rateLimitService.isRegisterRateLimited(clientIp)) {
            long remainingTime = rateLimitService.getRemainingTime("register", clientIp);
            log.warn("Registration rate limited for IP: {}", clientIp);
            return ResponseEntity.status(429)
                    .body(ApiResponse.error(
                            String.format("Too many registration attempts. Please try again in %d seconds.", remainingTime),
                            "RATE_LIMITED"
                    ));
        }

        // Validate input
        if (request.getUsername() == null || request.getUsername().length() < 3) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Username must be at least 3 characters", "INVALID_USERNAME"));
        }

        if (request.getPassword() == null || request.getPassword().length() < 8) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Password must be at least 8 characters", "INVALID_PASSWORD"));
        }

        // Validate password strength
        if (!isPasswordStrong(request.getPassword())) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(
                            "Password must contain uppercase, lowercase, number, and special character",
                            "WEAK_PASSWORD"
                    ));
        }

        log.info("Registration request for user: {} from IP: {}", request.getUsername(), clientIp);

        UserInfo user = userService.register(
                request.getUsername(),
                request.getPassword(),
                request.getTenantId()
        );

        if (user == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Username already exists", "USER_EXISTS"));
        }

        // Record registration attempt
        rateLimitService.recordRegisterAttempt(clientIp);

        TokenResponse tokens = jwtService.generateTokens(user.userId(), user.tenantId());

        log.info("User registered successfully: userId={}, username={}", user.userId(), request.getUsername());

        return ResponseEntity.ok(ApiResponse.success("Registration successful", tokens));
    }

    /**
     * Refresh token
     */
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<TokenResponse>> refreshToken(
            @Valid @RequestBody RefreshTokenRequest request) {

        log.info("Token refresh request");

        TokenResponse tokens = jwtService.refreshToken(request.getRefreshToken());

        return ResponseEntity.ok(ApiResponse.success("Token refreshed", tokens));
    }

    /**
     * Validate token (for internal service calls)
     */
    @PostMapping("/validate")
    public ResponseEntity<ApiResponse<ValidateTokenResponse>> validateToken(
            @Valid @RequestBody ValidateTokenRequest request) {

        ValidateTokenResponse response = jwtService.validateToken(request.getToken());

        if (!response.isValid()) {
            return ResponseEntity.ok(ApiResponse.error("Invalid token", "INVALID_TOKEN"));
        }

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    /**
     * Logout
     */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @RequestHeader(value = "X-User-ID", required = false) String userId,
            @RequestHeader(value = "X-Tenant-ID", required = false) String tenantId,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        log.info("Logout request for user: {}", userId);

        // Extract token from header if available for blacklisting
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String token = authHeader.substring(7);
            jwtService.blacklistToken(token);
        }

        if (userId != null && tenantId != null) {
            jwtService.logout(userId, tenantId);
        }

        return ResponseEntity.ok(ApiResponse.success("Logged out successfully", null));
    }

    /**
     * Get client IP address from request
     */
    private String getClientIp(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }

        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isEmpty()) {
            return xRealIp;
        }

        return request.getRemoteAddr();
    }

    /**
     * Check password strength
     */
    private boolean isPasswordStrong(String password) {
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;

        for (char c : password.toCharArray()) {
            if (Character.isUpperCase(c)) hasUpper = true;
            else if (Character.isLowerCase(c)) hasLower = true;
            else if (Character.isDigit(c)) hasDigit = true;
            else hasSpecial = true;
        }

        return hasUpper && hasLower && hasDigit && hasSpecial;
    }
}
