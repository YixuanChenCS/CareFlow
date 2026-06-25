package com.pm.patientservice.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "kafka_outbox_event")
public class KafkaOutboxEvent {

    @Id
    @Column(nullable = false, updatable = false, length = 36)
    private String id;

    @Column(nullable = false, length = 255)
    private String topic;

    @Column(nullable = false, length = 128)
    private String eventType;

    @Column(nullable = false, length = 64)
    private String aggregateId;

    @Lob
    @JdbcTypeCode(SqlTypes.BINARY)
    @Column(nullable = false)
    private byte[] payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private KafkaOutboxStatus status;

    @Column(nullable = false)
    private int attemptCount;

    @Column(columnDefinition = "TEXT")
    private String lastError;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(nullable = false)
    private Instant nextAttemptAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant lastAttemptAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant completedAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(nullable = false)
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
        if (status == null) {
            status = KafkaOutboxStatus.PENDING;
        }
        if (createdAt == null) {
            createdAt = now;
        }
        if (nextAttemptAt == null) {
            nextAttemptAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public void markInitialFailure(String errorMessage, Instant retryAt) {
        this.attemptCount = 1;
        this.lastAttemptAt = Instant.now();
        this.lastError = errorMessage;
        this.nextAttemptAt = retryAt;
        this.status = KafkaOutboxStatus.PENDING;
    }

    public void markRetryFailure(String errorMessage, Instant retryAt) {
        this.attemptCount += 1;
        this.lastAttemptAt = Instant.now();
        this.lastError = errorMessage;
        this.nextAttemptAt = retryAt;
        this.status = KafkaOutboxStatus.RETRYING;
    }

    public void markSent() {
        this.status = KafkaOutboxStatus.SENT;
        this.lastError = null;
        this.completedAt = Instant.now();
        this.nextAttemptAt = completedAt;
    }

    public void markFailed(String errorMessage) {
        this.attemptCount += 1;
        this.lastAttemptAt = Instant.now();
        this.lastError = errorMessage;
        this.status = KafkaOutboxStatus.FAILED;
        this.nextAttemptAt = lastAttemptAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTopic() {
        return topic;
    }

    public void setTopic(String topic) {
        this.topic = topic;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getAggregateId() {
        return aggregateId;
    }

    public void setAggregateId(String aggregateId) {
        this.aggregateId = aggregateId;
    }

    public byte[] getPayload() {
        return payload;
    }

    public void setPayload(byte[] payload) {
        this.payload = payload;
    }

    public KafkaOutboxStatus getStatus() {
        return status;
    }

    public void setStatus(KafkaOutboxStatus status) {
        this.status = status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(int attemptCount) {
        this.attemptCount = attemptCount;
    }

    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public void setNextAttemptAt(Instant nextAttemptAt) {
        this.nextAttemptAt = nextAttemptAt;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public void setLastAttemptAt(Instant lastAttemptAt) {
        this.lastAttemptAt = lastAttemptAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
