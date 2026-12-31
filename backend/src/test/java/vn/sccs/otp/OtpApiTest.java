package vn.sccs.otp;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.sccs.audit.repo.AuditLogRepository;
import vn.sccs.auth.repo.RevokedTokenRepository;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.identity.Role;
import vn.sccs.otp.entity.OtpPurpose;
import vn.sccs.otp.repo.OtpChallengeRepository;
import vn.sccs.otp.service.OtpEmailSender;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class OtpApiTest {
    @Autowired MockMvc mvc;
    @Autowired AccountRepository accounts;
    @Autowired RevokedTokenRepository revoked;
    @Autowired OtpChallengeRepository otpChallenges;
    @Autowired AuditLogRepository auditLogs;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;

    @MockitoBean OtpEmailSender emailSender;
    @MockitoBean Clock clock;

    private final AtomicReference<Instant> currentTime = new AtomicReference<>();

    @BeforeEach
    void setup() {
        currentTime.set(Instant.parse("2026-06-01T10:00:00Z"));
        when(clock.instant()).thenAnswer(inv -> currentTime.get());
        reset(emailSender);

        auditLogs.deleteAll();
        otpChallenges.deleteAll();
        revoked.deleteAll();
        accounts.deleteAll();

        accounts.save(new Account("student1@sccs.test", passwords.encode("Password123!"), Role.STUDENT, true, "SE180101", "Student One", "0901111111"));
        accounts.save(new Account("student2@sccs.test", passwords.encode("Password123!"), Role.STUDENT, true, "SE180102", "Student Two", "0902222222"));
    }

    private String loginToken(String email) throws Exception {
        String body = json.writeValueAsString(Map.of("email", email, "password", "Password123!"));
        String res = mvc.perform(post("/api/auth/login").contentType("application/json").content(body))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("accessToken").asText();
    }

    private record IssuedOtp(String challengeId, String otpCode) {}

    private IssuedOtp requestOtp(String token, OtpPurpose purpose, String targetRef) throws Exception {
        clearInvocations(emailSender);
        String body = json.writeValueAsString(Map.of("purpose", purpose.name(), "targetRef", targetRef));
        String res = mvc.perform(post("/api/otp/request")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.challengeId").isString())
            .andExpect(jsonPath("$.maxAttempts").value(5))
            .andReturn().getResponse().getContentAsString();

        String challengeId = json.readTree(res).get("challengeId").asText();
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendOtp(eq(challengeId), anyString(), eq(purpose), codeCaptor.capture(), eq(300L));
        return new IssuedOtp(challengeId, codeCaptor.getValue());
    }

    @Test
    void validOtpVerifiesManualPaymentAndCannotBeReused(CapturedOutput output) throws Exception {
        String token = loginToken("student1@sccs.test");
        IssuedOtp issued = requestOtp(token, OtpPurpose.MANUAL_PAYMENT, "ORD-1001");

        String verifyBody = json.writeValueAsString(Map.of(
            "challengeId", issued.challengeId(),
            "purpose", "MANUAL_PAYMENT",
            "otpCode", issued.otpCode()
        ));

        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(verifyBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.verified").value(true))
            .andExpect(jsonPath("$.targetRef").value("ORD-1001"));

        // Replay must be rejected
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(verifyBody))
            .andExpect(status().isBadRequest());

        assertFalse(output.getAll().contains(issued.otpCode()), "Plaintext OTP must never appear in logs");
    }

    @Test
    void wrongOtpLocksAfterFiveFailedAttempts() throws Exception {
        String token = loginToken("student1@sccs.test");
        IssuedOtp issued = requestOtp(token, OtpPurpose.MANUAL_PAYMENT, "ORD-1002");
        String wrongCode = issued.otpCode().equals("000000") ? "999999" : "000000";

        String wrongBody = json.writeValueAsString(Map.of(
            "challengeId", issued.challengeId(),
            "purpose", "MANUAL_PAYMENT",
            "otpCode", wrongCode
        ));

        for (int i = 1; i <= 4; i++) {
            mvc.perform(post("/api/otp/verify")
                    .header("Authorization", "Bearer " + token)
                    .contentType("application/json")
                    .content(wrongBody))
                .andExpect(status().isBadRequest());
        }

        // 5th wrong attempt triggers lock (429)
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(wrongBody))
            .andExpect(status().isTooManyRequests());

        // Even the real code is now rejected (429)
        String rightBody = json.writeValueAsString(Map.of(
            "challengeId", issued.challengeId(),
            "purpose", "MANUAL_PAYMENT",
            "otpCode", issued.otpCode()
        ));
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(rightBody))
            .andExpect(status().isTooManyRequests());
    }

    @Test
    void expiredOtpIsRejected() throws Exception {
        String token = loginToken("student1@sccs.test");
        IssuedOtp issued = requestOtp(token, OtpPurpose.MANUAL_PAYMENT, "ORD-1003");

        // Advance time beyond 5 minutes (300 seconds)
        currentTime.set(currentTime.get().plusSeconds(301));

        String verifyBody = json.writeValueAsString(Map.of(
            "challengeId", issued.challengeId(),
            "purpose", "MANUAL_PAYMENT",
            "otpCode", issued.otpCode()
        ));
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(verifyBody))
            .andExpect(status().isBadRequest());
    }

    @Test
    void requestingNewOtpInvalidatesPreviousAndChecksOwnerAndPurpose() throws Exception {
        String token1 = loginToken("student1@sccs.test");
        String token2 = loginToken("student2@sccs.test");

        IssuedOtp first = requestOtp(token1, OtpPurpose.MANUAL_PAYMENT, "ORD-1");
        IssuedOtp second = requestOtp(token1, OtpPurpose.MANUAL_PAYMENT, "ORD-2");

        // First challenge is invalidated
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token1)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "challengeId", first.challengeId(),
                    "purpose", "MANUAL_PAYMENT",
                    "otpCode", first.otpCode()
                ))))
            .andExpect(status().isBadRequest());

        // Another student cannot use student1's OTP
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token2)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "challengeId", second.challengeId(),
                    "purpose", "MANUAL_PAYMENT",
                    "otpCode", second.otpCode()
                ))))
            .andExpect(status().isBadRequest());

        // Wrong purpose is rejected
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token1)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "challengeId", second.challengeId(),
                    "purpose", "AUTO_PAYMENT_TOGGLE",
                    "otpCode", second.otpCode()
                ))))
            .andExpect(status().isBadRequest());

        // Second challenge succeeds for student1 with right purpose
        mvc.perform(post("/api/otp/verify")
                .header("Authorization", "Bearer " + token1)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "challengeId", second.challengeId(),
                    "purpose", "MANUAL_PAYMENT",
                    "otpCode", second.otpCode()
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.verified").value(true));
    }

    @Test
    void autoPaymentToggleRequiresValidOtpAndRecordsAudit(CapturedOutput output) throws Exception {
        String token = loginToken("student1@sccs.test");

        mvc.perform(get("/api/students/me/auto-payment")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.autoPaymentEnabled").value(false));

        IssuedOtp issued = requestOtp(token, OtpPurpose.AUTO_PAYMENT_TOGGLE, "ENABLE");
        String wrongCode = issued.otpCode().equals("111111") ? "222222" : "111111";

        // Wrong OTP is rejected and autoPayment remains false
        mvc.perform(put("/api/students/me/auto-payment")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "enabled", true,
                    "challengeId", issued.challengeId(),
                    "otpCode", wrongCode
                ))))
            .andExpect(status().isBadRequest());

        mvc.perform(get("/api/students/me/auto-payment")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.autoPaymentEnabled").value(false));

        // Valid OTP enables Auto Payment
        mvc.perform(put("/api/students/me/auto-payment")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of(
                    "enabled", true,
                    "challengeId", issued.challengeId(),
                    "otpCode", issued.otpCode()
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.autoPaymentEnabled").value(true));

        var logs = auditLogs.findTop100ByActionOrderByCreatedAtDescIdDesc("AUTO_PAYMENT_TOGGLED");
        assertEquals(1, logs.size());
        assertFalse(logs.get(0).getDetails().contains(issued.otpCode()));
        assertFalse(output.getAll().contains(issued.otpCode()), "Plaintext OTP must never appear in logs");
    }
}
