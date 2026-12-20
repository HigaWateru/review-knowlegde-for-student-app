package com.eduplatform.backend.grading;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AiQuotaConfigRepository extends JpaRepository<AiQuotaConfig, Long> {
    Optional<AiQuotaConfig> findByScopeTypeAndScopeId(String scopeType, Long scopeId);
}
