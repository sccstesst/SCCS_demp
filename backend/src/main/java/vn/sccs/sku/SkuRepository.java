package vn.sccs.sku;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkuRepository extends JpaRepository<Sku, Long> {
    boolean existsBySkuCode(String skuCode);
    boolean existsByAiClassLabel(String aiClassLabel);
    boolean existsByAiClassLabelAndIdNot(String aiClassLabel, Long id);
    boolean existsByAiClassId(Integer aiClassId);
    boolean existsByAiClassIdAndIdNot(Integer aiClassId, Long id);
    List<Sku> findByStatus(SkuStatus status);
}
