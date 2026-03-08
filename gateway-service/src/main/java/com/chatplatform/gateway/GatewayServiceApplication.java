package com.chatplatform.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * Gateway Service Application
 * WebSocket gateway with authentication and session management
 */
@SpringBootApplication
@ComponentScan(basePackages = "com.chatplatform")
public class GatewayServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayServiceApplication.class, args);
    }
}
