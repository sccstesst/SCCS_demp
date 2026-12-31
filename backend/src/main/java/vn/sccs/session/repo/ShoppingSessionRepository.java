package vn.sccs.session.repo;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.sccs.session.entity.SessionStatus;
import vn.sccs.session.entity.ShoppingSession;

public interface ShoppingSessionRepository extends JpaRepository<ShoppingSession, String> {
    Optional<ShoppingSession> findByActiveCabinetLock(String cabinetId);
    List<ShoppingSession> findByStudentAccountIdOrderByRequestedAtDesc(Long studentAccountId);
    List<ShoppingSession> findByStatusAndExpiresAtLessThanEqual(SessionStatus status, Instant now);
}
