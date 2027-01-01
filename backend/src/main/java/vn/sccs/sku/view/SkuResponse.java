package vn.sccs.sku.view;

import java.math.BigDecimal;
import vn.sccs.sku.Sku;

public record SkuResponse(
    Long id,
    String skuCode,
    String name,
    BigDecimal price,
    BigDecimal referenceWeightGram,
    BigDecimal weightToleranceGram,
    Integer aiClassId,
    String aiClassLabel,
    String aiModelVersion,
    double minConfidence,
    String status,
    String description,
    String imageUrl
) {
    public static SkuResponse from(Sku sku) {
        return new SkuResponse(
            sku.getId(),
            sku.getSkuCode(),
            sku.getName(),
            sku.getPrice(),
            sku.getReferenceWeightGram(),
            sku.getWeightToleranceGram(),
            sku.getAiClassId(),
            sku.getAiClassLabel(),
            sku.getAiModelVersion(),
            sku.getMinConfidence(),
            sku.getStatus().name(),
            sku.getDescription(),
            sku.getImageUrl()
        );
    }
}
