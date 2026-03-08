package com.chatplatform.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * Auth Service Application
 * Handles JWT token issuance and authentication
 */
@SpringBootApplication
@ComponentScan(basePackages = "com.chatplatform")
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
