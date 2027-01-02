package vn.sccs.cabinet.control;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import vn.sccs.cabinet.service.CabinetAccessService;

@RestController
@RequestMapping("/api/cabinets/{cabinetId}/access-session")
public class CabinetAccessController {
    private final CabinetAccessService service;
    public CabinetAccessController(CabinetAccessService service) { this.service = service; }
    public record EndRequest(boolean doorClosed) {}

    @GetMapping("/current")
    public CabinetAccessService.SessionView current(@PathVariable Long cabinetId, @AuthenticationPrincipal Jwt jwt) {
        return service.current(cabinetId, accountId(jwt));
    }
    @PostMapping
    public ResponseEntity<CabinetAccessService.SessionView> reserve(@PathVariable Long cabinetId,
            @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.reserve(cabinetId, accountId(jwt)));
    }
    @PostMapping("/{sessionId}/open")
    public CabinetAccessService.SessionView open(@PathVariable Long cabinetId, @PathVariable String sessionId,
            @AuthenticationPrincipal Jwt jwt) {
        return service.open(cabinetId, sessionId, accountId(jwt));
    }
    @PostMapping("/{sessionId}/end")
    public ResponseEntity<Void> end(@PathVariable Long cabinetId, @PathVariable String sessionId,
            @RequestBody EndRequest request, @AuthenticationPrincipal Jwt jwt) {
        service.end(cabinetId, sessionId, accountId(jwt), request.doorClosed());
        return ResponseEntity.noContent().build();
    }
    private static Long accountId(Jwt jwt) { return Long.valueOf(jwt.getSubject()); }
}
