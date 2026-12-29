package io.reflectoring.demo.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface SecurityAuditEventRepository extends JpaRepository<SecurityAuditEvent, Long> {

    Page<SecurityAuditEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<SecurityAuditEvent> findByActorIdOrderByCreatedAtDesc(Long actorId, Pageable pageable);

    List<SecurityAuditEvent> findByActorId(Long actorId);

    long countByEventTypeAndCreatedAtAfter(String eventType, Instant since);
}
