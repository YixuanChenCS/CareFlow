package com.pm.patientservice.repository;

import com.pm.patientservice.model.KafkaOutboxEvent;
import com.pm.patientservice.model.KafkaOutboxStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KafkaOutboxEventRepository extends JpaRepository<KafkaOutboxEvent, String> {

    List<KafkaOutboxEvent> findByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            Collection<KafkaOutboxStatus> statuses,
            Instant nextAttemptAt,
            Pageable pageable
    );
}
