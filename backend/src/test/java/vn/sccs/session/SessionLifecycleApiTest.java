package vn.sccs.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.auth.repo.RevokedTokenRepository;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.identity.Role;
import vn.sccs.session.model.StartSessionRequest;
import vn.sccs.session.repo.SessionStateLogRepository;
import vn.sccs.session.repo.ShoppingSessionRepository;
import vn.sccs.session.service.CabinetSessionService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SessionLifecycleApiTest {
    @Autowired MockMvc mvc;
    @Autowired AccountRepository accounts;
    @Autowired RevokedTokenRepository revoked;
    @Autowired ShoppingSessionRepository sessions;
    @Autowired SessionStateLogRepository stateLogs;
    @Autowired CabinetSessionService sessionService;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;

    @MockitoBean Clock clock;

    private final AtomicReference<Instant> currentTime = new AtomicReference<>();
    private Account student1;
    private Account student2;

    @BeforeEach
    void setup() {
        currentTime.set(Instant.parse("2026-06-01T10:00:00Z"));
        when(clock.instant()).thenAnswer(inv -> currentTime.get());

        stateLogs.deleteAll();
        sessions.deleteAll();
        revoked.deleteAll();
        accounts.deleteAll();

        student1 = accounts.save(new Account("student1@sccs.test", passwords.encode("Password123!"), Role.STUDENT, true));
        student2 = accounts.save(new Account("student2@sccs.test", passwords.encode("Password123!"), Role.STUDENT, true));
        accounts.save(new Account("operator@sccs.test", passwords.encode("Password123!"), Role.OPERATOR, true));
        accounts.save(new Account("admin@sccs.test", passwords.encode("Password123!"), Role.ADMIN, true));
    }

    private String loginToken(String email) throws Exception {
        String body = json.writeValueAsString(Map.of("email", email, "password", "Password123!"));
        String res = mvc.perform(post("/api/auth/login").contentType("application/json").content(body))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("accessToken").asText();
    }

    private String startSessionViaApi(String token, String cabinetId) throws Exception {
        String body = json.writeValueAsString(Map.of("cabinetId", cabinetId, "accessGrantRef", "GRANT-01"));
        String res = mvc.perform(post("/api/sessions")
                .header("Authorization", "Bearer " + token)
                .contentType("application/json")
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("OPEN_REQUESTED"))
            .andExpect(jsonPath("$.openAckReceived").value(false))
            .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("sessionId").asText();
    }

    @Test
    void fullLifecycleFromStartToCompletionAndCabinetRelease() throws Exception {
        String st1Token = loginToken("student1@sccs.test");
        String st2Token = loginToken("student2@sccs.test");
        String opToken = loginToken("operator@sccs.test");

        String sessionId = startSessionViaApi(st1Token, "CAB-01");

        // Second student cannot open same cabinet while active
        mvc.perform(post("/api/sessions")
                .header("Authorization", "Bearer " + st2Token)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("cabinetId", "CAB-01"))))
            .andExpect(status().isConflict());

        // IoT sends OPEN_ACK -> DOOR_OPEN
        currentTime.set(currentTime.get().plusSeconds(2));
        mvc.perform(post("/api/sessions/" + sessionId + "/iot-events")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "OPEN_ACK", "reason", "Relay unlocked"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("DOOR_OPEN"))
            .andExpect(jsonPath("$.openAckReceived").value(true));

        // IoT sends DOOR_CLOSED -> records DOOR_CLOSED and auto-transitions to RECONCILING
        currentTime.set(currentTime.get().plusSeconds(20));
        mvc.perform(post("/api/sessions/" + sessionId + "/iot-events")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "DOOR_CLOSED", "reason", "Reed switch closed"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("RECONCILING"))
            .andExpect(jsonPath("$.doorClosedConfirmed").value(true));

        // EP05 completes reconciliation -> COMPLETED
        currentTime.set(currentTime.get().plusSeconds(5));
        mvc.perform(post("/api/sessions/" + sessionId + "/complete")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("note", "Order paid"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Verify all 5 state transitions were logged in order
        mvc.perform(get("/api/sessions/" + sessionId + "/logs")
                .header("Authorization", "Bearer " + st1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(5))
            .andExpect(jsonPath("$[0].toStatus").value("OPEN_REQUESTED"))
            .andExpect(jsonPath("$[1].toStatus").value("DOOR_OPEN"))
            .andExpect(jsonPath("$[2].toStatus").value("DOOR_CLOSED"))
            .andExpect(jsonPath("$[3].toStatus").value("RECONCILING"))
            .andExpect(jsonPath("$[4].toStatus").value("COMPLETED"));

        // Cabinet is now released -> student2 can start a new session
        startSessionViaApi(st2Token, "CAB-01");
    }

    @Test
    void concurrentStartRequestsAllowOnlyOneActiveSessionPerCabinet() throws Exception {
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger conflicts = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final Long accountId = (i % 2 == 0) ? student1.getId() : student2.getId();
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    sessionService.startSession(accountId, new StartSessionRequest("CAB-CONCURRENT", "GRANT-CONC"));
                    succeeded.incrementAndGet();
                } catch (ResponseStatusException ex) {
                    if (ex.getStatusCode().value() == HttpStatus.CONFLICT.value()) {
                        conflicts.incrementAndGet();
                    } else {
                        throw ex;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        assertEquals(1, succeeded.get(), "Exactly one concurrent request must acquire the cabinet");
        assertEquals(threads - 1, conflicts.get(), "All other concurrent requests must get 409 Conflict");
    }

    @Test
    void missingAckTimesOutWithoutAssumingDoorOpened() throws Exception {
        String st1Token = loginToken("student1@sccs.test");
        String opToken = loginToken("operator@sccs.test");

        String sessionId = startSessionViaApi(st1Token, "CAB-TIMEOUT");

        // Advance clock past 15s OPEN_ACK timeout
        currentTime.set(currentTime.get().plusSeconds(16));

        mvc.perform(post("/api/sessions/sweep-timeouts")
                .header("Authorization", "Bearer " + opToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].sessionId").value(sessionId))
            .andExpect(jsonPath("$[0].status").value("INTERRUPTED"))
            .andExpect(jsonPath("$[0].openAckReceived").value(false))
            .andExpect(jsonPath("$[0].failureReason").value("OPEN_ACK_TIMEOUT"));

        // Cabinet remains locked while INTERRUPTED until safely recovered
        mvc.perform(post("/api/sessions")
                .header("Authorization", "Bearer " + st1Token)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("cabinetId", "CAB-TIMEOUT"))))
            .andExpect(status().isConflict());
    }

    @Test
    void disconnectAndRecoveryHandleBeforeAndAfterOpen() throws Exception {
        String st1Token = loginToken("student1@sccs.test");
        String opToken = loginToken("operator@sccs.test");

        // Case 1: Disconnect before OPEN_ACK -> RECONNECTED with doorClosed=true -> CANCELLED & cabinet released
        String s1 = startSessionViaApi(st1Token, "CAB-REC-1");
        mvc.perform(post("/api/sessions/" + s1 + "/iot-events")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "DISCONNECTED", "reason", "Wi-Fi drop"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("INTERRUPTED"))
            .andExpect(jsonPath("$.openAckReceived").value(false));

        mvc.perform(post("/api/sessions/" + s1 + "/iot-events")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "RECONNECTED", "doorClosed", true))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Cabinet is released -> new session allowed
        String s2 = startSessionViaApi(st1Token, "CAB-REC-1");

        // Case 2: Disconnect AFTER OPEN_ACK -> RECONNECTED with doorClosed=true -> RECONCILING
        mvc.perform(post("/api/sessions/" + s2 + "/iot-events")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "OPEN_ACK"))))
            .andExpect(status().isOk());

        mvc.perform(post("/api/sessions/" + s2 + "/iot-events")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "DISCONNECTED"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("INTERRUPTED"));

        mvc.perform(post("/api/sessions/" + s2 + "/iot-events")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "RECONNECTED", "doorClosed", true))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("RECONCILING"));

        // Case 3: Operator escalates to EXCEPTION_PENDING and resolves via RESOLVE_COMPLETE
        mvc.perform(post("/api/sessions/" + s2 + "/recover")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("action", "ESCALATE_EXCEPTION", "note", "Manual audit"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("EXCEPTION_PENDING"));

        mvc.perform(post("/api/sessions/" + s2 + "/recover")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("action", "RESOLVE_COMPLETE", "note", "Checked & closed"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Cabinet is released again
        startSessionViaApi(st1Token, "CAB-REC-1");
    }

    @Test
    void accessControlEnforcesStudentOwnershipAndRoleBoundaries() throws Exception {
        String st1Token = loginToken("student1@sccs.test");
        String st2Token = loginToken("student2@sccs.test");
        String opToken = loginToken("operator@sccs.test");

        // Unauthenticated -> 401
        mvc.perform(post("/api/sessions").contentType("application/json")
                .content(json.writeValueAsString(Map.of("cabinetId", "CAB-AUTH"))))
            .andExpect(status().isUnauthorized());

        String sessionId = startSessionViaApi(st1Token, "CAB-AUTH");

        // Student1 can read own session
        mvc.perform(get("/api/sessions/" + sessionId).header("Authorization", "Bearer " + st1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.studentAccountId").value(student1.getId()));

        // Student2 cannot read student1's session or logs -> 403
        mvc.perform(get("/api/sessions/" + sessionId).header("Authorization", "Bearer " + st2Token))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/sessions/" + sessionId + "/logs").header("Authorization", "Bearer " + st2Token))
            .andExpect(status().isForbidden());

        // Student cannot call IoT / Operator / EP05 endpoints -> 403
        mvc.perform(post("/api/sessions/" + sessionId + "/iot-events")
                .header("Authorization", "Bearer " + st1Token)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("eventType", "OPEN_ACK"))))
            .andExpect(status().isForbidden());
        mvc.perform(get("/api/sessions/cabinets/CAB-AUTH/active")
                .header("Authorization", "Bearer " + st1Token))
            .andExpect(status().isForbidden());

        // Operator cannot start a student session -> 403, but can read active cabinet session -> 200
        mvc.perform(post("/api/sessions")
                .header("Authorization", "Bearer " + opToken)
                .contentType("application/json")
                .content(json.writeValueAsString(Map.of("cabinetId", "CAB-OP"))))
            .andExpect(status().isForbidden());

        mvc.perform(get("/api/sessions/cabinets/CAB-AUTH/active")
                .header("Authorization", "Bearer " + opToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sessionId").value(sessionId));
    }
}
