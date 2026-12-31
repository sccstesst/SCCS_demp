package vn.sccs.session.view;

import java.time.Instant;
import vn.sccs.session.entity.ShoppingSession;

public record SessionResponse(
    String sessionId,
    String cabinetId,
    Long studentAccountId,
    String status,
    boolean openAckReceived,
    boolean doorClosedConfirmed,
    boolean iotConnected,
    String accessGrantRef,
    String failureReason,
    Instant requestedAt,
    Instant openedAt,
    Instant closedAt,
    Instant reconcilingAt,
    Instant endedAt,
    Instant expiresAt,
    Instant lastHeartbeatAt
) {
    public static SessionResponse from(ShoppingSession s) {
        return new SessionResponse(
            s.getId(),
            s.getCabinetId(),
            s.getStudentAccountId(),
            s.getStatus().name(),
            s.isOpenAckReceived(),
            s.isDoorClosedConfirmed(),
            s.isIotConnected(),
            s.getAccessGrantRef(),
            s.getFailureReason(),
            s.getRequestedAt(),
            s.getOpenedAt(),
            s.getClosedAt(),
            s.getReconcilingAt(),
            s.getEndedAt(),
            s.getExpiresAt(),
            s.getLastHeartbeatAt()
        );
    }
}
