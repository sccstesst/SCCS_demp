package vn.sccs.cabinet.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "cabinet_access_sessions")
public class CabinetAccessSession {
    @Id
    @Column(name = "cabinet_id")
    private Long cabinetId;
    @Column(name = "session_id", nullable = false, unique = true, length = 36)
    private String sessionId;
    @Column(name = "account_id", nullable = false)
    private Long accountId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32)
    private AccessSessionState state;
    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    protected CabinetAccessSession() {}
    public CabinetAccessSession(Long cabinetId, String sessionId, Long accountId) {
        this.cabinetId = cabinetId;
        this.sessionId = sessionId;
        this.accountId = accountId;
        this.state = AccessSessionState.OPEN_PENDING;
        this.startedAt = Instant.now();
    }
    public Long getCabinetId() { return cabinetId; }
    public String getSessionId() { return sessionId; }
    public Long getAccountId() { return accountId; }
    public AccessSessionState getState() { return state; }
    public Instant getStartedAt() { return startedAt; }
    public void markActive() { this.state = AccessSessionState.ACTIVE; }
}
