package vn.sccs.cabinet.repo;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.sccs.cabinet.entity.Cabinet;

public interface CabinetRepository extends JpaRepository<Cabinet, Long> {
    Optional<Cabinet> findByQrToken(String qrToken);
    boolean existsByCode(String code);
    List<Cabinet> findAllByOrderByCodeAsc();
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cabinet c where c.id = :id")
    Optional<Cabinet> findByIdForUpdate(@Param("id") Long id);
}
