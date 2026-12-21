package com.kulbir.dashboard;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
public class DashboardController {

    private final DataService data;

    public DashboardController(DataService data) {
        this.data = data;
    }

    @GetMapping("/api/meta")
    public Map<String, Object> meta() {
        Map<String, Object> out = new HashMap<>();
        out.put("services", data.services());
        out.put("from", data.dates().get(0));
        out.put("to", data.dates().get(data.dates().size() - 1));
        out.put("days", data.dates().size());
        return out;
    }

    @GetMapping("/api/quality")
    public Map<String, Object> quality() {
        Map<String, Object> out = new HashMap<>();
        out.put("issues", data.issues());
        out.put("totalRows", data.all().size());
        return out;
    }

    @GetMapping("/api/summary")
    public Map<String, Object> summary(
            @RequestParam(required = false) String service,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String q) {
        List<UsageRow> rows = data.filtered(service, from, to, q);
        Map<String, Object> out = totals(rows);
        out.put("alerts", alerts(rows));
        return out;
    }

    @GetMapping("/api/services")
    public List<Map<String, Object>> perService(
            @RequestParam(required = false) String service,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String q) {
        List<UsageRow> rows = data.filtered(service, from, to, q);
        Map<String, List<UsageRow>> byService = new LinkedHashMap<>();
        for (UsageRow r : rows) byService.computeIfAbsent(r.service(), k -> new ArrayList<>()).add(r);

        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, List<UsageRow>> e : byService.entrySet()) {
            Map<String, Object> row = totals(e.getValue());
            row.put("service", e.getKey());
            out.add(row);
        }
        out.sort((a, b) -> Long.compare((long) b.get("requests"), (long) a.get("requests")));
        return out;
    }

    @GetMapping("/api/daily")
    public List<Map<String, Object>> daily(
            @RequestParam(required = false) String service,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) String q) {
        List<UsageRow> rows = data.filtered(service, from, to, q);
        Map<String, List<UsageRow>> byDay = new LinkedHashMap<>();
        for (UsageRow r : rows) byDay.computeIfAbsent(r.date(), k -> new ArrayList<>()).add(r);

        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, List<UsageRow>> e : byDay.entrySet()) {
            Map<String, Object> row = totals(e.getValue());
            row.put("date", e.getKey());
            out.add(row);
        }
        return out;
    }

    private Map<String, Object> totals(List<UsageRow> rows) {
        long requests = 0, errors = 0;
        double cost = 0;
        List<Integer> p95s = new ArrayList<>();
        for (UsageRow r : rows) {
            requests += r.requests();
            errors += r.errors();
            if (r.costUsd() != null) cost += r.costUsd();
            if (r.p95Ms() != null) p95s.add(r.p95Ms());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("requests", requests);
        out.put("errors", errors);
        out.put("errorRate", requests == 0 ? 0 : (double) errors / requests);
        out.put("costUsd", Math.round(cost * 100.0) / 100.0);
        out.put("p95MedianMs", p95s.isEmpty() ? null : DataService.median(p95s));
        out.put("rows", rows.size());
        return out;
    }

    // getting worse = error rate up at least 0.5 points AND median p95 up
    // at least 100ms, last 7 days vs the 7 before that. keeps it to real
    // regressions instead of flagging every small wobble.
    private List<Map<String, Object>> alerts(List<UsageRow> rows) {
        List<String> dates = new ArrayList<>();
        for (UsageRow r : rows) if (!dates.contains(r.date())) dates.add(r.date());
        dates.sort(String::compareTo);
        if (dates.size() < 14) return List.of();

        List<String> last = dates.subList(dates.size() - 7, dates.size());
        List<String> prev = dates.subList(dates.size() - 14, dates.size() - 7);

        List<Map<String, Object>> out = new ArrayList<>();
        for (String service : data.services()) {
            List<UsageRow> a = new ArrayList<>();
            List<UsageRow> b = new ArrayList<>();
            for (UsageRow r : rows) {
                if (!r.service().equals(service)) continue;
                if (prev.contains(r.date())) a.add(r);
                if (last.contains(r.date())) b.add(r);
            }
            if (a.isEmpty() || b.isEmpty()) continue;
            Map<String, Object> ta = totals(a);
            Map<String, Object> tb = totals(b);
            if (ta.get("p95MedianMs") == null || tb.get("p95MedianMs") == null) continue;
            double errDelta = ((double) tb.get("errorRate") - (double) ta.get("errorRate")) * 100;
            double p95Delta = (double) tb.get("p95MedianMs") - (double) ta.get("p95MedianMs");
            if (errDelta >= 0.5 && p95Delta >= 100) {
                Map<String, Object> alert = new LinkedHashMap<>();
                alert.put("service", service);
                alert.put("message", service + " is getting worse: error rate "
                        + String.format("%.2f", (double) ta.get("errorRate") * 100) + "% to "
                        + String.format("%.2f", (double) tb.get("errorRate") * 100) + "% and median p95 "
                        + ta.get("p95MedianMs") + " ms to " + tb.get("p95MedianMs") + " ms in the last 7 days.");
                out.add(alert);
            }
        }
        return out;
    }
}
