package vn.sccs.session.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "shopping_sessions")
public class ShoppingSession {
    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "cabinet_id", nullable = false, length = 64)
    private String cabinetId;

    @Column(name = "student_account_id", nullable = false)
    private Long studentAccountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SessionStatus status;

    @Column(name = "active_cabinet_lock", unique = true, length = 64)
    private String activeCabinetLock;

    @Column(name = "open_ack_received", nullable = false)
    private boolean openAckReceived;

    @Column(name = "door_closed_confirmed", nullable = false)
    private boolean doorClosedConfirmed;

    @Column(name = "iot_connected", nullable = false)
    private boolean iotConnected;

    @Column(name = "access_grant_ref", length = 64)
    private String accessGrantRef;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "opened_at")
    private Instant openedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "reconciling_at")
    private Instant reconcilingAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected ShoppingSession() {}

    public ShoppingSession(
            String id,
            String cabinetId,
            Long studentAccountId,
            String accessGrantRef,
            Instant requestedAt,
            Instant expiresAt) {
        this.id = id;
        this.cabinetId = cabinetId;
        this.studentAccountId = studentAccountId;
        this.status = SessionStatus.OPEN_REQUESTED;
        this.activeCabinetLock = cabinetId;
        this.openAckReceived = false;
        this.doorClosedConfirmed = false;
        this.iotConnected = true;
        this.accessGrantRef = accessGrantRef;
        this.requestedAt = requestedAt;
        this.expiresAt = expiresAt;
        this.lastHeartbeatAt = requestedAt;
    }

    public String getId() { return id; }
    public String getCabinetId() { return cabinetId; }
    public Long getStudentAccountId() { return studentAccountId; }
    public SessionStatus getStatus() { return status; }
    public String getActiveCabinetLock() { return activeCabinetLock; }
    public boolean isOpenAckReceived() { return openAckReceived; }
    public boolean isDoorClosedConfirmed() { return doorClosedConfirmed; }
    public boolean isIotConnected() { return iotConnected; }
    public String getAccessGrantRef() { return accessGrantRef; }
    public String getFailureReason() { return failureReason; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getOpenedAt() { return openedAt; }
    public Instant getClosedAt() { return closedAt; }
    public Instant getReconcilingAt() { return reconcilingAt; }
    public Instant getEndedAt() { return endedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getLastHeartbeatAt() { return lastHeartbeatAt; }
    public long getVersion() { return version; }

    public void markDoorOpen(Instant now, Instant doorTimeoutAt) {
        this.status = SessionStatus.DOOR_OPEN;
        this.openAckReceived = true;
        this.iotConnected = true;
        this.openedAt = now;
        this.expiresAt = doorTimeoutAt;
        this.lastHeartbeatAt = now;
        this.failureReason = null;
    }

    public void markDoorClosed(Instant now) {
        this.status = SessionStatus.DOOR_CLOSED;
        this.doorClosedConfirmed = true;
        this.iotConnected = true;
        this.closedAt = now;
        this.expiresAt = null;
        this.lastHeartbeatAt = now;
    }

    public void markReconciling(Instant now) {
        this.status = SessionStatus.RECONCILING;
        this.reconcilingAt = now;
        this.expiresAt = null;
        this.failureReason = null;
    }

    public void markInterrupted(Instant now, String reason, boolean iotConnected) {
        this.status = SessionStatus.INTERRUPTED;
        this.iotConnected = iotConnected;
        this.failureReason = reason;
        this.expiresAt = null;
        this.lastHeartbeatAt = now;
    }

    public void markExceptionPending(String reason) {
        this.status = SessionStatus.EXCEPTION_PENDING;
        this.failureReason = reason;
        this.expiresAt = null;
    }

    public void markCompleted(Instant now) {
        this.status = SessionStatus.COMPLETED;
        this.endedAt = now;
        this.expiresAt = null;
        this.activeCabinetLock = null;
    }

    public void markCancelled(Instant now, String reason) {
        this.status = SessionStatus.CANCELLED;
        this.endedAt = now;
        this.expiresAt = null;
        this.failureReason = reason;
        this.activeCabinetLock = null;
    }

    public void recordHeartbeat(Instant now) {
        this.iotConnected = true;
        this.lastHeartbeatAt = now;
    }
}
