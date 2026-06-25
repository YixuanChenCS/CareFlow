package com.pm.patientservice.model;

public enum KafkaOutboxStatus {
    PENDING,
    RETRYING,
    SENT,
    FAILED
}
