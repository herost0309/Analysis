package com.chatplatform.conversation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * Conversation Service Application
 * Handles conversation processing, AI Bot integration, and message routing
 */
@SpringBootApplication
@ComponentScan(basePackages = "com.chatplatform")
public class ConversationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConversationServiceApplication.class, args);
    }
}
