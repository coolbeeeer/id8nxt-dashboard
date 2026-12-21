# Service usage dashboard: what needs attention today

One page for an operations lead with ten minutes each morning, built from
30 days of usage data for 8 services (1 to 30 Oct 2026).

Stack: Spring Boot (Java 21) for the API, React + Vite for the page.
No database, the data is the JSON file they gave us.

## Run it

```
./run.sh
```

That builds the React app, copies it into Spring Boot, and starts the
backend. Then open http://localhost:8080.

If you want the two parts separately while working on it:

```
cd backend && mvn spring-boot:run     # API on :8080
cd frontend && npm install && npm run dev   # page on :5173, proxies /api
```

Tests: `cd backend && mvn test`

## What it shows

- Three numbers that actually help decide something: total requests,
  error rate, median p95, plus total cost.
- Filter by service, date range, and search.
- A per-service table and a daily error-rate chart.
- The page points out on its own that **search is getting worse**:
  error rate 0.84% to 2.7%, median p95 264 ms to 1,102 ms in the last
  7 days (26 to 30 Oct). That is the next step for today.
- A data-quality list on the page, so you can see every fix I made.

## The data had rough edges. What I did

The raw file (`data/service-usage.json`, also copied into
`backend/src/main/resources/`) is not edited. All cleaning is in
`DataService.java` and every issue is listed on `/api/quality` and on
the page.

1. **Duplicate, 12 Oct payments-api.** Same row twice. Dropped one copy.
2. **Case variant, 19 Oct "Payments-API".** Lower-casing alone would
   make a ninth service and double-count payments. That row
   (588,035 requests, p95 46 ms, $147.03) is web-gateway's shape, and
   web-gateway has no row that day, so I reassigned it to web-gateway
   and flagged it.
3. **Missing p95, 5 Oct media-resize and 15 Oct auth-api.** Rows kept
   for requests, errors and cost, left out of p95 medians.
4. **Negative cost, 9 Oct search, -$130.28.** Cost excluded from
   totals, requests and errors kept.

After cleaning: 240 rows, 8 services, 30 days, 44,817,354 requests,
$16,860.28 in cost (negative cost excluded). The reassigned 19 Oct row
also fills the one gap, so no service is missing a day after cleaning.

## API

- `GET /api/meta` - services and date range
- `GET /api/summary?service=&from=&to=&q=` - totals plus alerts
- `GET /api/daily?...` - one row per day
- `GET /api/services?...` - one row per service
- `GET /api/quality` - every data issue found and what was done

## How I built it

I used an AI coding agent for the scaffolding and the first draft, then
went through it myself: checked the search trend against the raw file
by hand, wrote the cleaning rules after actually looking at the odd
rows, and ran the tests and the live endpoints before calling it done.
The agent saved time on boilerplate, the decisions in the data section
above are mine.

## What I would change with more time

Add cost per request per service. Search and reports cost far more per
request than web-gateway, and that would change which service to look
at second. Right now cost is only a total and per-service.
