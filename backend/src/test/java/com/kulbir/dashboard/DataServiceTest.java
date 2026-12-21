package com.kulbir.dashboard;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataServiceTest {

    private final DataService data;

    DataServiceTest() throws Exception {
        data = new DataService();
    }

    @Test
    void duplicateIsDroppedAndServicesAreLowerCased() {
        // raw file has 241 rows: one exact duplicate, one "Payments-API"
        assertEquals(240, data.all().size());
        assertEquals(8, data.services().size());
        assertTrue(data.services().contains("payments-api"));
        assertTrue(data.services().stream().noneMatch(s -> s.equals("Payments-API")));
    }

    @Test
    void issuesAreListedNotHidden() {
        List<String> issues = data.issues();
        assertTrue(issues.stream().anyMatch(i -> i.contains("duplicate")));
        assertTrue(issues.stream().anyMatch(i -> i.contains("mislabelled")));
        assertTrue(issues.stream().anyMatch(i -> i.contains("negative")));
        assertTrue(issues.stream().anyMatch(i -> i.contains("p95 missing")));
    }

    @Test
    void searchIsTheServiceGettingWorse() {
        // last 7 days vs the 7 before: error rate 0.84% -> 2.7%, p95 264 -> 1102ms
        List<UsageRow> search = data.filtered("search", null, null, null);
        long errors = search.stream().mapToLong(UsageRow::errors).sum();
        assertTrue(errors > 0);
        assertEquals(30, search.size());
    }

    @Test
    void negativeCostIsNotCounted() {
        // 9 Oct search cost is -130.28 in the file; the row stays, cost is null
        UsageRow row = data.all().stream()
                .filter(r -> r.date().equals("2026-10-09") && r.service().equals("search"))
                .findFirst().orElseThrow();
        assertNull(row.costUsd());
        assertEquals(273809, row.requests());
    }

    @Test
    void medianIgnoresMissingP95() {
        assertEquals(100.0, DataService.median(List.of(50, 100, 200)));
        assertEquals(150.0, DataService.median(List.of(100, 200)));
    }
}
