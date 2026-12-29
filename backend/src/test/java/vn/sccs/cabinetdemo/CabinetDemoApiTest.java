package vn.sccs.cabinetdemo;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class CabinetDemoApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CabinetDemoService service;
    private String token(String email) throws Exception {
        var response = mvc.perform(post("/api/auth/login").contentType("application/json")
            .content(json.writeValueAsString(java.util.Map.of("email", email, "password", "SccsDemo123!"))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("accessToken").asText();
    }
    @BeforeEach void reset() { service.simulator(); }

    @Test void simulatorWeightAndUnlock() throws Exception {
        String auth = "Bearer " + token("admin@sccs.test");
        mvc.perform(post("/api/admin/cabinet-demo/weight").header("Authorization", auth)
            .contentType("application/json").content("{\"grams\":500}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.grams").value(500))
            .andExpect(jsonPath("$.mode").value("SIMULATOR"));
        mvc.perform(post("/api/admin/cabinet-demo/command").header("Authorization", auth)
            .contentType("application/json").content("{\"action\":\"OPEN\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.pulseActive").value(true));
        mvc.perform(post("/api/admin/cabinet-demo/command").header("Authorization", auth)
            .contentType("application/json").content("{\"action\":\"TARE\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.grams").value(0));
    }

    @Test void adminOnly() throws Exception {
        mvc.perform(get("/api/admin/cabinet-demo")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/cabinet-demo")
            .header("Authorization", "Bearer " + token("student@sccs.test")))
            .andExpect(status().isForbidden());
    }

    @Test void rejectsInvalidCommandsAndPorts() throws Exception {
        String auth = "Bearer " + token("admin@sccs.test");
        mvc.perform(post("/api/admin/cabinet-demo/command").header("Authorization", auth)
            .contentType("application/json").content("{\"action\":\"OTHER\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/cabinet-demo/connect").header("Authorization", auth)
            .contentType("application/json").content("{\"port\":\"NOT-A-PORT\"}"))
            .andExpect(status().isBadRequest());
    }
}
