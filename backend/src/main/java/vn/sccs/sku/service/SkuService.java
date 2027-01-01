package vn.sccs.sku.service;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.sku.Sku;
import vn.sccs.sku.SkuRepository;
import vn.sccs.sku.SkuStatus;
import vn.sccs.sku.model.SkuRequest;
import vn.sccs.sku.view.SkuResponse;

@Service
public class SkuService {
    private final SkuRepository skus;

    public SkuService(SkuRepository skus) {
        this.skus = skus;
    }

    @Transactional(readOnly = true)
    public List<SkuResponse> listActive() {
        return skus.findByStatus(SkuStatus.ACTIVE).stream().map(SkuResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<SkuResponse> listAll() {
        return skus.findAll().stream().map(SkuResponse::from).toList();
    }

    @Transactional
    public SkuResponse create(SkuRequest req) {
        String skuCode = req.skuCode().trim().toUpperCase();
        String aiLabel = req.aiClassLabel().trim().toUpperCase();
        if (skus.existsBySkuCode(skuCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "SKU code already exists");
        }
        if (skus.existsByAiClassLabel(aiLabel)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "AI class label already exists");
        }
        if (req.aiClassId() != null && skus.existsByAiClassId(req.aiClassId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "AI class ID already assigned");
        }
        Sku sku = new Sku(
            skuCode,
            req.name().trim(),
            req.price(),
            req.referenceWeightGram(),
            req.weightToleranceGram() != null ? req.weightToleranceGram() : new BigDecimal("15.00"),
            req.aiClassId(),
            aiLabel,
            req.aiModelVersion() != null ? req.aiModelVersion().trim() : null,
            req.minConfidence() != null ? req.minConfidence() : 0.55,
            SkuStatus.DRAFT,
            req.description(),
            req.imageUrl()
        );
        return SkuResponse.from(skus.save(sku));
    }

    @Transactional
    public SkuResponse update(Long id, SkuRequest req) {
        Sku sku = findById(id);
        String aiLabel = req.aiClassLabel().trim().toUpperCase();
        if (skus.existsByAiClassLabelAndIdNot(aiLabel, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "AI class label already exists");
        }
        if (req.aiClassId() != null && skus.existsByAiClassIdAndIdNot(req.aiClassId(), id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "AI class ID already assigned");
        }
        sku.update(
            req.name().trim(),
            req.price(),
            req.referenceWeightGram(),
            req.weightToleranceGram() != null ? req.weightToleranceGram() : sku.getWeightToleranceGram(),
            req.aiClassId(),
            aiLabel,
            req.aiModelVersion() != null ? req.aiModelVersion().trim() : sku.getAiModelVersion(),
            req.minConfidence() != null ? req.minConfidence() : sku.getMinConfidence(),
            req.description(),
            req.imageUrl()
        );
        return SkuResponse.from(skus.save(sku));
    }

    @Transactional
    public SkuResponse updateStatus(Long id, SkuStatus newStatus) {
        Sku sku = findById(id);
        if (newStatus == SkuStatus.ACTIVE && (sku.getAiClassId() == null || sku.getAiModelVersion() == null || sku.getAiModelVersion().isBlank())) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Cannot activate SKU without aiClassId and aiModelVersion matching the deployed model"
            );
        }
        sku.setStatus(newStatus);
        return SkuResponse.from(skus.save(sku));
    }

    private Sku findById(Long id) {
        return skus.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found"));
    }
}
