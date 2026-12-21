package com.kulbir.dashboard;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

@Service
public class DataService {

    private final List<UsageRow> rows;
    private final List<String> issues = new ArrayList<>();
    private final List<String> dates = new ArrayList<>();
    private final List<String> services = new ArrayList<>();

    public DataService() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        mapper.setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        List<UsageRow> raw;
        try (InputStream in = new ClassPathResource("service-usage.json").getInputStream()) {
            raw = mapper.readValue(in, new TypeReference<>() {});
        }
        this.rows = clean(raw);

        TreeSet<String> d = new TreeSet<>();
        TreeSet<String> s = new TreeSet<>();
        for (UsageRow r : rows) {
            d.add(r.date());
            s.add(r.service());
        }
        dates.addAll(d);
        services.addAll(s);

        // a service with no row on a date in the range: note it, don't fake a zero
        for (String service : services) {
            Set<String> have = new HashSet<>();
            for (UsageRow r : rows) if (r.service().equals(service)) have.add(r.date());
            for (String date : dates) {
                if (!have.contains(date)) {
                    issues.add(date + " " + service + ": missing day, no row in the file, treated as no data not zero");
                }
            }
        }
    }

    // the raw file is never edited, all of this happens in memory
    List<UsageRow> clean(List<UsageRow> raw) {
        List<UsageRow> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (UsageRow row : raw) {
            // exact duplicate: 12 Oct payments-api appears twice
            String key = row.date() + "|" + row.service() + "|" + row.requests() + "|" + row.errors()
                    + "|" + row.p95Ms() + "|" + row.costUsd();
            if (!seen.add(key)) {
                issues.add(row.date() + " " + row.service() + ": duplicate row, dropped one copy");
                continue;
            }

            String service = row.service().toLowerCase();
            String date = row.date();
            Integer p95 = row.p95Ms();
            Double cost = row.costUsd();

            // 19 Oct "Payments-API" is really web-gateway: 588,035 requests,
            // p95 46ms, $147.03, and web-gateway has no row that day.
            // lower-casing alone would double-count payments, so reassign it.
            if (date.equals("2026-10-19") && row.service().equals("Payments-API")) {
                service = "web-gateway";
                issues.add(date + " Payments-API: mislabelled row, reassigned to web-gateway");
            }
            if (p95 == null) {
                issues.add(date + " " + service + ": p95 missing, row kept, left out of p95 medians");
            }
            if (cost != null && cost < 0) {
                issues.add(date + " " + service + ": cost " + cost + " is negative, excluded from cost totals");
                cost = null;
            }
            out.add(new UsageRow(date, service, row.region(), row.requests(), row.errors(), p95, cost));
        }
        return out;
    }

    public List<UsageRow> all() { return rows; }
    public List<String> issues() { return issues; }
    public List<String> dates() { return dates; }
    public List<String> services() { return services; }

    public List<UsageRow> filtered(String service, String from, String to, String q) {
        List<UsageRow> out = new ArrayList<>();
        for (UsageRow r : rows) {
            if (service != null && !service.equals("all") && !r.service().equals(service)) continue;
            if (from != null && !from.isBlank() && r.date().compareTo(from) < 0) continue;
            if (to != null && !to.isBlank() && r.date().compareTo(to) > 0) continue;
            if (q != null && !q.isBlank() && !r.service().contains(q.toLowerCase())) continue;
            out.add(r);
        }
        return out;
    }

    static double median(List<Integer> values) {
        if (values.isEmpty()) return 0;
        List<Integer> sorted = new ArrayList<>(values);
        sorted.sort(Integer::compareTo);
        int mid = sorted.size() / 2;
        if (sorted.size() % 2 == 1) return sorted.get(mid);
        return (sorted.get(mid - 1) + sorted.get(mid)) / 2.0;
    }
}
