package vn.sccs.session.control;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import vn.sccs.session.model.CompleteSessionRequest;
import vn.sccs.session.model.IoTEventRequest;
import vn.sccs.session.model.RecoveryRequest;
import vn.sccs.session.model.StartSessionRequest;
import vn.sccs.session.service.CabinetSessionService;
import vn.sccs.session.view.SessionResponse;
import vn.sccs.session.view.SessionStateLogResponse;

@RestController
@RequestMapping("/api/sessions")
public class CabinetSessionController {
    private final CabinetSessionService sessionService;

    public CabinetSessionController(CabinetSessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('STUDENT')")
    public SessionResponse startSession(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StartSessionRequest request) {
        return sessionService.startSession(Long.valueOf(jwt.getSubject()), request);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public List<SessionResponse> mySessions(@AuthenticationPrincipal Jwt jwt) {
        return sessionService.listMySessions(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/{sessionId}")
    public SessionResponse getSession(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String sessionId) {
        return sessionService.getSessionForActor(
            sessionId,
            Long.valueOf(jwt.getSubject()),
            jwt.getClaimAsString("role")
        );
    }

    @GetMapping("/{sessionId}/logs")
    public List<SessionStateLogResponse> getSessionLogs(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String sessionId) {
        return sessionService.getStateLogsForActor(
            sessionId,
            Long.valueOf(jwt.getSubject()),
            jwt.getClaimAsString("role")
        );
    }

    @GetMapping("/cabinets/{cabinetId}/active")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public SessionResponse getActiveCabinetSession(@PathVariable String cabinetId) {
        return sessionService.getActiveCabinetSession(cabinetId);
    }

    @PostMapping("/{sessionId}/iot-events")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public SessionResponse handleIoTEvent(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String sessionId,
            @Valid @RequestBody IoTEventRequest request) {
        return sessionService.handleIoTEvent(sessionId, request, jwt.getSubject());
    }

    @PostMapping("/{sessionId}/recover")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public SessionResponse recoverSession(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String sessionId,
            @Valid @RequestBody RecoveryRequest request) {
        return sessionService.recoverSession(
            sessionId,
            request,
            jwt.getClaimAsString("role"),
            jwt.getSubject()
        );
    }

    @PostMapping("/{sessionId}/complete")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public SessionResponse completeSession(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String sessionId,
            @Valid @RequestBody(required = false) CompleteSessionRequest request) {
        String note = request == null ? null : request.note();
        return sessionService.completeSession(sessionId, jwt.getSubject(), note);
    }

    @PostMapping("/sweep-timeouts")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    public List<SessionResponse> sweepTimeouts(@AuthenticationPrincipal Jwt jwt) {
        return sessionService.sweepTimeouts(jwt.getSubject());
    }
}
