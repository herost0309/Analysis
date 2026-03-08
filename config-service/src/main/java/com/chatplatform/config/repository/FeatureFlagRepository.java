package com.chatplatform.config.repository;

import com.chatplatform.config.entity.FeatureFlag;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Feature Flag Repository
 */
@Repository
public interface FeatureFlagRepository extends MongoRepository<FeatureFlag, String> {

    Optional<FeatureFlag> findByFlagKey(String flagKey);

    void deleteByFlagKey(String flagKey);
}
