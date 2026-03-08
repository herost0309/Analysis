package com.chatplatform.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Agent Connector Application
 * Handles Genesys WebSocket connections and human agent routing
 */
@SpringBootApplication
@ComponentScan(basePackages = "com.chatplatform")
@EnableScheduling
public class AgentConnectorApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentConnectorApplication.class, args);
    }
}
