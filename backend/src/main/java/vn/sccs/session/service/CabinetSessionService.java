package vn.sccs.session.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.identity.Role;
import vn.sccs.session.entity.*;
import vn.sccs.session.model.IoTEventRequest;
import vn.sccs.session.model.RecoveryRequest;
import vn.sccs.session.model.StartSessionRequest;
import vn.sccs.session.repo.SessionStateLogRepository;
import vn.sccs.session.repo.ShoppingSessionRepository;
import vn.sccs.session.view.SessionResponse;
import vn.sccs.session.view.SessionStateLogResponse;

@Service
public class CabinetSessionService {
    private static final Logger log = LoggerFactory.getLogger(CabinetSessionService.class);

    private final ShoppingSessionRepository sessions;
    private final SessionStateLogRepository stateLogs;
    private final AccountRepository accounts;
    private final Clock clock;
    private final long openAckTimeoutSeconds;
    private final long doorOpenTimeoutSeconds;

    public CabinetSessionService(
            ShoppingSessionRepository sessions,
            SessionStateLogRepository stateLogs,
            AccountRepository accounts,
            Clock clock,
            @Value("${sccs.session.open-ack-timeout-seconds:15}") long openAckTimeoutSeconds,
            @Value("${sccs.session.door-open-timeout-seconds:180}") long doorOpenTimeoutSeconds) {
        this.sessions = sessions;
        this.stateLogs = stateLogs;
        this.accounts = accounts;
        this.clock = clock;
        this.openAckTimeoutSeconds = openAckTimeoutSeconds;
        this.doorOpenTimeoutSeconds = doorOpenTimeoutSeconds;
    }

