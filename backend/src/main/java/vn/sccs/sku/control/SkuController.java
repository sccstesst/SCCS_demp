package vn.sccs.sku.control;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import vn.sccs.sku.model.SkuRequest;
import vn.sccs.sku.model.UpdateSkuStatusRequest;
import vn.sccs.sku.service.SkuService;
import vn.sccs.sku.view.SkuResponse;

@RestController
public class SkuController {
    private final SkuService skuService;

    public SkuController(SkuService skuService) {
        this.skuService = skuService;
    }

    @GetMapping("/api/skus")
    public List<SkuResponse> listActiveSkus() {
        return skuService.listActive();
    }

    @GetMapping("/api/admin/skus")
    public List<SkuResponse> listAllSkus() {
        return skuService.listAll();
    }

    @PostMapping("/api/admin/skus")
    @ResponseStatus(HttpStatus.CREATED)
    public SkuResponse createSku(@Valid @RequestBody SkuRequest req) {
        return skuService.create(req);
    }

    @PutMapping("/api/admin/skus/{id}")
    public SkuResponse updateSku(@PathVariable Long id, @Valid @RequestBody SkuRequest req) {
        return skuService.update(id, req);
    }

    @PatchMapping("/api/admin/skus/{id}/status")
    public SkuResponse updateSkuStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateSkuStatusRequest req) {
        return skuService.updateStatus(id, req.status());
    }
}
