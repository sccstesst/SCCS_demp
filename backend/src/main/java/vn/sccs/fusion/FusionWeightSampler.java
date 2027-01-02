package vn.sccs.fusion;

import vn.sccs.cabinetdemo.MqttCabinetService;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration
@Profile("dev")
@EnableScheduling
public class FusionWeightSampler {
    private final MqttCabinetService mqtt;
    private final FusionService fusion;
    public FusionWeightSampler(MqttCabinetService mqtt, FusionService fusion) { this.mqtt=mqtt; this.fusion=fusion; }

    @Scheduled(fixedDelay=750)
    public void sample() {
        var m=mqtt.monitor();
        if (m != null && m.state() != null && m.state().scaleOnline() && m.state().calibrated())
            fusion.sample(m.cabinetId(),m.lastWeightReceivedAt(),m.state().grams());
    }
}