    @Transactional
    public SessionResponse startSession(Long studentAccountId, StartSessionRequest req) {
        Account student = accounts.findById(studentAccountId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        if (!student.isEnabled() || student.getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only enabled student accounts can open cabinet sessions");
        }

        String cabinetId = normalizeCabinetId(req.cabinetId());
        if (sessions.findByActiveCabinetLock(cabinetId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cabinet already has an active or pending session");
        }

        Instant now = clock.instant();
        String sessionId = UUID.randomUUID().toString();
        String grantRef = req.accessGrantRef() == null || req.accessGrantRef().isBlank()
            ? null
            : req.accessGrantRef().trim();

        ShoppingSession session = new ShoppingSession(
            sessionId,
            cabinetId,
            studentAccountId,
            grantRef,
            now,
            now.plusSeconds(openAckTimeoutSeconds)
        );

        try {
            sessions.saveAndFlush(session);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cabinet already has an active or pending session", ex);
        }

        recordTransition(
            sessionId,
            null,
            SessionStatus.OPEN_REQUESTED,
            "SESSION_STARTED",
            "STUDENT",
            String.valueOf(studentAccountId),
            "Cabinet reserved, awaiting IoT OPEN_ACK",
            now
        );
        log.info("Cabinet session started: sessionId={} cabinetId={} studentId={}",
            sessionId, cabinetId, studentAccountId);
        return SessionResponse.from(session);
    }

    @Transactional
    public SessionResponse handleIoTEvent(String sessionId, IoTEventRequest req, String actorRef) {
        ShoppingSession session = findSession(sessionId);
        if (session.getStatus().isTerminal()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Session is already in terminal state: " + session.getStatus());
        }

        Instant now = clock.instant();
        SessionStatus previous = session.getStatus();

        switch (req.eventType()) {
            case OPEN_ACK -> {
                if (previous != SessionStatus.OPEN_REQUESTED) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "OPEN_ACK is only valid in OPEN_REQUESTED state");
                }
                session.markDoorOpen(now, now.plusSeconds(doorOpenTimeoutSeconds));
                sessions.save(session);
                recordTransition(sessionId, previous, SessionStatus.DOOR_OPEN, "IOT_OPEN_ACK", "IOT_DEVICE", actorRef,
                    req.reason(), now);
            }
            case OPEN_FAILED -> {
                if (previous != SessionStatus.OPEN_REQUESTED) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "OPEN_FAILED is only valid in OPEN_REQUESTED state");
                }
                String reason = defaultReason(req.reason(), "OPEN_FAILED");
                session.markInterrupted(now, reason, true);
                sessions.save(session);
                recordTransition(sessionId, previous, SessionStatus.INTERRUPTED, "IOT_OPEN_FAILED", "IOT_DEVICE", actorRef,
                    reason, now);
            }
            case DOOR_CLOSED -> {
                if (previous != SessionStatus.DOOR_OPEN && previous != SessionStatus.INTERRUPTED) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "DOOR_CLOSED is only valid when door was open or interrupted");
                }
                if (!session.isOpenAckReceived()) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot confirm DOOR_CLOSED before OPEN_ACK; use RECONNECTED for recovery");
                }
                session.markDoorClosed(now);
                recordTransition(sessionId, previous, SessionStatus.DOOR_CLOSED, "IOT_DOOR_CLOSED", "IOT_DEVICE", actorRef,
                    req.reason(), now);

                // Transition to RECONCILING once door close is confirmed and IoT is connected
                session.markReconciling(now);
                sessions.save(session);
                recordTransition(sessionId, SessionStatus.DOOR_CLOSED, SessionStatus.RECONCILING, "RECONCILIATION_STARTED",
                    "SYSTEM", actorRef, "Door closed confirmed; ready for EP05 reconciliation", now);
            }
            case DISCONNECTED -> {
                String reason = defaultReason(
                    req.reason(),
                    previous == SessionStatus.OPEN_REQUESTED ? "IOT_DISCONNECTED_BEFORE_ACK" : "IOT_DISCONNECTED"
                );
                session.markInterrupted(now, reason, false);
                sessions.save(session);
                recordTransition(sessionId, previous, SessionStatus.INTERRUPTED, "IOT_DISCONNECTED", "IOT_DEVICE", actorRef,
                    reason, now);
            }
            case RECONNECTED -> {
                if (previous != SessionStatus.INTERRUPTED) {
                    session.recordHeartbeat(now);
                    sessions.save(session);
                    return SessionResponse.from(session);
                }
                boolean doorClosed = Boolean.TRUE.equals(req.doorClosed());
                session.recordHeartbeat(now);
                if (!session.isOpenAckReceived() && doorClosed) {
                    // Door was never opened and is confirmed closed -> safe auto-cancel & release cabinet
                    String reason = defaultReason(req.reason(), "RECOVERED_NEVER_OPENED");
                    session.markCancelled(now, reason);
                    sessions.save(session);
                    recordTransition(sessionId, previous, SessionStatus.CANCELLED, "IOT_RECONNECTED_AUTO_CANCEL",
                        "IOT_DEVICE", actorRef, reason, now);
                } else if (session.isOpenAckReceived() && doorClosed) {
                    // Door was opened earlier and is now confirmed closed -> move to RECONCILING
                    session.markDoorClosed(now);
                    recordTransition(sessionId, previous, SessionStatus.DOOR_CLOSED, "IOT_RECONNECTED_DOOR_CLOSED",
                        "IOT_DEVICE", actorRef, req.reason(), now);
                    session.markReconciling(now);
                    sessions.save(session);
                    recordTransition(sessionId, SessionStatus.DOOR_CLOSED, SessionStatus.RECONCILING,
                        "RECONCILIATION_STARTED", "SYSTEM", actorRef, "Recovered after reconnect; ready for EP05", now);
                } else {
                    // Reconnected but door still open or state uncertain -> escalate to EXCEPTION_PENDING
                    String reason = defaultReason(req.reason(), "RECONNECTED_REQUIRES_INSPECTION");
                    session.markExceptionPending(reason);
                    sessions.save(session);
                    recordTransition(sessionId, previous, SessionStatus.EXCEPTION_PENDING, "IOT_RECONNECTED_ESCALATED",
                        "SYSTEM", actorRef, reason, now);
                }
            }
            case HEARTBEAT -> {
                session.recordHeartbeat(now);
                sessions.save(session);
            }
        }

        return SessionResponse.from(session);
    }

    @Transactional
    public List<SessionResponse> sweepTimeouts(String actorRef) {
        Instant now = clock.instant();
        List<SessionResponse> affected = new ArrayList<>();

        for (ShoppingSession s : sessions.findByStatusAndExpiresAtLessThanEqual(SessionStatus.OPEN_REQUESTED, now)) {
            s.markInterrupted(now, "OPEN_ACK_TIMEOUT", false);
            sessions.save(s);
            recordTransition(s.getId(), SessionStatus.OPEN_REQUESTED, SessionStatus.INTERRUPTED, "OPEN_ACK_TIMEOUT",
                "SYSTEM", actorRef, "No OPEN_ACK received within timeout; door not assumed open", now);
            affected.add(SessionResponse.from(s));
        }

        for (ShoppingSession s : sessions.findByStatusAndExpiresAtLessThanEqual(SessionStatus.DOOR_OPEN, now)) {
            s.markInterrupted(now, "DOOR_OPEN_TIMEOUT", s.isIotConnected());
            sessions.save(s);
            recordTransition(s.getId(), SessionStatus.DOOR_OPEN, SessionStatus.INTERRUPTED, "DOOR_OPEN_TIMEOUT",
                "SYSTEM", actorRef, "Door remained open past allowed timeout", now);
            affected.add(SessionResponse.from(s));
        }

        return affected;
    }

    @Transactional
    public SessionResponse recoverSession(String sessionId, RecoveryRequest req, String actorRole, String actorRef) {
        ShoppingSession session = findSession(sessionId);
        if (session.getStatus().isTerminal()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Session is already terminal: " + session.getStatus());
        }

        Instant now = clock.instant();
        SessionStatus previous = session.getStatus();
        String note = defaultReason(req.note(), req.action().name());

        switch (req.action()) {
            case ESCALATE_EXCEPTION -> {
                session.markExceptionPending(note);
                sessions.save(session);
                recordTransition(sessionId, previous, SessionStatus.EXCEPTION_PENDING, "ESCALATED_EXCEPTION",
                    actorRole, actorRef, note, now);
            }
            case RESOLVE_TO_RECONCILING -> {
                if (previous != SessionStatus.INTERRUPTED && previous != SessionStatus.EXCEPTION_PENDING) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Only INTERRUPTED or EXCEPTION_PENDING can resolve to RECONCILING");
                }
                session.markReconciling(now);
                sessions.save(session);
                recordTransition(sessionId, previous, SessionStatus.RECONCILING, "OPERATOR_RESOLVED_TO_RECONCILING",
                    actorRole, actorRef, note, now);
            }
            case RESOLVE_CANCEL -> {
                if (previous != SessionStatus.INTERRUPTED && previous != SessionStatus.EXCEPTION_PENDING
                        && previous != SessionStatus.OPEN_REQUESTED) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot cancel session in state: " + previous);
                }
                session.markCancelled(now, note);
                sessions.save(session);
                recordTransition(sessionId, previous, SessionStatus.CANCELLED, "OPERATOR_RESOLVED_CANCEL",
                    actorRole, actorRef, note, now);
            }
            case RESOLVE_COMPLETE -> {
                if (previous != SessionStatus.EXCEPTION_PENDING && previous != SessionStatus.RECONCILING) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Only EXCEPTION_PENDING or RECONCILING can be resolved to COMPLETED");
                }
                session.markCompleted(now);
                sessions.save(session);
                recordTransition(sessionId, previous, SessionStatus.COMPLETED, "OPERATOR_RESOLVED_COMPLETE",
                    actorRole, actorRef, note, now);
            }
        }

        return SessionResponse.from(session);
    }

    @Transactional
    public SessionResponse completeSession(String sessionId, String actorRef, String note) {
        ShoppingSession session = findSession(sessionId);
        if (session.getStatus() != SessionStatus.RECONCILING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Session must be in RECONCILING state to complete");
        }
        Instant now = clock.instant();
        session.markCompleted(now);
        sessions.save(session);
        recordTransition(sessionId, SessionStatus.RECONCILING, SessionStatus.COMPLETED, "SESSION_COMPLETED",
            "EP05", actorRef, defaultReason(note, "Reconciliation and checkout completed"), now);
        return SessionResponse.from(session);
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> listMySessions(Long studentAccountId) {
        return sessions.findByStudentAccountIdOrderByRequestedAtDesc(studentAccountId).stream()
            .map(SessionResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public SessionResponse getSessionForActor(String sessionId, Long actorId, String actorRole) {
        ShoppingSession session = findSession(sessionId);
        enforceReadAccess(session, actorId, actorRole);
        return SessionResponse.from(session);
    }

    @Transactional(readOnly = true)
    public List<SessionStateLogResponse> getStateLogsForActor(String sessionId, Long actorId, String actorRole) {
        ShoppingSession session = findSession(sessionId);
        enforceReadAccess(session, actorId, actorRole);
        return stateLogs.findBySessionIdOrderByCreatedAtAscIdAsc(sessionId).stream()
            .map(SessionStateLogResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public SessionResponse getActiveCabinetSession(String cabinetId) {
        String normalized = normalizeCabinetId(cabinetId);
        return sessions.findByActiveCabinetLock(normalized)
            .map(SessionResponse::from)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No active session for cabinet"));
    }

    private void enforceReadAccess(ShoppingSession session, Long actorId, String actorRole) {
        if ("ADMIN".equals(actorRole) || "OPERATOR".equals(actorRole)) {
            return;
        }
        if (!session.getStudentAccountId().equals(actorId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed to view another student's session");
        }
    }

    private ShoppingSession findSession(String sessionId) {
        return sessions.findById(sessionId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Session not found"));
    }

    private void recordTransition(
            String sessionId,
            SessionStatus from,
            SessionStatus to,
            String eventType,
            String actorType,
            String actorRef,
            String note,
            Instant now) {
        String safeNote = note != null && note.length() > 500 ? note.substring(0, 500) : note;
        stateLogs.save(new SessionStateLog(sessionId, from, to, eventType, actorType, actorRef, safeNote, now));
    }

    private String normalizeCabinetId(String cabinetId) {
        return cabinetId.trim().toUpperCase(Locale.ROOT);
    }

    private String defaultReason(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
