package vn.sccs.auth.control;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import vn.sccs.audit.service.AuditService;

@RestController
@RequestMapping("/api/operations")
@PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
public class OperationsAccessController {
    private final AuditService auditService;

    public OperationsAccessController(AuditService auditService) {
        this.auditService = auditService;
    }

    public record OperationActionRequest(
        @NotBlank @Size(max = 64) String referenceId,
        @NotBlank @Size(max = 300) String reason
    ) {}

    @GetMapping("/permissions")
    public Map<String, Object> permissions(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
            "accountId", jwt.getSubject(),
            "role", jwt.getClaimAsString("role"),
            "canHandleExceptions", true,
            "canAdjustInventory", true
        );
    }

    @PostMapping("/exceptions/handle")
    public Map<String, Object> handleException(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OperationActionRequest req) {
        auditService.record(
            Long.valueOf(jwt.getSubject()),
            "OPERATOR_HANDLE_EXCEPTION",
            "EXCEPTION",
            req.referenceId().trim(),
            "SUCCESS",
            req.reason()
        );
        return Map.of("status", "RECORDED", "referenceId", req.referenceId().trim());
    }

    @PostMapping("/inventory/adjust")
    public Map<String, Object> adjustInventory(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OperationActionRequest req) {
        auditService.record(
            Long.valueOf(jwt.getSubject()),
            "OPERATOR_ADJUST_INVENTORY",
            "INVENTORY",
            req.referenceId().trim(),
            "SUCCESS",
            req.reason()
        );
        return Map.of("status", "RECORDED", "referenceId", req.referenceId().trim());
    }
}
