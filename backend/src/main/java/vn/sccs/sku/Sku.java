package vn.sccs.sku;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "skus")
public class Sku {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sku_code", nullable = false, unique = true, length = 32)
    private String skuCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "reference_weight_gram", nullable = false, precision = 8, scale = 2)
    private BigDecimal referenceWeightGram;

    @Column(name = "weight_tolerance_gram", nullable = false, precision = 8, scale = 2)
    private BigDecimal weightToleranceGram;

    @Column(name = "ai_class_id", unique = true)
    private Integer aiClassId;

    @Column(name = "ai_class_label", nullable = false, unique = true, length = 64)
    private String aiClassLabel;

    @Column(name = "ai_model_version", length = 32)
    private String aiModelVersion;

    @Column(name = "min_confidence", nullable = false)
    private double minConfidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SkuStatus status;

    @Column(length = 500)
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    protected Sku() {}

    public Sku(String skuCode, String name, BigDecimal price, BigDecimal referenceWeightGram,
               BigDecimal weightToleranceGram, Integer aiClassId, String aiClassLabel,
               String aiModelVersion, double minConfidence, SkuStatus status,
               String description, String imageUrl) {
        this.skuCode = skuCode;
        this.name = name;
        this.price = price;
        this.referenceWeightGram = referenceWeightGram;
        this.weightToleranceGram = weightToleranceGram;
        this.aiClassId = aiClassId;
        this.aiClassLabel = aiClassLabel;
        this.aiModelVersion = aiModelVersion;
        this.minConfidence = minConfidence;
        this.status = status;
        this.description = description;
        this.imageUrl = imageUrl;
    }

    public Long getId() { return id; }
    public String getSkuCode() { return skuCode; }
    public String getName() { return name; }
    public BigDecimal getPrice() { return price; }
    public BigDecimal getReferenceWeightGram() { return referenceWeightGram; }
    public BigDecimal getWeightToleranceGram() { return weightToleranceGram; }
    public Integer getAiClassId() { return aiClassId; }
    public String getAiClassLabel() { return aiClassLabel; }
    public String getAiModelVersion() { return aiModelVersion; }
    public double getMinConfidence() { return minConfidence; }
    public SkuStatus getStatus() { return status; }
    public String getDescription() { return description; }
    public String getImageUrl() { return imageUrl; }

    public void update(String name, BigDecimal price, BigDecimal referenceWeightGram,
                       BigDecimal weightToleranceGram, Integer aiClassId, String aiClassLabel,
                       String aiModelVersion, double minConfidence,
                       String description, String imageUrl) {
        this.name = name;
        this.price = price;
        this.referenceWeightGram = referenceWeightGram;
        this.weightToleranceGram = weightToleranceGram;
        this.aiClassId = aiClassId;
        this.aiClassLabel = aiClassLabel;
        this.aiModelVersion = aiModelVersion;
        this.minConfidence = minConfidence;
        this.description = description;
        this.imageUrl = imageUrl;
    }

    public void setStatus(SkuStatus status) {
        this.status = status;
    }
}
