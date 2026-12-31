package vn.sccs.audit.repo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.sccs.audit.entity.AuditLog;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findTop100ByOrderByCreatedAtDescIdDesc();
    List<AuditLog> findTop100ByActionOrderByCreatedAtDescIdDesc(String action);
}
