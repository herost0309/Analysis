package com.chatplatform.config.repository;

import com.chatplatform.config.entity.TenantConfig;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Tenant Config Repository
 */
@Repository
public interface TenantConfigRepository extends MongoRepository<TenantConfig, String> {

    Optional<TenantConfig> findByTenantId(String tenantId);

    Optional<TenantConfig> findByTenantIdAndRegion(String tenantId, String region);

    void deleteByTenantId(String tenantId);
}
