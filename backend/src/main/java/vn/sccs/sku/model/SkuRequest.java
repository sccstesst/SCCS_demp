package vn.sccs.sku.model;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record SkuRequest(
    @NotBlank @Size(max = 32) String skuCode,
    @NotBlank @Size(max = 120) String name,
    @NotNull @DecimalMin("0.00") BigDecimal price,
    @NotNull @DecimalMin("0.01") BigDecimal referenceWeightGram,
    @DecimalMin("0.00") BigDecimal weightToleranceGram,
    @Min(0) Integer aiClassId,
    @NotBlank @Size(max = 64) String aiClassLabel,
    @Size(max = 32) String aiModelVersion,
    @DecimalMin("0.0") @DecimalMax("1.0") Double minConfidence,
    @Size(max = 500) String description,
    @Size(max = 500) String imageUrl
) {}
