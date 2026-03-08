package com.chatplatform.agent.config;

import com.chatplatform.agent.genesys.GenesysClientManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Component;

/**
 * Genesys Health Indicator
 * Provides health status for Genesys connection
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBean(GenesysClientManager.class)
public class GenesysHealthIndicator implements HealthIndicator {

    private final GenesysClientManager genesysClientManager;

    @Override
    public Health health() {
        try {
            GenesysClientManager.ConnectionStatus status = genesysClientManager.getConnectionStatus();

            if (status.connected()) {
                return Health.up()
                        .withDetail("status", "CONNECTED")
                        .withDetail("channelId", status.channelId())
                        .withDetail("authenticated", status.authenticated())
                        .build();
            } else if (status.connecting()) {
                return Health.status("CONNECTING")
                        .withDetail("status", "CONNECTING")
                        .withDetail("retryCount", status.retryCount())
                        .build();
            } else {
                return Health.down()
                        .withDetail("status", "DISCONNECTED")
                        .withDetail("retryCount", status.retryCount())
                        .build();
            }
        } catch (Exception e) {
            log.error("Error checking Genesys health", e);
            return Health.down()
                    .withDetail("error", e.getMessage())
                    .build();
        }
    }
}
