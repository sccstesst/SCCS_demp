package vn.sccs.cabinetdemo;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

@RestController
@Profile("dev")
@RequestMapping("/api/admin/cabinet-mqtt")
public class MqttCabinetController {
    private final MqttCabinetService service;
    public MqttCabinetController(MqttCabinetService service) { this.service=service; }
    public record CommandRequest(String action) {}
    @GetMapping public MqttCabinetService.Snapshot snapshot() { return service.snapshot(); }
    @PostMapping("/command") public MqttCabinetService.Snapshot command(@RequestBody CommandRequest request) {
        try { return service.command(request.action()==null?"":request.action()); }
        catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,e.getMessage()); }
        catch (IllegalStateException e) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,e.getMessage()); }
    }
}
