package vn.sccs.session.repo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.sccs.session.entity.SessionStateLog;

public interface SessionStateLogRepository extends JpaRepository<SessionStateLog, Long> {
    List<SessionStateLog> findBySessionIdOrderByCreatedAtAscIdAsc(String sessionId);
}
