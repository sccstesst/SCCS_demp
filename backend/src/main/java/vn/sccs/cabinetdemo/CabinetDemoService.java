package vn.sccs.cabinetdemo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fazecast.jSerialComm.SerialPort;
import jakarta.annotation.PreDestroy;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

@Service
@Profile("dev")
public class CabinetDemoService {
    public record Snapshot(String mode, String port, boolean deviceOnline, boolean scaleOnline,
            boolean calibrated, boolean relayEnabled, boolean pulseActive, Double grams,
            Long raw, String updatedAt, String message) {}
    public record PortInfo(String name, String description) {}
    private final ObjectMapper json;
    private final CabinetNetworkClient network;
    private long lastNetworkPoll;
    private final ScheduledExecutorService reader = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "cabinet-serial"); t.setDaemon(true); return t;
    });
    private final ConcurrentMap<String, CompletableFuture<String>> pending = new ConcurrentHashMap<>();
    private SerialPort port;
    private String mode = "SIMULATOR", portName = "", message = "Chế độ mô phỏng";
    private final StringBuilder line = new StringBuilder();
    private boolean overflow, scaleOnline, calibrated, relayEnabled, pulseActive;
    private Double grams;
    private Long raw;
    private long lastSeen, simPulseUntil;
    private double simLoad, simZero, simFactor = 1;
    private boolean simCalibrated = true;

    public CabinetDemoService(ObjectMapper json) {
        this.json = json;
        this.network = new CabinetNetworkClient(json);
        reader.scheduleWithFixedDelay(this::poll, 50, 50, TimeUnit.MILLISECONDS);
    }

    public List<PortInfo> ports() {
        return Arrays.stream(SerialPort.getCommPorts())
            .map(p -> new PortInfo(p.getSystemPortName(), p.getDescriptivePortName())).toList();
    }

    private void closePort() {
        if (port != null) { port.closePort(); port = null; }
        pending.forEach((id, f) -> f.complete("disconnected"));
        pending.clear(); line.setLength(0); overflow = false; lastSeen = 0;
    }

    public synchronized Snapshot connect(String name) {
        if (name == null || ports().stream().noneMatch(p -> p.name().equals(name)))
            throw error(HttpStatus.BAD_REQUEST, "Cổng COM không tồn tại.");
        closePort();
        SerialPort candidate = SerialPort.getCommPort(name);
        candidate.setComPortParameters(115200, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        candidate.setComPortTimeouts(SerialPort.TIMEOUT_NONBLOCKING, 0, 0);
        candidate.clearDTR(); candidate.clearRTS();
        if (!candidate.openPort()) {
            mode = "SERIAL"; portName = name; message = "Không mở được cổng COM.";
            throw error(HttpStatus.CONFLICT, message);
        }
        port = candidate; portName = name; mode = "SERIAL"; clearReading();
        message = "Đang chờ firmware SCCS trên " + name;
        return snapshot();
    }

    public synchronized Snapshot connectNetwork(String address) {
        closePort(); clearReading(); mode = "SIMULATOR"; portName = "";
        applyTelemetry(network.connect(address));
        mode = "NETWORK"; portName = address; lastNetworkPoll = System.currentTimeMillis();
        message = "Da ket noi ESP32 qua Wi-Fi";
        return snapshot();
    }

    public synchronized Snapshot simulator() {
        closePort(); mode = "SIMULATOR"; portName = ""; clearReading();
        simLoad = simZero = 0; simFactor = 1; simCalibrated = true; simPulseUntil = 0;
        message = "Chế độ mô phỏng";
        return snapshot();
    }

    private void clearReading() {
        scaleOnline = calibrated = relayEnabled = pulseActive = false; grams = null; raw = null;
    }

    public synchronized Snapshot snapshot() {
        if (mode.equals("SIMULATOR")) {
            return new Snapshot(mode, "", true, true, simCalibrated, true,
                System.currentTimeMillis() < simPulseUntil,
                simCalibrated ? (simLoad - simZero) / simFactor : null,
                Math.round(simLoad), Instant.now().toString(), message);
        }
        boolean online = (port != null || mode.equals("NETWORK")) && lastSeen > 0 && System.currentTimeMillis() - lastSeen < 4000;
        return new Snapshot(mode, portName, online, online && scaleOnline, online && calibrated,
            online && relayEnabled, online && pulseActive, online ? grams : null,
            online ? raw : null, lastSeen > 0 ? Instant.ofEpochMilli(lastSeen).toString() : null,
            online ? (mode.equals("NETWORK") ? "Đã nhận dữ liệu ESP32 qua Wi-Fi" : "Đã nhận dữ liệu ESP32") : message);
    }

    private synchronized void poll() {
        if (mode.equals("NETWORK")) {
            long now = System.currentTimeMillis();
            if (now - lastNetworkPoll < 1000) return;
            lastNetworkPoll = now;
            try { applyTelemetry(network.state()); }
            catch (ResponseStatusException e) { message = e.getReason(); }
            return;
        }
        if (port == null) return;
        try {
            int available = port.bytesAvailable();
            if (available < 0) { closePort(); message = "ESP32 đã ngắt kết nối."; return; }
            if (available == 0) return;
            byte[] buffer = new byte[Math.min(available, 2048)];
            int count = port.readBytes(buffer, buffer.length);
            for (int i = 0; i < count; i++) {
                char c = (char)(buffer[i] & 0xff);
                if (c == '\n' || c == '\r') {
                    if (!overflow && line.length() > 0) accept(line.toString());
                    line.setLength(0); overflow = false;
                } else if (line.length() < 2048) line.append(c);
                else overflow = true;
            }
        } catch (Exception e) {
            closePort(); message = "Lỗi đọc cổng COM. Hãy kết nối lại.";
        }
    }

    private void accept(String line) {
        int prefix = line.indexOf("SCCS_JSON ");
        if (prefix < 0) return;
        try {
            JsonNode n = json.readTree(line.substring(prefix + 10));
            if ("telemetry".equals(n.path("type").asText()) &&
                    "sccs-single-scale-v1".equals(n.path("firmware").asText())) {
                applyTelemetry(n);
            } else if ("ack".equals(n.path("type").asText())) {
                var f = pending.remove(n.path("requestId").asText());
                if (f != null) f.complete(n.path("result").asText());
            }
        } catch (Exception ignored) { /* Ignore boot logs and malformed frames. */ }
    }

    private void applyTelemetry(JsonNode n) {
        if (!"telemetry".equals(n.path("type").asText()) ||
                !"sccs-single-scale-v1".equals(n.path("firmware").asText()))
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Sai firmware ESP32.");
        lastSeen = System.currentTimeMillis();
        scaleOnline = n.path("connected").asBoolean();
        calibrated = n.path("calibrated").asBoolean();
        relayEnabled = n.path("relayEnabled").asBoolean();
        pulseActive = n.path("pulseActive").asBoolean();
        grams = n.path("grams").isNumber() ? n.get("grams").doubleValue() : null;
        raw = n.path("raw").isIntegralNumber() ? n.get("raw").longValue() : null;
    }

    public Snapshot command(String action, Double mass) {
        CompletableFuture<String> ack;
        String id = UUID.randomUUID().toString();
        synchronized (this) {
            if ("NETWORK".equals(mode)) {
                Snapshot s = snapshot();
                if (!s.deviceOnline()) throw error(HttpStatus.CONFLICT, "ESP32 chưa kết nối.");
                if (action.equals("OPEN") && !s.relayEnabled())
                    throw error(HttpStatus.CONFLICT, "Relay chưa được bật trong firmware.");
                if (action.equals("CAL") && (mass == null || !Double.isFinite(mass) || mass < 1 || mass > 5000))
                    throw error(HttpStatus.BAD_REQUEST, "Khối lượng chuẩn phải từ 1 đến 5000 g.");
                String result = network.command(action, mass).path("result").asText();
                if (!result.equals("ok") && !result.equals("pulse_started"))
                    throw error(HttpStatus.CONFLICT, "ESP32 từ chối lệnh: " + result);
                // A failed refresh must not cause a successfully acknowledged command to be retried.
                try { applyTelemetry(network.state()); } catch (ResponseStatusException ignored) {}
                message = "ESP32 xác nhận: " + result;
                return snapshot();
            }
            if ("SIMULATOR".equals(mode)) {
                switch (action) {
                    case "OPEN" -> { simPulseUntil = System.currentTimeMillis() + 3000; message = "Mô phỏng xung mở khóa 3 giây"; }
                    case "TARE" -> { simZero = simLoad; simCalibrated = true; message = "Đã tare mô phỏng"; }
                    case "CAL" -> {
                        if (mass == null || mass < 1 || mass > 5000 || simLoad == simZero)
                            throw error(HttpStatus.BAD_REQUEST, "Đặt vật chuẩn sau khi tare.");
                        simFactor = (simLoad - simZero) / mass; simCalibrated = true;
                        message = "Đã hiệu chuẩn mô phỏng";
                    }
                    default -> throw error(HttpStatus.BAD_REQUEST, "Lệnh không hợp lệ.");
                }
                return snapshot();
            }
            Snapshot s = snapshot();
            if (!s.deviceOnline()) throw error(HttpStatus.CONFLICT, "ESP32 chưa kết nối.");
            if (action.equals("OPEN") && !s.relayEnabled())
                throw error(HttpStatus.CONFLICT, "Relay chưa được bật trong firmware.");
            if (!List.of("OPEN", "TARE", "CAL").contains(action))
                throw error(HttpStatus.BAD_REQUEST, "Lệnh không hợp lệ.");
            if (action.equals("CAL") && (mass == null || !Double.isFinite(mass) || mass < 1 || mass > 5000))
                throw error(HttpStatus.BAD_REQUEST, "Khối lượng chuẩn phải từ 1 đến 5000 g.");
            String command = "SCCS_CMD " + action + " " + id +
                (action.equals("CAL") ? " " + mass : "") + "\n";
            byte[] bytes = command.getBytes(StandardCharsets.US_ASCII);
            ack = new CompletableFuture<>(); pending.put(id, ack);
            if (port.writeBytes(bytes, bytes.length) != bytes.length) {
                pending.remove(id); throw error(HttpStatus.SERVICE_UNAVAILABLE, "Không gửi được lệnh.");
            }
        }
        try {
            String result = ack.get(3, TimeUnit.SECONDS);
            if (!result.equals("ok") && !result.equals("pulse_started"))
                throw error(HttpStatus.CONFLICT, "ESP32 từ chối lệnh: " + result);
            synchronized (this) { message = "ESP32 xác nhận: " + result; return snapshot(); }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Lệnh bị gián đoạn.");
        } catch (ExecutionException | TimeoutException e) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Chưa nhận ACK. Kiểm tra thiết bị trước khi thử lại.");
        } finally { pending.remove(id); }
    }

    public synchronized Snapshot simulateWeight(double value) {
        if (!mode.equals("SIMULATOR")) throw error(HttpStatus.CONFLICT, "Chỉ dùng trong chế độ mô phỏng.");
        if (!Double.isFinite(value) || value < 0 || value > 5000)
            throw error(HttpStatus.BAD_REQUEST, "Khối lượng phải từ 0 đến 5000 g.");
        simLoad = value; message = "Đã cập nhật tải mô phỏng"; return snapshot();
    }

    private static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
    @PreDestroy public synchronized void shutdown() { closePort(); reader.shutdownNow(); }
}
