package com.eduplatform.backend.grading;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "ai_quota_configs")
public class AiQuotaConfig {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scope_type", nullable = false, columnDefinition = "ENUM('SYSTEM','TEACHER')")
    private String scopeType = "SYSTEM";

    @Column(name = "scope_id", nullable = false)
    private Long scopeId = 0L;

    @Column(name = "daily_limit", nullable = false)
    private Integer dailyLimit = 500;

    @Column(name = "monthly_limit", nullable = false)
    private Integer monthlyLimit = 10000;

    @Column(name = "used_today", nullable = false)
    private Integer usedToday = 0;

    @Column(name = "used_month", nullable = false)
    private Integer usedMonth = 0;

    @Column(name = "last_reset_date", nullable = false)
    private LocalDate lastResetDate = LocalDate.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist @PreUpdate void onTouch() { updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public String getScopeType() { return scopeType; }
    public void setScopeType(String scopeType) { this.scopeType = scopeType; }
    public Long getScopeId() { return scopeId; }
    public void setScopeId(Long scopeId) { this.scopeId = scopeId; }
    public Integer getDailyLimit() { return dailyLimit; }
    public void setDailyLimit(Integer dailyLimit) { this.dailyLimit = dailyLimit; }
    public Integer getMonthlyLimit() { return monthlyLimit; }
    public void setMonthlyLimit(Integer monthlyLimit) { this.monthlyLimit = monthlyLimit; }
    public Integer getUsedToday() { return usedToday; }
    public void setUsedToday(Integer usedToday) { this.usedToday = usedToday; }
    public Integer getUsedMonth() { return usedMonth; }
    public void setUsedMonth(Integer usedMonth) { this.usedMonth = usedMonth; }
    public LocalDate getLastResetDate() { return lastResetDate; }
    public void setLastResetDate(LocalDate lastResetDate) { this.lastResetDate = lastResetDate; }
}
