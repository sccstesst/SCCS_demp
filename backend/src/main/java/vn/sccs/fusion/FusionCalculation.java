package vn.sccs.fusion;

import java.util.*;

/** Weight is aggregate evidence, never a SKU detector. */
public final class FusionCalculation {
    private FusionCalculation() {}
    public record Event(String sku, String action, long time, double confidence) {}
    public record Sample(long time, double grams) {}
    public record Group(long start, long end, Map<String,Integer> actions, String status, String reason,
                        Double expectedDelta, Double measuredDelta, Double deviation, Double before, Double after) {}
    public record Result(String status, String reason, Map<String,Integer> basket, Double expectedDelta,
                         Double measuredDelta, Double deviation, Double before, Double after, List<Group> groups) {}

    public static Result evaluate(List<Event> input, List<Sample> samples, Map<String,Double> refs,
                                  double tolerance, double stableBand) {
        long now = Math.max(input.stream().mapToLong(Event::time).max().orElse(0), samples.stream().mapToLong(Sample::time).max().orElse(0));
        return evaluate(input,samples,refs,tolerance,stableBand,now);
    }

    public static Result evaluate(List<Event> input, List<Sample> samples, Map<String,Double> refs,
                                  double tolerance, double stableBand, long now) {
        List<Event> events = input.stream().sorted(Comparator.comparingLong(Event::time)).toList();
        Map<String,Integer> basket = new TreeMap<>();
        double expected = 0;
        String problem = null;
        for (Event event : events) {
            Double mass = refs.get(event.sku());
            if (mass == null) { problem = "Thiếu khối lượng tham chiếu cho " + event.sku(); continue; }
            if (event.confidence() < 0.55) problem = "Có sự kiện AI độ tin cậy thấp";
            if (event.action().equals("TAKE")) { basket.merge(event.sku(), 1, Integer::sum); expected -= mass; }
            else if (event.action().equals("RETURN")) {
                if (basket.getOrDefault(event.sku(), 0) <= 0) problem = "Có RETURN chưa ghép được với TAKE";
                basket.merge(event.sku(), -1, Integer::sum); expected += mass;
            } else problem = "Có hành động chưa xác định";
        }
        basket.values().removeIf(n -> n == 0);
        if (events.isEmpty()) return new Result("WAITING_AI", "Chưa có sự kiện AI", basket, null, null, null, null, null,List.of());
        List<Sample> ordered = samples.stream().sorted(Comparator.comparingLong(Sample::time)).toList();
        List<List<Event>> batches=new ArrayList<>();
        for (Event e : events) {
            if (batches.isEmpty() || e.time()-batches.getLast().getLast().time()>2500) batches.add(new ArrayList<>());
            batches.getLast().add(e);
        }
        List<Group> groups=new ArrayList<>();
        for (int i=0;i<batches.size();i++) {
            List<Event> batch=batches.get(i);
            long start=batch.getFirst().time(), end=batch.getLast().time();
            long lower=i==0 ? start-10000 : Math.max(start-10000,batches.get(i-1).getLast().time()+1000);
            long upper=i+1==batches.size() ? end+10000 : Math.min(end+10000,batches.get(i+1).getFirst().time()-500);
            Double before=windowStable(ordered,lower,start-500,stableBand,true);
            Double after=windowStable(ordered,end+1000,upper,stableBand,false);
            Map<String,Integer> actions=new TreeMap<>(); double target=0; boolean valid=true;
            for (Event e : batch) {
                Double mass=refs.get(e.sku());
                int sign=e.action().equals("TAKE") ? 1 : e.action().equals("RETURN") ? -1 : 0;
                if (mass==null || sign==0 || e.confidence()<0.55) { valid=false; continue; }
                actions.merge(e.sku(),sign,Integer::sum); target-=sign*mass;
            }
            String status, reason; Double measured=null, deviation=null;
            if (!valid) { status="NEEDS_REVIEW"; reason="Thiếu SKU tham chiếu hoặc AI chưa đủ tin cậy"; }
            else if (before==null || after==null) {
                status=now-end>15000 ? "NO_SCALE_DATA" : "WAITING_WEIGHT";
                reason=status.equals("NO_SCALE_DATA") ? "Không tìm đủ mẫu cân ổn định gần hành động" : "Đang chờ cân ổn định";
            } else {
                measured=after-before; deviation=Math.abs(measured-target);
                status=deviation<=tolerance ? "MATCHED" : "NEEDS_REVIEW";
                reason=status.equals("MATCHED") ? "Khối lượng nhóm phù hợp" : "Khối lượng nhóm lệch quá ngưỡng";
            }
            groups.add(new Group(start,end,actions,status,reason,valid?target:null,measured,deviation,before,after));
        }
        String status=problem!=null || groups.stream().anyMatch(g -> g.status().equals("NEEDS_REVIEW")) ? "NEEDS_REVIEW" :
            groups.stream().anyMatch(g -> g.status().equals("NO_SCALE_DATA")) ? "NO_SCALE_DATA" :
            groups.stream().anyMatch(g -> g.status().equals("WAITING_WEIGHT")) ? "WAITING_WEIGHT" : "MATCHED";
        Group first=groups.getFirst(), last=groups.getLast();
        Double before=first.before(), after=last.after();
        Double measured=before==null || after==null ? null : after-before;
        Double deviation=measured==null ? null : Math.abs(measured-expected);
        String reason=problem!=null ? problem : switch(status) {
            case "MATCHED" -> "Các nhóm hành động có khối lượng phù hợp";
            case "NEEDS_REVIEW" -> "Có nhóm hành động cần kiểm tra";
            case "NO_SCALE_DATA" -> "Thiếu dữ liệu cân ổn định gần hành động";
            default -> "Đang chờ cân ổn định";
        };
        return new Result(status,reason,basket,expected,measured,deviation,before,after,List.copyOf(groups));
    }

    private static Double windowStable(List<Sample> samples, long from, long to, double band, boolean latest) {
        List<Sample> window=samples.stream().filter(s -> s.time()>=from && s.time()<=to).toList();
        if (latest) {
            for (int i=window.size();i>=3;i--) {
                List<Sample> triple=window.subList(i-3,i);
                if (triple.getLast().time()-triple.getFirst().time()>2500) continue;
                Double value=stable(triple,band); if (value!=null) return value;
            }
        } else {
            for (int i=3;i<=window.size();i++) {
                List<Sample> triple=window.subList(i-3,i);
                if (triple.getLast().time()-triple.getFirst().time()>2500) continue;
                Double value=stable(triple,band); if (value!=null) return value;
            }
        }
        return null;
    }

    private static Double stable(List<Sample> samples, double band) {
        if (samples.size() < 3) return null;
        List<Sample> tail = samples.subList(samples.size()-3, samples.size());
        double min = tail.stream().mapToDouble(Sample::grams).min().orElseThrow();
        double max = tail.stream().mapToDouble(Sample::grams).max().orElseThrow();
        if (max-min > band) return null;
        return tail.stream().mapToDouble(Sample::grams).average().orElseThrow();
    }

}
