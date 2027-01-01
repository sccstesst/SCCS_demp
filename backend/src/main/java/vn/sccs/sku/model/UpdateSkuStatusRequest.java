package vn.sccs.sku.model;

import jakarta.validation.constraints.NotNull;
import vn.sccs.sku.SkuStatus;

public record UpdateSkuStatusRequest(
    @NotNull SkuStatus status
) {}
