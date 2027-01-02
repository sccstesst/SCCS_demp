package vn.sccs.cabinet.control;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import vn.sccs.cabinet.service.CabinetService;

@RestController
@RequestMapping("/api/admin")
public class AdminCabinetController {
    private final CabinetService service;
    public AdminCabinetController(CabinetService service) { this.service = service; }

    @GetMapping("/locations")
    public List<CabinetService.LocationView> locations() { return service.locations(); }
    @PostMapping("/locations")
    public CabinetService.LocationView createLocation(@RequestBody CabinetService.LocationRequest request) {
        return service.createLocation(request);
    }
    @PutMapping("/locations/{locationId}")
    public CabinetService.LocationView updateLocation(@PathVariable Long locationId,
            @RequestBody CabinetService.LocationRequest request) {
        return service.updateLocation(locationId, request);
    }
    @GetMapping("/cabinets")
    public List<CabinetService.CabinetView> cabinets() { return service.listCabinets(); }
    @PostMapping("/cabinets")
    public ResponseEntity<CabinetService.CabinetView> createCabinet(@RequestBody CabinetService.CabinetRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCabinet(request));
    }
    @PutMapping("/cabinets/{cabinetId}")
    public CabinetService.CabinetView updateCabinet(@PathVariable Long cabinetId,
            @RequestBody CabinetService.CabinetUpdateRequest request) {
        return service.updateCabinet(cabinetId, request);
    }
    @GetMapping(value = "/cabinets/{cabinetId}/qr.svg", produces = "image/svg+xml")
    public ResponseEntity<byte[]> qr(@PathVariable Long cabinetId) {
        byte[] body = service.qrSvg(cabinetId).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok().contentType(MediaType.valueOf("image/svg+xml"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cabinet-" + cabinetId + ".svg\"")
                .body(body);
    }
}
