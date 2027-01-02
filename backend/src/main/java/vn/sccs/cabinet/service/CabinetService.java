package vn.sccs.cabinet.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import vn.sccs.cabinet.entity.*;
import vn.sccs.cabinet.repo.*;
import vn.sccs.cabinetdemo.MqttCabinetService;

@Service
public class CabinetService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final CabinetRepository cabinets;
    private final LocationRepository locations;
    private final CabinetAccessSessionRepository sessions;
    private final String publicBaseUrl;
    private final ObjectProvider<MqttCabinetService> mqtt;

    public CabinetService(CabinetRepository cabinets, LocationRepository locations,
            CabinetAccessSessionRepository sessions, ObjectProvider<MqttCabinetService> mqtt,
            @Value("${sccs.public-base-url:http://localhost:5173}") String publicBaseUrl) {
        this.cabinets = cabinets;
        this.locations = locations;
        this.sessions = sessions;
        this.mqtt = mqtt;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
    }

    public record LocationRequest(String code, String name, String building, String floor, String room) {}
    public record CabinetRequest(String code, String name, Long locationId) {}
    public record CabinetUpdateRequest(String name, Long locationId) {}
    public record LocationView(Long id, String code, String name, String building, String floor, String room) {}
    public record CabinetView(Long id, String code, String name, String status, LocationView location,
                              String qrUrl, boolean hasActiveSession, String deviceId, boolean deviceOnline) {}
    public record PublicCabinetView(Long id, String code, String name, String status,
                                    LocationView location, boolean hasActiveSession, boolean deviceOnline) {}

    @Transactional(readOnly = true)
    public List<LocationView> locations() {
        return locations.findAllByOrderByCodeAsc().stream().map(this::view).toList();
    }

    @Transactional
    public LocationView createLocation(LocationRequest request) {
        String code = required(request.code(), "Location code").toUpperCase(Locale.ROOT);
        if (locations.existsByCode(code)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Location code đã tồn tại.");
        Location saved = locations.save(new Location(code, required(request.name(), "Tên vị trí"),
                required(request.building(), "Tòa nhà"), blankToNull(request.floor()), blankToNull(request.room())));
        return view(saved);
    }

    @Transactional
    public LocationView updateLocation(Long locationId, LocationRequest request) {
        Location location = locations.findById(locationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vị trí."));
        if (!location.getCode().equalsIgnoreCase(required(request.code(), "Location code")))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã vị trí không được đổi sau khi đã tạo.");
        location.update(required(request.name(), "Tên vị trí"), required(request.building(), "Tòa nhà"),
                blankToNull(request.floor()), blankToNull(request.room()));
        return view(location);
    }

    @Transactional(readOnly = true)
    public List<CabinetView> listCabinets() {
        return cabinets.findAllByOrderByCodeAsc().stream().map(this::view).toList();
    }

    @Transactional
    public CabinetView createCabinet(CabinetRequest request) {
        if (request == null || request.locationId() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hãy chọn vị trí cho tủ.");
        String code = required(request.code(), "Cabinet code").toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9][A-Z0-9-]{0,59}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã tủ chỉ gồm chữ, số và dấu gạch ngang (tối đa 60 ký tự).");
        if (cabinets.existsByCode(code)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cabinet code đã tồn tại.");
        Location location = locations.findById(request.locationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vị trí."));
        Cabinet saved = cabinets.saveAndFlush(new Cabinet(code, required(request.name(), "Tên tủ"), newQrToken(), location));
        return view(saved);
    }

    @Transactional
    public CabinetView updateCabinet(Long cabinetId, CabinetUpdateRequest request) {
        if (request == null || request.locationId() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Hãy chọn vị trí cho tủ.");
        Cabinet cabinet = cabinets.findById(cabinetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tủ."));
        Location location = locations.findById(request.locationId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vị trí."));
        cabinet.update(required(request.name(), "Tên tủ"), location);
        return view(cabinet);
    }

    @Transactional(readOnly = true)
    public PublicCabinetView resolveQr(String qrToken) {
        Cabinet cabinet = cabinets.findByQrToken(qrToken)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "QR không hợp lệ hoặc tủ không tồn tại."));
        return new PublicCabinetView(cabinet.getId(), cabinet.getCode(), cabinet.getName(), cabinet.getStatus().name(),
                view(cabinet.getLocation()), sessions.existsById(cabinet.getId()), online(cabinet));
    }

    @Transactional(readOnly = true)
    public String qrSvg(Long cabinetId) {
        Cabinet cabinet = cabinets.findById(cabinetId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy tủ."));
        String target = publicBaseUrl + "/cabinet.html?qr=" + cabinet.getQrToken();
        try {
            BitMatrix matrix = new QRCodeWriter().encode(target, BarcodeFormat.QR_CODE, 320, 320,
                    Map.of(EncodeHintType.MARGIN, 2, EncodeHintType.CHARACTER_SET, StandardCharsets.UTF_8.name()));
            StringBuilder svg = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ")
                    .append(matrix.getWidth()).append(' ').append(matrix.getHeight())
                    .append("\" role=\"img\" aria-label=\"SCCS cabinet QR\"><rect width=\"100%\" height=\"100%\" fill=\"white\"/><path fill=\"black\" d=\"");
            for (int y = 0; y < matrix.getHeight(); y++) {
                int x = 0;
                while (x < matrix.getWidth()) {
                    if (!matrix.get(x, y)) { x++; continue; }
                    int start = x++;
                    while (x < matrix.getWidth() && matrix.get(x, y)) x++;
                    int width = x - start;
                    svg.append('M').append(start).append(' ').append(y)
                            .append('h').append(width).append("v1h-").append(width).append('z');
                }
            }
            return svg.append("\"/></svg>").toString();
        } catch (WriterException e) {
            throw new IllegalStateException("Không tạo được QR cho tủ.", e);
        }
    }

    private CabinetView view(Cabinet cabinet) {
        return new CabinetView(cabinet.getId(), cabinet.getCode(), cabinet.getName(), cabinet.getStatus().name(),
                view(cabinet.getLocation()), publicBaseUrl + "/cabinet.html?qr=" + cabinet.getQrToken(),
                sessions.existsById(cabinet.getId()), CabinetAccessService.deviceId(cabinet), online(cabinet));
    }
    private boolean online(Cabinet cabinet) {
        MqttCabinetService service=mqtt.getIfAvailable();
        return service!=null && service.deviceAvailable(CabinetAccessService.deviceId(cabinet));
    }
    private LocationView view(Location location) {
        return new LocationView(location.getId(), location.getCode(), location.getName(), location.getBuilding(),
                location.getFloor(), location.getRoom());
    }
    private static String newQrToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    private static String required(String value, String label) {
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + " không được để trống.");
        return value.trim();
    }
    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
