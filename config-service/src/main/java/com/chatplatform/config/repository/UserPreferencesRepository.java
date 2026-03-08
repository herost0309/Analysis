package com.chatplatform.config.repository;

import com.chatplatform.config.entity.UserPreferences;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * User Preferences Repository
 */
@Repository
public interface UserPreferencesRepository extends MongoRepository<UserPreferences, String> {

    Optional<UserPreferences> findByUserIdAndTenantId(String userId, String tenantId);

    void deleteByUserIdAndTenantId(String userId, String tenantId);
}
