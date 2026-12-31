package vn.sccs.audit.view;

import java.time.Instant;
import vn.sccs.audit.entity.AuditLog;

public record AuditLogResponse(
    Long id,
    Long actorAccountId,
    String actorEmail,
    String actorRole,
    String action,
    String resourceType,
    String resourceId,
    String outcome,
    String details,
    Instant createdAt
) {
    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(
            log.getId(),
            log.getActorAccountId(),
            log.getActorEmail(),
            log.getActorRole(),
            log.getAction(),
            log.getResourceType(),
            log.getResourceId(),
            log.getOutcome(),
            log.getDetails(),
            log.getCreatedAt()
        );
    }
}
