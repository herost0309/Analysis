package com.chatplatform.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * Config Service Application
 * Handles configuration management, user preferences, tenant configs, and regional settings
 */
@SpringBootApplication
@ComponentScan(basePackages = "com.chatplatform")
public class ConfigServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigServiceApplication.class, args);
    }
}
