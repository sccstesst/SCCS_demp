package vn.sccs.fusion;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties={"spring.flyway.enabled=false","spring.jpa.hibernate.ddl-auto=create-drop"})
@Import({FusionService.class,ObjectMapper.class})
class FusionServiceTest {
    @Autowired FusionService service;
    @Test void demoScenariosArePersistedAndSeparatedFromLiveSamples() {
        var match=service.demo("match");
        assertTrue(match.demo()); assertEquals("MATCHED",match.result().status());
        assertEquals("NEEDS_REVIEW",service.demo("mismatch").result().status());
        var returned=service.demo("return");
        assertEquals("MATCHED",returned.result().status()); assertTrue(returned.result().basket().isEmpty());
        service.sample("cabinet-001",java.time.Instant.now().toString(),100.0);
        assertEquals(6,service.get(match.sessionId()).samples().size());
    }
}
