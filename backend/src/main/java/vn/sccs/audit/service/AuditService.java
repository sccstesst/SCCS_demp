package vn.sccs.audit.service;

import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.sccs.audit.entity.AuditLog;
import vn.sccs.audit.repo.AuditLogRepository;
import vn.sccs.audit.view.AuditLogResponse;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;

@Service
public class AuditService {
    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogs;
    private final AccountRepository accounts;
    private final Clock clock;

    public AuditService(AuditLogRepository auditLogs, AccountRepository accounts, Clock clock) {
        this.auditLogs = auditLogs;
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional
    public void record(
            Long actorAccountId,
            String action,
            String resourceType,
            String resourceId,
            String outcome,
            String details) {
        Account actor = actorAccountId == null ? null : accounts.findById(actorAccountId).orElse(null);
        String email = actor != null ? actor.getEmail() : "unknown";
        String role = actor != null ? actor.getRole().name() : "UNKNOWN";
        String safeDetails = sanitize(details);

        AuditLog entry = new AuditLog(
            actorAccountId,
            email,
            role,
            action,
            resourceType,
            resourceId,
            outcome,
            safeDetails,
            clock.instant()
        );
        auditLogs.save(entry);
        log.info("Audit recorded: action={} actorId={} role={} resource={}:{} outcome={}",
            action, actorAccountId, role, resourceType, resourceId, outcome);
    }

    @Transactional(readOnly = true)
    public List<AuditLogResponse> listRecent(String action) {
        List<AuditLog> entries = (action == null || action.isBlank())
            ? auditLogs.findTop100ByOrderByCreatedAtDescIdDesc()
            : auditLogs.findTop100ByActionOrderByCreatedAtDescIdDesc(action.trim());
        return entries.stream().map(AuditLogResponse::from).toList();
    }

    private String sanitize(String details) {
        if (details == null) {
            return null;
        }
        String trimmed = details.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }
}
