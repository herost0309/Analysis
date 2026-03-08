package com.chatplatform.config.service;

import com.chatplatform.config.dto.TenantConfigDto;
import com.chatplatform.config.entity.TenantConfig;
import com.chatplatform.config.repository.TenantConfigRepository;
import com.chatplatform.common.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Tenant Config Service
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TenantConfigService {

    private final TenantConfigRepository repository;

    /**
     * Get tenant config
     */
    public TenantConfigDto getTenantConfig(String tenantId, String region) {
        return repository.findByTenantIdAndRegion(tenantId, region)
                .map(this::toDto)
                .orElseGet(() -> getDefaultTenantConfig(tenantId, region));
    }

    /**
     * Save tenant config
     */
    public TenantConfigDto saveTenantConfig(TenantConfigDto dto) {
        TenantConfig entity = toEntity(dto);
        entity.setCreatedAt(Instant.now());
        entity.setUpdatedAt(Instant.now());

        TenantConfig saved = repository.save(entity);
        log.info("Tenant config saved: tenantId={}, region={}", dto.getTenantId(), dto.getRegion());

        return toDto(saved);
    }

    /**
     * Update tenant config
     */
    public TenantConfigDto updateTenantConfig(String tenantId, String region, TenantConfigDto dto) {
        TenantConfig existing = repository.findByTenantIdAndRegion(tenantId, region)
                .orElseThrow(() -> NotFoundException.tenant(tenantId));

        // Update fields
        existing.setBotConfig(toBotConfig(dto.getBotConfig()));
        existing.setFeatures(dto.getFeatures());
        existing.setSettings(dto.getSettings());
        existing.setUpdatedAt(Instant.now());

        TenantConfig saved = repository.save(existing);
        log.info("Tenant config updated: tenantId={}, region={}", tenantId, region);

        return toDto(saved);
    }

    /**
     * Delete tenant config
     */
    public void deleteTenantConfig(String tenantId) {
        repository.deleteByTenantId(tenantId);
        log.info("Tenant config deleted: tenantId={}", tenantId);
    }

    private TenantConfigDto getDefaultTenantConfig(String tenantId, String region) {
        Map<String, TenantConfigDto.ProviderConfigDto> providers = new HashMap<>();
        providers.put("openai", TenantConfigDto.ProviderConfigDto.builder()
                .endpoint("https://api.openai.com/v1")
                .model("gpt-4o")
                .build());

        return TenantConfigDto.builder()
                .tenantId(tenantId)
                .region(region)
                .botConfig(TenantConfigDto.BotConfigDto.builder()
                        .defaultProvider("openai")
                        .fallbackProvider("claude")
                        .providers(providers)
                        .build())
                .features(new HashMap<>())
                .settings(new HashMap<>())
                .build();
    }

    private TenantConfigDto toDto(TenantConfig entity) {
        Map<String, TenantConfigDto.ProviderConfigDto> providers = new HashMap<>();
        if (entity.getBotConfig() != null && entity.getBotConfig().getProviders() != null) {
            entity.getBotConfig().getProviders().forEach((key, value) -> {
                providers.put(key, TenantConfigDto.ProviderConfigDto.builder()
                        .endpoint(value.getEndpoint())
                        .model(value.getModel())
                        .options(value.getOptions())
                        .build());
            });
        }

        return TenantConfigDto.builder()
                .tenantId(entity.getTenantId())
                .region(entity.getRegion())
                .botConfig(TenantConfigDto.BotConfigDto.builder()
                        .defaultProvider(entity.getBotConfig() != null ? entity.getBotConfig().getDefaultProvider() : null)
                        .fallbackProvider(entity.getBotConfig() != null ? entity.getBotConfig().getFallbackProvider() : null)
                        .providers(providers)
                        .build())
                .features(entity.getFeatures())
                .settings(entity.getSettings())
                .build();
    }

    private TenantConfig toEntity(TenantConfigDto dto) {
        return TenantConfig.builder()
                .tenantId(dto.getTenantId())
                .region(dto.getRegion())
                .botConfig(toBotConfig(dto.getBotConfig()))
                .features(dto.getFeatures())
                .settings(dto.getSettings())
                .build();
    }

    private TenantConfig.BotConfig toBotConfig(TenantConfigDto.BotConfigDto dto) {
        if (dto == null) return null;

        Map<String, TenantConfig.ProviderConfig> providers = new HashMap<>();
        if (dto.getProviders() != null) {
            dto.getProviders().forEach((key, value) -> {
                providers.put(key, TenantConfig.ProviderConfig.builder()
                        .endpoint(value.getEndpoint())
                        .model(value.getModel())
                        .options(value.getOptions())
                        .build());
            });
        }

        return TenantConfig.BotConfig.builder()
                .defaultProvider(dto.getDefaultProvider())
                .fallbackProvider(dto.getFallbackProvider())
                .providers(providers)
                .build();
    }
}
