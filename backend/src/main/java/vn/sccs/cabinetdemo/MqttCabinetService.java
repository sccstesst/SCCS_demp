package vn.sccs.cabinetdemo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import javax.net.ssl.*;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Profile("dev")
public class MqttCabinetService {
    public record Snapshot(String mode, boolean brokerConnected, boolean deviceOnline, boolean scaleOnline, boolean calibrated,
                           boolean relayEnabled, boolean pulseActive, Double grams, Long raw,
                           String updatedAt, String lastAck, String message) {}
    public record MonitorEvent(String time, String type, String message) {}
    public record MonitorSnapshot(String cabinetId, Snapshot state, String door,
                                  String lastStatusReceivedAt, String lastWeightReceivedAt, int staleAfterSeconds,
                                  List<MonitorEvent> events) {}

    private final ObjectMapper json;
    private final boolean enabled;
    private final String uri, caFile, username, password, cabinetId, base;
    private final AtomicLong sequence = new AtomicLong(Instant.now().getEpochSecond());
    private final ConcurrentMap<String, CompletableFuture<String>> pending = new ConcurrentHashMap<>();
    private volatile MqttClient client;
    private volatile boolean online, scaleOnline, calibrated, pulseActive;
    private volatile Double grams;
    private volatile Long raw;
    private volatile String updatedAt, lastAck = "", message = "MQTT chưa kết nối";
    private volatile String activeSession = "";
    private volatile long lastDeviceMessageAt;
    private volatile String door = "UNKNOWN", lastStatusReceivedAt, lastWeightReceivedAt;
    private final ArrayDeque<MonitorEvent> events = new ArrayDeque<>();
    private boolean observedOnline;
    private String statusSignature = "";
    private record DeviceReading(boolean online, long receivedAt) {}
    private final ConcurrentMap<String, DeviceReading> devices = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> pendingCabinets = new ConcurrentHashMap<>();

    private synchronized void event(String type, String detail) {
        events.addFirst(new MonitorEvent(Instant.now().toString(), type, detail));
        while (events.size() > 100) events.removeLast();
    }

    public MqttCabinetService(ObjectMapper json,
                              @Value("${sccs.mqtt.enabled:false}") boolean enabled,
                              @Value("${sccs.mqtt.broker-uri}") String uri,
                              @Value("${sccs.mqtt.ca-file}") String caFile,
                              @Value("${sccs.mqtt.username:}") String username,
                              @Value("${sccs.mqtt.password:}") String password,
                              @Value("${sccs.mqtt.cabinet-id:cabinet-001}") String cabinetId) {
        this.json=json; this.enabled=enabled; this.uri=uri; this.caFile=caFile;
        this.username=username; this.password=password; this.cabinetId=cabinetId;
        this.base="sccs/cabinets/"+cabinetId;
    }

    @PostConstruct public void start() {
        if (!enabled) { message="Bật SCCS_MQTT_ENABLED=true để kết nối broker."; return; }
        try {
            MqttConnectOptions options = new MqttConnectOptions();
            options.setAutomaticReconnect(true); options.setCleanSession(false); options.setKeepAliveInterval(20);
            options.setConnectionTimeout(8); options.setUserName(username); options.setPassword(password.toCharArray());
            if (uri.startsWith("ssl://")) options.setSocketFactory(tlsFactory(Path.of(caFile)));
            client = new MqttClient(uri, "sccs-backend-"+UUID.randomUUID(), new MemoryPersistence());
            client.setCallback(new MqttCallbackExtended() {
                public void connectComplete(boolean reconnect, String serverURI) {
                    if (reconnect) {
                        message="Backend đã kết nối lại broker MQTT.";
                        event("BROKER", "Backend đã kết nối lại broker.");
                    }
                }
                public void connectionLost(Throwable cause) {
                    online=false; message="Mất kết nối MQTT; đang thử kết nối lại.";
                    event("BROKER", "Backend mất kết nối broker.");
                }
                public void deliveryComplete(IMqttDeliveryToken token) {}
                public void messageArrived(String topic, MqttMessage msg) { receive(topic, msg); }
            });
            client.connect(options);
            subscribeDevices();
            online=true; message="Đã kết nối broker MQTT.";
            event("BROKER", "Backend đã kết nối broker.");
        } catch (Exception e) {
            online=false; message="Không kết nối được MQTT: "+e.getClass().getSimpleName();
            event("BROKER", "Backend chưa kết nối được broker.");
        }
    }

