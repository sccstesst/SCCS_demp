package vn.sccs.cabinet;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import vn.sccs.cabinet.entity.Cabinet;
import vn.sccs.cabinet.entity.Location;
import vn.sccs.cabinet.repo.CabinetRepository;
import vn.sccs.cabinet.repo.LocationRepository;

@Configuration
@Profile("dev")
public class DevCabinetData {
    @Bean CommandLineRunner seedDemoCabinet(CabinetRepository cabinets, LocationRepository locations) {
        return args -> {
            if (cabinets.existsByCode("CABINET-001")) return;
            Location location = locations.findAllByOrderByCodeAsc().stream()
                    .filter(candidate -> candidate.getCode().equals("DEMO-01"))
                    .findFirst()
                    .orElseGet(() -> locations.save(new Location("DEMO-01", "Phòng demo SCCS", "FPT University", "1", "Lab 01")));
            cabinets.save(new Cabinet("CABINET-001", "Tủ demo SCCS", "sccs-demo-cabinet-001-fixed-qr", location));
        };
    }
}
