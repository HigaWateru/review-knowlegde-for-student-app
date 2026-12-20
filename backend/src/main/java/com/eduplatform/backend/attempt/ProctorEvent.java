package com.eduplatform.backend.attempt;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "proctor_events")
public class ProctorEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_id", nullable = false)
    private Long attemptId;

    @Column(name = "event_type", nullable = false, columnDefinition = "ENUM('TAB_HIDDEN','WINDOW_BLUR','APP_BACKGROUNDED')")
    private String eventType;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Column(name = "client_platform", nullable = false, columnDefinition = "ENUM('WEB','ANDROID','IOS')")
    private String clientPlatform = "WEB";

    @Column(columnDefinition = "JSON")
    private String metadata;

    @PrePersist void onCreate() { if (occurredAt == null) occurredAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getAttemptId() { return attemptId; }
    public void setAttemptId(Long attemptId) { this.attemptId = attemptId; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public Instant getOccurredAt() { return occurredAt; }
    public void setOccurredAt(Instant occurredAt) { this.occurredAt = occurredAt; }
    public Integer getDurationMs() { return durationMs; }
    public void setDurationMs(Integer durationMs) { this.durationMs = durationMs; }
    public String getClientPlatform() { return clientPlatform; }
    public void setClientPlatform(String clientPlatform) { this.clientPlatform = clientPlatform; }
    public String getMetadata() { return metadata; }
    public void setMetadata(String metadata) { this.metadata = metadata; }
}