    private void subscribeDevices() throws MqttException {
        client.subscribe("sccs/cabinets/+/weight/+", 1);
        client.subscribe("sccs/cabinets/+/status", 1);
        client.subscribe("sccs/cabinets/+/ack", 1);
    }

    public boolean deviceAvailable(String id) {
        DeviceReading reading=devices.get(id);
        return client!=null && client.isConnected() && reading!=null && reading.online()
                && System.currentTimeMillis()-reading.receivedAt()<15000;
    }

    private static SSLSocketFactory tlsFactory(Path file) throws Exception {
        CertificateFactory cf=CertificateFactory.getInstance("X.509");
        X509Certificate ca;
        try (InputStream in=Files.newInputStream(file)) { ca=(X509Certificate)cf.generateCertificate(in); }
        KeyStore ks=KeyStore.getInstance(KeyStore.getDefaultType()); ks.load(null); ks.setCertificateEntry("sccs-ca",ca);
        TrustManagerFactory tmf=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); tmf.init(ks);
        SSLContext context=SSLContext.getInstance("TLS"); context.init(null,tmf.getTrustManagers(),null); return context.getSocketFactory();
    }

    private void receive(String topic, MqttMessage mqttMessage) {
        try {
            JsonNode n=json.readTree(mqttMessage.getPayload());
            String[] parts=topic.split("/");
            if (parts.length<4 || !parts[0].equals("sccs") || !parts[1].equals("cabinets")) return;
            String device=parts[2], kind=parts[3];
            if (!kind.equals("status") && !device.equals(n.path("cabinetId").asText())) return;
            if (kind.equals("status") || kind.equals("weight")) {
                long now=System.currentTimeMillis();
                boolean fresh=!mqttMessage.isRetained() || (n.path("timestamp").isNumber()
                        && Math.abs(now-n.path("timestamp").asLong()*1000)<15000);
                boolean isOnline=kind.equals("weight") || n.path("online").asBoolean(false);
                devices.put(device, new DeviceReading(isOnline && fresh, now));
            }
            if (kind.equals("ack")) {
                String request=n.path("requestId").asText();
                if (device.equals(pendingCabinets.get(request))) {
                    CompletableFuture<String> f=pending.remove(request);
                    if (f!=null) f.complete(n.path("result").asText("unknown"));
                }
            }
            if (!device.equals(cabinetId)) return;
            if (!topic.equals(base+"/status") && !cabinetId.equals(n.path("cabinetId").asText())) return;
            if (topic.equals(base+"/status")) {
                lastStatusReceivedAt=Instant.now().toString();
                door=n.path("door").asText("UNKNOWN");
                online=n.path("online").asBoolean(false); pulseActive=n.path("relayPulseActive").asBoolean(false);
                calibrated=n.path("trayACalibrated").asBoolean(false); scaleOnline=online;
                long now=System.currentTimeMillis();
                boolean retainedFresh=!mqttMessage.isRetained() || (n.path("timestamp").isNumber()
                        && Math.abs(now - n.path("timestamp").asLong() * 1000) < 15000);
                lastDeviceMessageAt=online && retainedFresh ? now : 0;
                recordStatusChange();
                if (n.path("timestamp").isNumber()) {
                    updatedAt=Instant.ofEpochSecond(n.path("timestamp").asLong()).toString();
                }
                message="Đã nhận trạng thái MQTT từ ESP32.";
            } else if (topic.startsWith(base+"/weight/")) {
                if (!mqttMessage.isRetained()) syncSession(n);
                lastWeightReceivedAt=Instant.now().toString();
                online=true; scaleOnline=true; lastDeviceMessageAt=System.currentTimeMillis(); calibrated=n.path("calibrated").asBoolean(false);
                raw=n.path("raw").isNumber()?n.path("raw").asLong():null;
                grams=n.path("grams").isNumber()?n.path("grams").asDouble():null;
                updatedAt=n.path("timestampMs").isNumber()?Instant.ofEpochMilli(n.path("timestampMs").asLong()).toString():Instant.now().toString();
            } else if (topic.equals(base+"/ack")) {
                String id=n.path("requestId").asText(); String result=n.path("result").asText("unknown"); lastAck=result;
                event("ACK", "Tủ trả kết quả " + result + " · " + id);
                CompletableFuture<String> f=pending.remove(id); if(f!=null)f.complete(result);
            }
        } catch (Exception ignored) {
            message="Bỏ qua MQTT payload không hợp lệ.";
            event("MESSAGE", message);
        }
    }

    // ESP32 là nơi giữ phiên thật: lấy lại sau khi backend restart hoặc lỡ mất ACK.
    private void syncSession(JsonNode n) {
        if (!n.has("sessionId")) return;
        JsonNode node=n.path("sessionId");
        String reported=node.isTextual()?node.asText():"";
        if (!reported.equals(activeSession)) {
            activeSession=reported;
            event("SESSION", reported.isEmpty() ? "Tủ báo không còn phiên mở." : "Đã đồng bộ phiên đang mở từ tủ.");
        }
    }

    private synchronized void recordStatusChange() {
        String signature=online+"|"+door+"|"+pulseActive+"|"+calibrated;
        if (!signature.equals(statusSignature)) {
            statusSignature=signature;
            event("DEVICE", "Tủ báo: " + (online ? "online" : "offline")
                    + " · cửa " + door + " · relay " + (pulseActive ? "đang kích" : "chờ"));
        }
    }

    public synchronized MonitorSnapshot monitor() {
        Snapshot state=snapshot();
        if (state.deviceOnline()!=observedOnline) {
            observedOnline=state.deviceOnline();
            event("DEVICE", observedOnline ? "Tủ có dữ liệu mới." : "Tủ mất dữ liệu hoặc kết nối đã hết hạn.");
        }
        return new MonitorSnapshot(cabinetId, state, door, lastStatusReceivedAt,
                lastWeightReceivedAt, 15, List.copyOf(events));
    }

    public Snapshot snapshot() { boolean connected=client!=null&&client.isConnected(); boolean fresh=lastDeviceMessageAt>0&&System.currentTimeMillis()-lastDeviceMessageAt<15000; return new Snapshot("MQTT", connected, connected&&online&&fresh, connected&&scaleOnline&&fresh, calibrated, true, pulseActive, grams, raw, updatedAt, lastAck, message); }

    public Snapshot command(String action) {
        return command(action, null);
    }

    public Snapshot command(String action, String requestedSession) {
        return commandForCabinet(cabinetId, action, requestedSession);
    }

    public Snapshot commandForCabinet(String target, String action, String requestedSession) {
        if (!enabled || client==null || !client.isConnected()) throw new IllegalStateException("Backend chưa kết nối broker MQTT.");
        if (!deviceAvailable(target)) throw new IllegalStateException("ESP32 của tủ này đang offline hoặc chưa gửi trạng thái mới.");
        if (!action.equals("OPEN") && !action.equals("LOCK")) throw new IllegalArgumentException("Chỉ hỗ trợ OPEN hoặc LOCK.");
        String request=UUID.randomUUID().toString();
        // activeSession chỉ thuộc tủ mặc định, không dùng cho tủ khác.
        boolean ownCabinet=target.equals(cabinetId);
        String session=requestedSession!=null?requestedSession
                :action.equals("LOCK")?(ownCabinet?activeSession:"")
                :UUID.randomUUID().toString();
        if (session.isBlank()) throw new IllegalStateException("Chưa có phiên mở khóa để gửi LOCK.");
        long now=Instant.now().getEpochSecond(), seq=sequence.updateAndGet(previous->Math.max(now,previous+1));
        var payload=Map.of("cabinetId",target,"sessionId",session,"requestId",request,"action",action.equals("OPEN")?"UNLOCK":"LOCK","sequence",seq,"issuedAt",now,"expiresAt",now+20);
        CompletableFuture<String> future=new CompletableFuture<>(); pending.put(request,future);
        pendingCabinets.put(request,target);
        try {
            MqttMessage m=new MqttMessage(json.writeValueAsBytes(payload)); m.setQos(1); m.setRetained(false); client.publish("sccs/cabinets/"+target+"/command",m);
            event("COMMAND", "Đã gửi " + action + " · " + request);
            String result=future.get(5,TimeUnit.SECONDS); message="ESP32 ACK: "+result;
            if (!result.equals("pulse_started") && !result.equals("relay_off")) throw new IllegalStateException("ESP32 từ chối lệnh: "+result);
            if (ownCabinet) activeSession=action.equals("OPEN")?session:"";
            return snapshot();
        } catch (TimeoutException e) {
            event("COMMAND", "Hết thời gian chờ ACK cho " + action + " · " + request);
            throw new IllegalStateException("Hết thời gian chờ ACK từ ESP32.");
        }
        catch (Exception e) { if(e instanceof RuntimeException re) throw re; throw new IllegalStateException("Không gửi được lệnh MQTT."); }
        finally { pending.remove(request); pendingCabinets.remove(request); }
    }

    @PreDestroy public void stop() { try { if(client!=null&&client.isConnected()) client.disconnect(); if(client!=null) client.close(); } catch(Exception ignored) {} }
}