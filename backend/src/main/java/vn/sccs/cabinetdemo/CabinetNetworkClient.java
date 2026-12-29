package vn.sccs.cabinetdemo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

/** Authenticated local-network transport for the development cabinet. */
final class CabinetNetworkClient {
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    private String host, key;

    CabinetNetworkClient(ObjectMapper json) { this.json = json; }

    JsonNode connect(String address) {
        if (!privateIpv4(address)) throw error(HttpStatus.BAD_REQUEST, "Nhập IPv4 nội bộ của ESP32.");
        try {
            key = System.getenv("SCCS_LAN_KEY");
            if (key == null || key.isBlank()) key = Files.readString(Path.of(".local/cabinet-network.key")).trim();
            if (!key.matches("[0-9a-f]{64}")) throw new IllegalArgumentException();
        } catch (Exception e) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Chạy scripts/setup-cabinet-network.ps1 trên máy backend trước.");
        }
        host = address;
        try { return state(); } catch (RuntimeException e) { host = null; throw e; }
    }

    JsonNode state() { return request("GET", "/sccs/state", ""); }

    JsonNode command(String action, Double grams) {
        try {
            var body = json.createObjectNode().put("action", action);
            if (grams != null) body.put("grams", grams);
            return request("POST", "/sccs/command", json.writeValueAsString(body));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw error(HttpStatus.BAD_REQUEST, "Lệnh không hợp lệ.");
        }
    }

    private JsonNode request(String method, String path, String body) {
        if (host == null) throw error(HttpStatus.CONFLICT, "ESP32 mạng chưa kết nối.");
        try {
            var challenge = send(HttpRequest.newBuilder(URI.create("http://" + host + "/sccs/challenge"))
                .timeout(Duration.ofSeconds(2)).GET().build());
            if (challenge.statusCode() != 200) throw new IllegalStateException();
            JsonNode c = json.readTree(challenge.body());
            String boot = c.path("boot").asText();
            long counter = c.path("counter").asLong(-1) + 1;
            if (!boot.matches("[0-9a-f]{32}") || counter < 1 || counter > 4294967295L)
                throw new IllegalStateException();
            String signature = mac(boot + "|" + counter + "|" + method + "|" + path + "|" + body);
            var builder = HttpRequest.newBuilder(URI.create("http://" + host + path))
                .timeout(Duration.ofSeconds(2)).header("X-SCCS-Boot", boot)
                .header("X-SCCS-Counter", Long.toString(counter)).header("X-SCCS-MAC", signature);
            if (method.equals("POST")) builder.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
            else builder.GET();
            var response = send(builder.build());
            String expected = mac(boot + "|" + counter + "|" + response.statusCode() + "|" + response.body());
            String actual = response.headers().firstValue("X-SCCS-MAC").orElse("");
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                    actual.getBytes(StandardCharsets.US_ASCII))) throw new IllegalStateException();
            if (response.statusCode() != 200) throw new IllegalStateException();
            return json.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw error(HttpStatus.SERVICE_UNAVAILABLE, "Kết nối mạng bị gián đoạn. Kiểm tra khóa trước khi thử lại.");
        } catch (Exception e) {
            throw error(HttpStatus.SERVICE_UNAVAILABLE,
                "Không xác thực hoặc liên lạc được ESP32. Kiểm tra IP, Wi-Fi và khóa mạng. Kiểm tra khóa trước khi gửi lại lệnh.");
        }
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private String mac(String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.US_ASCII), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    static boolean privateIpv4(String value) {
        if (value == null || !value.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")) return false;
        String[] parts = value.split("\\.");
        int[] n = new int[4];
        for (int i = 0; i < 4; i++) {
            if (parts[i].length() > 1 && parts[i].startsWith("0")) return false;
            n[i] = Integer.parseInt(parts[i]);
            if (n[i] > 255) return false;
        }
        return n[0] == 10 || (n[0] == 172 && n[1] >= 16 && n[1] <= 31)
            || (n[0] == 192 && n[1] == 168);
    }

    private static ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
