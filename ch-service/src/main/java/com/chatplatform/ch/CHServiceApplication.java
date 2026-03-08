package com.chatplatform.ch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * CH Service (Channel History) Application
 * Handles chat message persistence, encryption, and synchronization
 */
@SpringBootApplication
@ComponentScan(basePackages = "com.chatplatform")
@EnableScheduling
public class CHServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CHServiceApplication.class, args);
    }
}
