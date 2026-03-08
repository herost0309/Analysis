package com.chatplatform.auth.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * User Service
 * MVP: In-memory user store for demonstration
 * Production: Replace with database-backed user store
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final PasswordEncoder passwordEncoder;

    // MVP: In-memory user store
    // In production, replace with database
    private final Map<String, UserInfo> users = new ConcurrentHashMap<>();

    /**
     * Initialize with test users
     */
    {
        // Test user for development
        users.put("testuser", new UserInfo(
                "user-001",
                "testuser",
                "$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iKT9rCpCjMPsQvVCEh7m8mYPIIqi", // password: "password"
                "tenant-001"
        ));
    }

    /**
     * Authenticate user
     */
    public UserInfo authenticate(String username, String password) {
        UserInfo user = users.get(username);
        if (user == null) {
            log.warn("User not found: {}", username);
            return null;
        }

        if (!passwordEncoder.matches(password, user.password())) {
            log.warn("Invalid password for user: {}", username);
            return null;
        }

        log.info("User authenticated: {}", username);
        return user;
    }

    /**
     * Get user by ID
     */
    public UserInfo getUserById(String userId) {
        return users.values().stream()
                .filter(u -> u.userId().equals(userId))
                .findFirst()
                .orElse(null);
    }

    /**
     * Register new user (MVP only - no validation)
     */
    public UserInfo register(String username, String password, String tenantId) {
        if (users.containsKey(username)) {
            return null;
        }

        String userId = UUID.randomUUID().toString();
        UserInfo user = new UserInfo(
                userId,
                username,
                passwordEncoder.encode(password),
                tenantId != null ? tenantId : "default"
        );
        users.put(username, user);

        log.info("User registered: {}", username);
        return user;
    }

    /**
     * User info record
     */
    public record UserInfo(
            String userId,
            String username,
            String password,
            String tenantId
    ) {}
}
