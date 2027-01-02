package vn.sccs.cabinetdemo;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
@RequestMapping("/api/admin/mqtt-monitor")
public class AdminMqttMonitorController {
    private final MqttCabinetService mqtt;

    public AdminMqttMonitorController(MqttCabinetService mqtt) {
        this.mqtt = mqtt;
    }

    @GetMapping
    public MqttCabinetService.MonitorSnapshot snapshot() {
        return mqtt.monitor();
    }
}
