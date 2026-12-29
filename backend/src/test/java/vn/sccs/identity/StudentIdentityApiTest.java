package vn.sccs.identity;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import vn.sccs.auth.repo.RevokedTokenRepository;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StudentIdentityApiTest {
    @Autowired MockMvc mvc;
    @Autowired AccountRepository accounts;
    @Autowired RevokedTokenRepository revoked;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;

    @BeforeEach
    void seed() {
        revoked.deleteAll();
        accounts.deleteAll();
        accounts.save(new Account("admin@sccs.test", passwords.encode("Password123!"), Role.ADMIN, true));
    }

    String loginToken(String email, String password) throws Exception {
        String body = json.writeValueAsString(Map.of("email", email, "password", password));
        String res = mvc.perform(post("/api/auth/login").contentType("application/json").content(body))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("accessToken").asText();
    }

    @Test
    void registerRejectsDuplicateEmailAndStudentCode() throws Exception {
        String req = json.writeValueAsString(Map.of(
            "studentCode", "SE180001",
            "fullName", "Nguyen Van A",
            "email", "sv1@example.com",
            "phone", "0901234567",
            "password", "Password123!"
        ));
        mvc.perform(post("/api/auth/register").contentType("application/json").content(req))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.studentCode").value("SE180001"))
            .andExpect(jsonPath("$.role").value("STUDENT"));

        mvc.perform(post("/api/auth/register").contentType("application/json").content(req))
            .andExpect(status().isConflict());

        String dupCode = json.writeValueAsString(Map.of(
            "studentCode", "SE180001",
            "fullName", "Nguyen Van B",
            "email", "sv2@example.com",
            "phone", "0909999999",
            "password", "Password123!"
        ));
        mvc.perform(post("/api/auth/register").contentType("application/json").content(dupCode))
            .andExpect(status().isConflict());
    }

    @Test
    void adminCreatesStudentAndStudentIsForbidden() throws Exception {
        String adminToken = loginToken("admin@sccs.test", "Password123!");
        String req = json.writeValueAsString(Map.of(
            "studentCode", "SE180002",
            "fullName", "Tran Thi B",
            "email", "sv2@example.com",
            "phone", "0912345678",
            "password", "Password123!"
        ));
        mvc.perform(post("/api/admin/students")
                .header("Authorization", "Bearer " + adminToken)
                .contentType("application/json").content(req))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value("sv2@example.com"));

        mvc.perform(get("/api/admin/students").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].studentCode").value("SE180002"));

        String studentToken = loginToken("sv2@example.com", "Password123!");
        mvc.perform(get("/api/admin/students").header("Authorization", "Bearer " + studentToken))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/students")
                .header("Authorization", "Bearer " + studentToken)
                .contentType("application/json").content(req))
            .andExpect(status().isForbidden());
    }

    @Test
    void studentUpdatesProfileAndChangesPassword() throws Exception {
        String reg = json.writeValueAsString(Map.of(
            "studentCode", "SE180003",
            "fullName", "Le Van C",
            "email", "sv3@example.com",
            "phone", "0987654321",
            "password", "OldPass123!"
        ));
        mvc.perform(post("/api/auth/register").contentType("application/json").content(reg))
            .andExpect(status().isCreated());

        String token = loginToken("sv3@example.com", "OldPass123!");
        String update = json.writeValueAsString(Map.of(
            "studentCode", "SE180003",
            "fullName", "Le Van C Updated",
            "phone", "0987000111"
        ));
        mvc.perform(put("/api/students/me")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json").content(update))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.fullName").value("Le Van C Updated"))
            .andExpect(jsonPath("$.phone").value("0987000111"));

        String changePwd = json.writeValueAsString(Map.of(
            "currentPassword", "OldPass123!",
            "newPassword", "NewPass456!"
        ));
        mvc.perform(put("/api/students/me/password")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json").content(changePwd))
            .andExpect(status().isNoContent());

        mvc.perform(post("/api/auth/login").contentType("application/json")
                .content(json.writeValueAsString(Map.of("email", "sv3@example.com", "password", "OldPass123!"))))
            .andExpect(status().isUnauthorized());
        loginToken("sv3@example.com", "NewPass456!");
    }
}
