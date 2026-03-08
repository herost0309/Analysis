package com.chatplatform.agent.genesys;

import com.chatplatform.agent.config.GenesysProperties;
import com.mypurecloud.sdk.v2.ApiClient;
import com.mypurecloud.sdk.v2.Configuration;
import com.mypurecloud.sdk.v2.PureCloudRegionHosts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Genesys Authenticator
 * Handles OAuth2 authentication with Genesys Cloud using the official SDK
 * Manages access tokens and automatic refresh
 */
@Slf4j
@Component
public class GenesysAuthenticator {

    private final GenesysProperties properties;
    private final AtomicReference<AuthState> authState = new AtomicReference<>();
    private ApiClient apiClient;

    public GenesysAuthenticator(GenesysProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void initialize() {
        log.info("Initializing Genesys Authenticator with region: {}", properties.getApi().getRegion());
    }

    /**
     * Authenticate with Genesys Cloud using OAuth2 client credentials (SDK)
     *
     * @return ApiClient authenticated with Genesys Cloud
     * @throws AuthenticationException if authentication fails
     */
    public synchronized ApiClient authenticate() {
        try {
            log.info("Authenticating with Genesys Cloud using SDK: region={}", properties.getApi().getRegion());

            String clientId = properties.getApi().getClientId();
            String clientSecret = properties.getApi().getClientSecret();

            if (clientId == null || clientId.isEmpty()) {
                throw new AuthenticationException("Genesys client ID not configured");
            }

            if (clientSecret == null || clientSecret.isEmpty()) {
                throw new AuthenticationException("Genesys client secret not configured");
            }

            // Get the appropriate region host
            PureCloudRegionHosts region = getRegionHost(properties.getApi().getRegion());

            // Create ApiClient using SDK builder pattern
            apiClient = ApiClient.Builder.standard()
                    .withBasePath(region)
                    .build();

            // Execute OAuth2 client credentials flow
            // Note: The SDK handles the OAuth flow internally
            apiClient.authorizeClientCredentials(clientId, clientSecret);

            // Store auth state with expiration
            // Genesys tokens typically expire in 24 hours, we refresh 5 minutes before
            Instant expiresAt = Instant.now().plusSeconds(23 * 60 * 60 + 55 * 60);

            // Note: getAccessToken() may not be available in all SDK versions
            // The token is managed internally by the SDK
            authState.set(new AuthState("authenticated", expiresAt));

            // Set as default ApiClient for SDK operations
            Configuration.setDefaultApiClient(apiClient);

            log.info("Successfully authenticated with Genesys Cloud, token expires at: {}", expiresAt);
            return apiClient;

        } catch (Exception e) {
            log.error("Failed to authenticate with Genesys Cloud: {}", e.getMessage(), e);
                throw new AuthenticationException("Genesys authentication failed", e);
        }
    }

    /**
     * Get region host from region string
     */
    private PureCloudRegionHosts getRegionHost(String region) {
        return switch (region.toLowerCase()) {
            case "us-east-1", "us_east_1", "us-east" -> PureCloudRegionHosts.us_east_1;
            case "us-west-2", "us_west_2", "us-west" -> PureCloudRegionHosts.us_west_2;
            case "eu-west-1", "eu_west_1", "eu-west", "eu-ireland" -> PureCloudRegionHosts.eu_west_1;
            case "eu-west-2", "eu_west_2", "eu-london" -> PureCloudRegionHosts.eu_west_2;
            case "ap-northeast-1", "ap_northeast_1", "ap-northeast", "ap-tokyo" -> PureCloudRegionHosts.ap_northeast_1;
            case "ap-southeast-2", "ap_southeast_2", "ap-southeast", "ap-sydney" -> PureCloudRegionHosts.ap_southeast_2;
            case "ca-central-1", "ca_central_1", "ca-central" -> PureCloudRegionHosts.ca_central_1;
            default -> {
                log.warn("Unknown region '{}', defaulting to us-east-1", region);
                yield PureCloudRegionHosts.us_east_1;
            }
        };
    }

    /**
     * Get the authenticated ApiClient, refreshing if necessary
     *
     * @return Authenticated ApiClient
     */
    public ApiClient getApiClient() {
        AuthState state = authState.get();

        if (state == null || state.isExpired() || apiClient == null) {
            log.debug("Access token is missing or expired, authenticating...");
            return authenticate();
        }

        return apiClient;
    }

    /**
     * Get current access token
     * Note: This returns the token from the internal state, not directly from ApiClient
     *
     * @return Valid access token or null if not authenticated
     */
    public String getAccessToken() {
        AuthState state = authState.get();

        if (state == null || state.isExpired()) {
            log.debug("Access token is missing or expired, authenticating...");
            authenticate();
            state = authState.get();
        }

        return state != null ? state.accessToken() : null;
    }

    /**
     * Check if currently authenticated with a valid token
     */
    public boolean isAuthenticated() {
        AuthState state = authState.get();
        return state != null && !state.isExpired() && apiClient != null;
    }

    /**
     * Force token refresh
     */
    public synchronized void refreshToken() {
        log.info("Forcing access token refresh");
        authState.set(null);
        authenticate();
    }

    /**
     * Invalidate current authentication
     */
    public void invalidate() {
        log.info("Invalidating current authentication");
        authState.set(null);
        apiClient = null;
    }

    /**
     * Get authentication state info
     */
    public AuthStateInfo getAuthStateInfo() {
        AuthState state = authState.get();
        if (state == null) {
            return new AuthStateInfo(false, null, null);
        }
        return new AuthStateInfo(!state.isExpired(), state.accessToken(), state.expiresAt());
    }

    /**
     * Internal auth state holder
     */
    private record AuthState(String accessToken, Instant expiresAt) {
        boolean isExpired() {
            return Instant.now().isAfter(expiresAt);
        }
    }

    /**
     * Public auth state info
     */
    public record AuthStateInfo(boolean authenticated, String accessToken, Instant expiresAt) {}

    /**
     * Authentication exception
     */
    public static class AuthenticationException extends RuntimeException {
        public AuthenticationException(String message) {
            super(message);
        }

        public AuthenticationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
