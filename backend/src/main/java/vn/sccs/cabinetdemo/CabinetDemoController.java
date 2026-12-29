package vn.sccs.cabinetdemo;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("dev")
@RequestMapping("/api/admin/cabinet-demo")
public class CabinetDemoController {
    private final CabinetDemoService service;
    public CabinetDemoController(CabinetDemoService service) { this.service = service; }
    public record PortRequest(String port) {}
    public record NetworkRequest(String address) {}
    public record WeightRequest(double grams) {}
    public record CommandRequest(String action, Double grams) {}

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode())
            .body(Map.of("message", error.getReason() == null ? "Yêu cầu thất bại." : error.getReason()));
    }

    @GetMapping public CabinetDemoService.Snapshot snapshot() { return service.snapshot(); }
    @GetMapping("/ports") public List<CabinetDemoService.PortInfo> ports() { return service.ports(); }
    @PostMapping("/connect") public CabinetDemoService.Snapshot connect(@RequestBody PortRequest r) {
        return service.connect(r.port());
    }
    @PostMapping("/network") public CabinetDemoService.Snapshot network(@RequestBody NetworkRequest r) {
        return service.connectNetwork(r.address());
    }
    @PostMapping("/simulator") public CabinetDemoService.Snapshot simulator() { return service.simulator(); }
    @PostMapping("/weight") public CabinetDemoService.Snapshot weight(@RequestBody WeightRequest r) {
        return service.simulateWeight(r.grams());
    }
    @PostMapping("/command") public CabinetDemoService.Snapshot command(@RequestBody CommandRequest r) {
        if (r.action() == null || !List.of("OPEN", "TARE", "CAL").contains(r.action()))
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "Lệnh không hợp lệ.");
        return service.command(r.action(), r.grams());
    }
}
