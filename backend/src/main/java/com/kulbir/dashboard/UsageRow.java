package com.kulbir.dashboard;

// One row from service-usage.json. p95 and cost are boxed on purpose:
// the file has a couple of nulls and one negative cost, and I wanted
// those to stay visible instead of blowing up the parse.
public record UsageRow(
        String date,
        String service,
        String region,
        long requests,
        long errors,
        Integer p95Ms,
        Double costUsd
) {}
