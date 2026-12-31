package vn.sccs.session.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "session_state_logs")
public class SessionStateLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false, length = 36)
    private String sessionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 32)
    private SessionStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 32)
    private SessionStatus toStatus;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "actor_type", nullable = false, length = 32)
    private String actorType;

    @Column(name = "actor_ref", length = 64)
    private String actorRef;

    @Column(length = 500)
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SessionStateLog() {}

    public SessionStateLog(
            String sessionId,
            SessionStatus fromStatus,
            SessionStatus toStatus,
            String eventType,
            String actorType,
            String actorRef,
            String note,
            Instant createdAt) {
        this.sessionId = sessionId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.eventType = eventType;
        this.actorType = actorType;
        this.actorRef = actorRef;
        this.note = note;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getSessionId() { return sessionId; }
    public SessionStatus getFromStatus() { return fromStatus; }
    public SessionStatus getToStatus() { return toStatus; }
    public String getEventType() { return eventType; }
    public String getActorType() { return actorType; }
    public String getActorRef() { return actorRef; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
