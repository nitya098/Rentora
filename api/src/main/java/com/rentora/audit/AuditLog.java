package com.rentora.audit;

import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records what happened to a tenancy and who did it. Called inside the same transaction as the change,
 * so an action and its audit entry are saved together or not at all.
 */
@Service
public class AuditLog {

    private final AuditEventRepository events;
    private final Clock clock;

    public AuditLog(AuditEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID tenancyId, UUID actorId, String action, String summary) {
        events.save(new AuditEvent(tenancyId, actorId, action, summary, clock.instant()));
    }
}
