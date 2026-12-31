package vn.sccs.session.view;

import java.time.Instant;
import vn.sccs.session.entity.SessionStateLog;

public record SessionStateLogResponse(
    Long id,
    String sessionId,
    String fromStatus,
    String toStatus,
    String eventType,
    String actorType,
    String actorRef,
    String note,
    Instant createdAt
) {
    public static SessionStateLogResponse from(SessionStateLog l) {
        return new SessionStateLogResponse(
            l.getId(),
            l.getSessionId(),
            l.getFromStatus() == null ? null : l.getFromStatus().name(),
            l.getToStatus().name(),
            l.getEventType(),
            l.getActorType(),
            l.getActorRef(),
            l.getNote(),
            l.getCreatedAt()
        );
    }
}
