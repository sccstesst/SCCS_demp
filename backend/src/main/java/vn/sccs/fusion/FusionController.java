package vn.sccs.fusion;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/admin/ai-fusion")
public class FusionController {
    private final FusionService service;
    public FusionController(FusionService service) { this.service=service; }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record EventRequest(String eventId, Integer trackId, String cabinetId, String sessionId,
                               String sku, String action, String timestamp, Double confidence) {}

    @GetMapping("/sessions") public List<FusionService.View> list() { return service.list(); }
    @GetMapping("/sessions/{id}") public FusionService.View get(@PathVariable String id) { return service.get(id); }
    @PostMapping("/sessions") public FusionService.View start(@RequestBody FusionService.Start request) { return service.start(request); }
    @PostMapping("/sessions/{id}/close") public FusionService.View close(@PathVariable String id) { return service.close(id); }
    @PostMapping("/events") public FusionService.View event(@RequestBody EventRequest e) {
        return service.ingest(new FusionService.AiInput(e.eventId(),e.trackId(),e.cabinetId(),e.sessionId(),e.sku(),e.action(),e.timestamp(),e.confidence()));
    }
    @PostMapping("/demo") public FusionService.View demo(@RequestParam(defaultValue="match") String scenario) { return service.demo(scenario); }
}
