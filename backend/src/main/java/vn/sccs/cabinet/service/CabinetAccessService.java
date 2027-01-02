package vn.sccs.cabinet.service;

import java.time.Instant;
import java.util.UUID;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.cabinet.entity.*;
import vn.sccs.cabinet.repo.*;
import vn.sccs.cabinetdemo.MqttCabinetService;
import vn.sccs.identity.Account;
import vn.sccs.identity.AccountRepository;
import vn.sccs.identity.Role;

@Service
public class CabinetAccessService {
    private final CabinetRepository cabinets;
    private final CabinetAccessSessionRepository sessions;
    private final AccountRepository accounts;
    private final ObjectProvider<MqttCabinetService> mqttProvider;

    public CabinetAccessService(CabinetRepository cabinets, CabinetAccessSessionRepository sessions,
            AccountRepository accounts, ObjectProvider<MqttCabinetService> mqttProvider) {
        this.cabinets = cabinets;
        this.sessions = sessions;
        this.accounts = accounts;
        this.mqttProvider = mqttProvider;
    }

    public record SessionView(Long cabinetId, String sessionId, Long accountId, String state, Instant startedAt) {}

    @Transactional
    public SessionView reserve(Long cabinetId, Long accountId) {
        requireStudent(accountId);
        Cabinet cabinet = cabinets.findByIdForUpdate(cabinetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tủ."));
        if (cabinet.getStatus() != CabinetStatus.AVAILABLE)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tủ hiện không nhận phiên mới.");
        var existing = sessions.findById(cabinetId);
        if (existing.isPresent()) {
            if (existing.get().getAccountId().equals(accountId)) return view(existing.get());
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tủ đang có một phiên truy cập khác.");
        }
        requireDeviceOnline(cabinet);
        CabinetAccessSession session = sessions.saveAndFlush(
                new CabinetAccessSession(cabinetId, UUID.randomUUID().toString(), accountId));
        return view(session);
    }

    @Transactional(readOnly = true)
    public SessionView current(Long cabinetId, Long accountId) {
        return sessions.findByCabinetIdAndAccountId(cabinetId, accountId).map(CabinetAccessService::view).orElse(null);
    }

    @Transactional
    public SessionView open(Long cabinetId, String sessionId, Long accountId) {
        requireStudent(accountId);
        CabinetAccessSession session = ownedSession(cabinetId, sessionId, accountId);
        if (session.getState() == AccessSessionState.ACTIVE) return view(session);
        Cabinet cabinet = cabinetFor(cabinetId);
        if (cabinet.getStatus() != CabinetStatus.AVAILABLE)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tủ hiện không nhận phiên mới.");
        requireDeviceOnline(cabinet);
        sendCommand(cabinet, "OPEN", sessionId);
        session.markActive();
        return view(sessions.save(session));
    }

    @Transactional
    public void end(Long cabinetId, String sessionId, Long accountId, boolean doorClosed) {
        requireStudent(accountId);
        if (!doorClosed) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Đóng cửa tủ rồi mới kết thúc phiên.");
        CabinetAccessSession session = ownedSession(cabinetId, sessionId, accountId);
        sendCommand(cabinetFor(cabinetId), "LOCK", sessionId);
        sessions.delete(session);
    }

    private CabinetAccessSession ownedSession(Long cabinetId, String sessionId, Long accountId) {
        CabinetAccessSession session = sessions.findByCabinetIdForUpdate(cabinetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không có phiên truy cập đang hoạt động."));
        if (!session.getSessionId().equals(sessionId) || !session.getAccountId().equals(accountId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Phiên này thuộc người dùng khác.");
        return session;
    }
    private Account requireStudent(Long accountId) {
        Account account = accounts.findById(accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Tài khoản không hợp lệ."));
        if (account.getRole() != Role.STUDENT || !account.isEnabled())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ Student đang hoạt động được mở phiên mua hàng.");
        return account;
    }
    private MqttCabinetService mqtt() {
        MqttCabinetService mqtt = mqttProvider.getIfAvailable();
        if (mqtt == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Backend chưa bật kết nối IoT MQTT.");
        return mqtt;
    }
    private Cabinet cabinetFor(Long id) {
        return cabinets.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tủ."));
    }
    public static String deviceId(Cabinet cabinet) { return cabinet.getCode().toLowerCase(Locale.ROOT); }
    private void requireDeviceOnline(Cabinet cabinet) {
        MqttCabinetService service = mqtt();
        if (!service.snapshot().brokerConnected())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Backend chưa kết nối MQTT.");
        if (!service.deviceAvailable(deviceId(cabinet)))
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ESP32 của tủ này đang offline hoặc chưa gửi trạng thái MQTT gần đây.");
    }
    private void sendCommand(Cabinet cabinet, String action, String sessionId) {
        try { mqtt().commandForCabinet(deviceId(cabinet), action, sessionId); }
        catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
    }
    private static SessionView view(CabinetAccessSession session) {
        return new SessionView(session.getCabinetId(), session.getSessionId(), session.getAccountId(),
                session.getState().name(), session.getStartedAt());
    }
}
