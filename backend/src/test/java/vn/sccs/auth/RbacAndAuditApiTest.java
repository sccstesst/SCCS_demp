package vn.sccs.auth;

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
import vn.sccs.audit.repo.AuditLogRepository;
import vn.sccs.auth.repo.RevokedTokenRepository;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.identity.Role;
import vn.sccs.otp.repo.OtpChallengeRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RbacAndAuditApiTest {
    @Autowired MockMvc mvc;
    @Autowired AccountRepository accounts;
    @Autowired RevokedTokenRepository revoked;
    @Autowired OtpChallengeRepository otpChallenges;
    @Autowired AuditLogRepository auditLogs;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;

    private Account student;
    private Account operator;
    private Account admin;

    @BeforeEach
    void setup() {
        auditLogs.deleteAll();
        otpChallenges.deleteAll();
        revoked.deleteAll();
        accounts.deleteAll();

        student = accounts.save(new Account("student@sccs.test", passwords.encode("Password123!"), Role.STUDENT, true, "SE180201", "Student", "0901234567"));
        operator = accounts.save(new Account("operator@sccs.test", passwords.encode("Password123!"), Role.OPERATOR, true));
        admin = accounts.save(new Account("admin@sccs.test", passwords.encode("Password123!"), Role.ADMIN, true));
    }

    private String loginToken(String email) throws Exception {
        String body = json.writeValueAsString(Map.of("email", email, "password", "Password123!"));
        String res = mvc.perform(post("/api/auth/login").contentType("application/json").content(body))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("accessToken").asText();
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mvc.perform(get("/api/students/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/students/me/auto-payment")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/otp/request").contentType("application/json")
                .content(json.writeValueAsString(Map.of("purpose", "MANUAL_PAYMENT"))))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/operations/permissions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/audit-logs")).andExpect(status().isUnauthorized());
    }

    @Test
    void studentIsForbiddenFromOperationsAndAdminEndpoints() throws Exception {
        String studentToken = loginToken("student@sccs.test");

        mvc.perform(get("/api/operations/permissions").header("Authorization", "Bearer " + studentToken))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/operations/exceptions/handle")
                .header("Authorization", "Bearer " + studentToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("referenceId", "EX-1", "reason", "Attempt"))))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/operations/inventory/adjust")
                .header("Authorization", "Bearer " + studentToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("referenceId", "INV-1", "reason", "Attempt"))))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + studentToken))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + studentToken))
            .andExpect(status().isForbidden());
    }

    @Test
    void operatorCanHandleExceptionsAndAdjustInventoryButCannotAccessAdminOrStudentOtp() throws Exception {
        String operatorToken = loginToken("operator@sccs.test");

        mvc.perform(get("/api/operations/permissions").header("Authorization", "Bearer " + operatorToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("OPERATOR"))
            .andExpect(jsonPath("$.canHandleExceptions").value(true))
            .andExpect(jsonPath("$.canAdjustInventory").value(true));

        mvc.perform(post("/api/operations/exceptions/handle")
                .header("Authorization", "Bearer " + operatorToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("referenceId", "EX-101", "reason", "Resolved weight mismatch"))))
            .andExpect(status().isOk());

        mvc.perform(post("/api/operations/inventory/adjust")
                .header("Authorization", "Bearer " + operatorToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("referenceId", "SKU-PEPSI", "reason", "Restocked 10 units"))))
            .andExpect(status().isOk());

        // Forbidden from admin endpoints and student-only OTP/Auto-Payment
        mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + operatorToken))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + operatorToken))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/students/me/auto-payment").header("Authorization", "Bearer " + operatorToken))
            .andExpect(status().isForbidden());
        mvc.perform(post("/api/otp/request")
                .header("Authorization", "Bearer " + operatorToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("purpose", "MANUAL_PAYMENT"))))
            .andExpect(status().isForbidden());

        assertEquals(1, auditLogs.findTop100ByActionOrderByCreatedAtDescIdDesc("OPERATOR_HANDLE_EXCEPTION").size());
        assertEquals(1, auditLogs.findTop100ByActionOrderByCreatedAtDescIdDesc("OPERATOR_ADJUST_INVENTORY").size());
    }

    @Test
    void adminManagesAccountsAndViewsAuditLogs() throws Exception {
        String adminToken = loginToken("admin@sccs.test");

        mvc.perform(get("/api/admin/accounts").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3));

        // Update student role to OPERATOR
        mvc.perform(patch("/api/admin/accounts/" + student.getId() + "/role")
                .header("Authorization", "Bearer " + adminToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("role", "OPERATOR"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.role").value("OPERATOR"));

        // Disable operator account
        mvc.perform(patch("/api/admin/accounts/" + operator.getId() + "/status")
                .header("Authorization", "Bearer " + adminToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("enabled", false))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enabled").value(false));

        // Admin cannot demote or disable own account
        mvc.perform(patch("/api/admin/accounts/" + admin.getId() + "/role")
                .header("Authorization", "Bearer " + adminToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("role", "STUDENT"))))
            .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/admin/accounts/" + admin.getId() + "/status")
                .header("Authorization", "Bearer " + adminToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("enabled", false))))
            .andExpect(status().isBadRequest());

        // Admin can view audit logs containing both actions
        mvc.perform(get("/api/admin/audit-logs").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));

        mvc.perform(get("/api/admin/audit-logs?action=ADMIN_UPDATE_ROLE").header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].actorEmail").value("admin@sccs.test"))
            .andExpect(jsonPath("$[0].resourceId").value(String.valueOf(student.getId())));
    }
}
