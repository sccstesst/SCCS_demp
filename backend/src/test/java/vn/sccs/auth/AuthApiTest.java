package vn.sccs.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import vn.sccs.identity.*;
import vn.sccs.auth.repo.RevokedTokenRepository;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiTest {
    @Autowired MockMvc mvc;
    @Autowired AccountRepository accounts;
    @Autowired RevokedTokenRepository revoked;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.security.oauth2.jwt.JwtEncoder encoder;

    @BeforeEach void seed() {
        revoked.deleteAll();
        accounts.deleteAll();
        accounts.save(new Account("student@sccs.test", passwords.encode("Password123!"), Role.STUDENT, true));
        accounts.save(new Account("disabled@sccs.test", passwords.encode("Password123!"), Role.STUDENT, false));
        accounts.save(new Account("admin@sccs.test", passwords.encode("Password123!"), Role.ADMIN, true));
        accounts.save(new Account("operator@sccs.test", passwords.encode("Password123!"), Role.OPERATOR, true));
    }
    String login(String email, String password) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("email", email, "password", password));
        return mvc.perform(post("/api/auth/login").contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.accessToken").isString())
            .andReturn().getResponse().getContentAsString();
    }
    @Test void loginMeAndLogoutRevokesToken() throws Exception {
        String token = json.readTree(login("student@sccs.test", "Password123!")).get("accessToken").asText();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STUDENT"));
        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isUnauthorized());
    }
    @Test void rejectsWrongDisabledAndInvalidTokens() throws Exception {
        for (String email : new String[]{"student@sccs.test", "missing@sccs.test", "disabled@sccs.test"}) {
            String password = email.startsWith("disabled") ? "Password123!" : "wrong";
            mvc.perform(post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsString(java.util.Map.of("email", email, "password", password))))
                .andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalid"))
            .andExpect(status().isUnauthorized());
    }
    @Test void allRolesCanLogin() throws Exception {
        for (Role role : Role.values()) {
            String email = role.name().toLowerCase(java.util.Locale.ROOT) + "@sccs.test";
            var response = json.readTree(login(email, "Password123!"));
            Assertions.assertEquals(role.name(), response.get("role").asText());
        }
    }
    @Test void rejectsExpiredToken() throws Exception {
        String id = accounts.findByEmail("student@sccs.test").orElseThrow().getId().toString();
        var now = java.time.Instant.now();
        var claims = org.springframework.security.oauth2.jwt.JwtClaimsSet.builder()
            .issuer("sccs").subject(id).issuedAt(now.minusSeconds(600))
            .expiresAt(now.minusSeconds(120)).id(java.util.UUID.randomUUID().toString())
            .claim("role", "STUDENT").build();
        var header = org.springframework.security.oauth2.jwt.JwsHeader
            .with(org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256).build();
        String token = encoder.encode(org.springframework.security.oauth2.jwt.JwtEncoderParameters
            .from(header, claims)).getTokenValue();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
            .andExpect(status().isUnauthorized());
    }
}