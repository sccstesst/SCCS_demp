package vn.sccs.cabinet.repo;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.sccs.cabinet.entity.Location;

public interface LocationRepository extends JpaRepository<Location, Long> {
    boolean existsByCode(String code);
    List<Location> findAllByOrderByCodeAsc();
}
