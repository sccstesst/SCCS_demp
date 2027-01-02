package vn.sccs.fusion;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.*;

@Service
public class FusionService {
    @PersistenceContext private EntityManager em;
    private final ObjectMapper json;
    public FusionService(ObjectMapper json) { this.json = json; }

    public record Start(String sessionId, String cabinetId, Map<String,Double> references, Double tolerance, Double stableBand) {}
    public record AiInput(String eventId, Integer trackId, String cabinetId, String sessionId, String sku,
                          String action, String timestamp, Double confidence) {}
    public record EventView(String eventId, Integer trackId, String sku, String action, long occurredMs, double confidence) {}
    public record View(String sessionId, String cabinetId, boolean demo, boolean open, long createdMs,
                       Map<String,Double> references, double tolerance, double stableBand,
                       FusionCalculation.Result result, List<EventView> events, List<FusionCalculation.Sample> samples) {}

    private static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private static String text(String value, String name, int max) {
        if (value == null || value.isBlank() || value.trim().length() > max) throw bad(name + " không hợp lệ");
        return value.trim();
    }
    private static String cabinet(String s) { return text(s, "Mã tủ", 64).toLowerCase(Locale.ROOT); }
    private static String sku(String s) { return text(s, "SKU", 64).toUpperCase(Locale.ROOT); }
    private static double number(Double n, double fallback, String name) {
        if (n == null) return fallback;
        if (!Double.isFinite(n) || n <= 0 || n > 100000) throw bad(name + " không hợp lệ");
        return n;
    }
    private String encode(Map<String,Double> refs) {
        try { return json.writeValueAsString(refs); } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private Map<String,Double> refs(FusionSession s) {
        try { return json.readValue(s.referencesJson, new TypeReference<>() {}); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    private FusionSession require(String id, boolean lock) {
        FusionSession s = lock ? em.find(FusionSession.class, id, LockModeType.PESSIMISTIC_WRITE) : em.find(FusionSession.class, id);
        if (s == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiên đối chiếu");
        return s;
    }
    private FusionSession create(Start req, boolean demo, long now) {
        String id = text(req.sessionId(), "Mã phiên", 64);
        if (em.find(FusionSession.class, id) != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã phiên đã tồn tại");
        if (req.references() == null || req.references().isEmpty() || req.references().size() > 50) throw bad("Cần 1–50 SKU tham chiếu");
        Map<String,Double> refs = new TreeMap<>();
        req.references().forEach((key, value) -> {
            String k = sku(key);
            if (refs.put(k, number(value, 0, "Khối lượng")) != null || refs.get(k) <= 0) throw bad("Khối lượng hoặc SKU không hợp lệ");
        });
        String encoded = encode(refs);
        if (encoded.length() > 4000) throw bad("Danh sách SKU quá dài");
        FusionSession s = new FusionSession();
        s.id=id; s.cabinetId=cabinet(req.cabinetId()); s.demo=demo; s.open=true; s.createdMs=now;
        s.referencesJson=encoded; s.tolerance=number(req.tolerance(), 50, "Ngưỡng lệch");
        s.stableBand=number(req.stableBand(), 15, "Ngưỡng ổn định");
        em.persist(s); return s;
    }
    @Transactional public View start(Start req) { return view(create(req, false, System.currentTimeMillis())); }
    @Transactional(readOnly=true) public View get(String id) { return view(require(id, false)); }
    @Transactional(readOnly=true) public List<View> list() {
        return em.createQuery("select s from FusionSession s order by s.createdMs desc", FusionSession.class)
            .setMaxResults(30).getResultList().stream().map(this::view).toList();
    }
    @Transactional public View close(String id) { FusionSession s=require(id, true); s.open=false; return view(s); }

    @Transactional public View ingest(AiInput in) {
        String id=text(in.eventId(), "Event ID", 128), session=text(in.sessionId(), "Mã phiên", 64);
        FusionSession s=require(session, true);
        if (!s.cabinetId.equals(cabinet(in.cabinetId()))) throw bad("Mã tủ không khớp phiên");
        String product=sku(in.sku()), action=text(in.action(), "Hành động", 16).toUpperCase(Locale.ROOT);
        if (!Set.of("TAKE", "RETURN", "UNKNOWN").contains(action)) throw bad("Hành động không hợp lệ");
        if (in.confidence()==null || !Double.isFinite(in.confidence()) || in.confidence()<0 || in.confidence()>1) throw bad("Confidence không hợp lệ");
        long time;
        try { time=Instant.parse(in.timestamp()).toEpochMilli(); } catch (Exception e) { throw bad("Timestamp phải là ISO-8601 UTC"); }
        FusionAiEvent old=em.find(FusionAiEvent.class, id);
        if (old != null) {
            if (!old.sessionId.equals(session) || !old.sku.equals(product) || !old.action.equals(action) || old.occurredMs != time
                    || !Objects.equals(old.trackId,in.trackId()) || Double.compare(old.confidence,in.confidence()) != 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Event ID trùng nhưng nội dung khác");
            return view(s);
        }
        if (!s.open) throw new ResponseStatusException(HttpStatus.CONFLICT, "Phiên đối chiếu đã đóng");
        if (!s.demo && (time < s.createdMs-5000 || time > System.currentTimeMillis()+5000)) throw bad("Thời gian sự kiện ngoài phiên");
        FusionAiEvent e=new FusionAiEvent(); e.id=id; e.sessionId=session; e.trackId=in.trackId(); e.sku=product;
        e.action=action; e.occurredMs=time; e.confidence=in.confidence(); em.persist(e); em.flush();
        return view(s);
    }

    /** Samples only fresh calibrated readings from the existing telemetry snapshot. */
    @Transactional public void sample(String cabinetId, String receivedAt, Double grams) {
        if (grams==null || !Double.isFinite(grams) || receivedAt==null || cabinetId==null) return;
        long time;
        try { time=Instant.parse(receivedAt).toEpochMilli(); } catch (Exception e) { return; }
        for (FusionSession s : em.createQuery("select s from FusionSession s where s.open=true and s.demo=false and s.cabinetId=:cab", FusionSession.class)
                .setParameter("cab", cabinetId.toLowerCase(Locale.ROOT)).getResultList()) {
            if (time < s.createdMs) continue;
            long count=em.createQuery("select count(w) from FusionWeightSample w where w.sessionId=:id and w.observedMs=:time", Long.class)
                .setParameter("id", s.id).setParameter("time", time).getSingleResult();
            if (count == 0) addSample(s.id, time, grams);
        }
    }
    private void addSample(String id, long time, double grams) {
        FusionWeightSample w=new FusionWeightSample(); w.sessionId=id; w.observedMs=time; w.grams=grams; em.persist(w);
    }
    @Transactional public View demo(String scenario) {
        if (!Set.of("match", "mismatch", "return").contains(scenario)) throw bad("Kịch bản demo không hợp lệ");
        long now=System.currentTimeMillis(); String id="DEMO-"+UUID.randomUUID();
        FusionSession s=create(new Start(id, "cabinet-001", Map.of("COCA",350.0,"STING",340.0), 50.0, 15.0), true, now-10000);
        for (int i=0;i<3;i++) addSample(id,now-8000+i*500,3500+i);
        FusionAiEvent e=new FusionAiEvent(); e.id=UUID.randomUUID().toString(); e.sessionId=id; e.trackId=1;
        e.sku="COCA"; e.action="TAKE"; e.occurredMs=now-4000; e.confidence=0.95; em.persist(e);
        if (scenario.equals("return")) {
            FusionAiEvent returned=new FusionAiEvent(); returned.id=UUID.randomUUID().toString(); returned.sessionId=id;
            returned.trackId=1; returned.sku="COCA"; returned.action="RETURN"; returned.occurredMs=now-3000;
            returned.confidence=0.95; em.persist(returned);
        }
        double finalWeight=scenario.equals("mismatch") ? 2800 : scenario.equals("return") ? 3500 : 3150;
        for (int i=0;i<3;i++) addSample(id,now-2000+i*500,finalWeight+i);
        em.flush(); return view(s);
    }
    private View view(FusionSession s) {
        List<FusionAiEvent> events=em.createQuery("select e from FusionAiEvent e where e.sessionId=:id order by e.occurredMs, e.id", FusionAiEvent.class)
            .setParameter("id",s.id).setMaxResults(5000).getResultList();
        List<FusionWeightSample> weights=em.createQuery("select w from FusionWeightSample w where w.sessionId=:id order by w.observedMs desc", FusionWeightSample.class)
            .setParameter("id",s.id).setMaxResults(10000).getResultList();
        var samples=weights.stream().map(w -> new FusionCalculation.Sample(w.observedMs,w.grams)).sorted(Comparator.comparingLong(FusionCalculation.Sample::time)).toList();
        var calculated=FusionCalculation.evaluate(events.stream().map(e -> new FusionCalculation.Event(e.sku,e.action,e.occurredMs,e.confidence)).toList(), samples, refs(s), s.tolerance,s.stableBand,System.currentTimeMillis());
        return new View(s.id,s.cabinetId,s.demo,s.open,s.createdMs,refs(s),s.tolerance,s.stableBand,calculated,
            events.stream().map(e -> new EventView(e.id,e.trackId,e.sku,e.action,e.occurredMs,e.confidence)).toList(),
            samples.subList(Math.max(0,samples.size()-120),samples.size()));
    }
}
