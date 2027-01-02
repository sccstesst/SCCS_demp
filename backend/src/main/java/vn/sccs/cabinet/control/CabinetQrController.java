package vn.sccs.cabinet.control;

import org.springframework.web.bind.annotation.*;
import vn.sccs.cabinet.service.CabinetService;

@RestController
@RequestMapping("/api/cabinets/qr")
public class CabinetQrController {
    private final CabinetService service;
    public CabinetQrController(CabinetService service) { this.service = service; }
    @GetMapping("/{qrToken}")
    public CabinetService.PublicCabinetView resolve(@PathVariable String qrToken) { return service.resolveQr(qrToken); }
}
