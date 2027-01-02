package vn.sccs.cabinet.repo;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.sccs.cabinet.entity.CabinetAccessSession;

public interface CabinetAccessSessionRepository extends JpaRepository<CabinetAccessSession, Long> {
    Optional<CabinetAccessSession> findByCabinetIdAndAccountId(Long cabinetId, Long accountId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CabinetAccessSession s where s.cabinetId = :cabinetId")
    Optional<CabinetAccessSession> findByCabinetIdForUpdate(@Param("cabinetId") Long cabinetId);
}
