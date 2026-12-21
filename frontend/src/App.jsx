import { useEffect, useMemo, useState } from 'react'

const fmt = (n) => Number(n).toLocaleString('en-US')

function badgeFor(rate) {
  if (rate >= 0.01) return <span className="badge bad">Needs attention</span>
  if (rate >= 0.005) return <span className="badge warn">Watch</span>
  return <span className="badge ok">Healthy</span>
}

export default function App() {
  const [meta, setMeta] = useState(null)
  const [summary, setSummary] = useState(null)
  const [services, setServices] = useState([])
  const [daily, setDaily] = useState([])
  const [quality, setQuality] = useState([])
  const [service, setService] = useState('all')
  const [from, setFrom] = useState('2026-10-01')
  const [to, setTo] = useState('2026-10-30')
  const [q, setQ] = useState('')
  const [error, setError] = useState('')

  useEffect(() => {
    fetch('/api/meta').then(r => r.json()).then(setMeta).catch(() => setError('Could not load the dashboard. Is the backend running?'))
    fetch('/api/quality').then(r => r.json()).then(d => setQuality(d.issues))
  }, [])

  useEffect(() => {
    const params = new URLSearchParams()
    if (service !== 'all') params.set('service', service)
    if (from) params.set('from', from)
    if (to) params.set('to', to)
    if (q.trim()) params.set('q', q.trim())
    const qs = params.toString()
    fetch('/api/summary?' + qs).then(r => r.json()).then(setSummary)
    fetch('/api/services?' + qs).then(r => r.json()).then(setServices)
    fetch('/api/daily?' + qs).then(r => r.json()).then(setDaily)
  }, [service, from, to, q])

  // SVG chart geometry, computed from the daily data
  const chart = useMemo(() => {
    const W = 960, H = 260, padL = 48, padB = 28, padT = 12
    const max = Math.max(...daily.map(d => d.errorRate), 0.001) * 1.15
    const x = (i) => padL + (i * (W - padL - 12)) / Math.max(daily.length - 1, 1)
    const y = (v) => H - padB - (v / max) * (H - padB - padT)
    const points = daily.map((d, i) => `${x(i)},${y(d.errorRate)}`).join(' ')
    const area = `${padL},${H - padB} ` + points + ` ${x(daily.length - 1)},${H - padB}`
    return { W, H, max, x, y, points, area }
  }, [daily])

  if (error) return <main><p>{error}</p></main>
  if (!meta || !summary) return <main><p>Loading…</p></main>

  const worst = services.length ? services.reduce((a, b) => (a.errorRate > b.errorRate ? a : b)) : null

  return (
    <main>
      <header className="topbar">
        <div>
          <p className="eyebrow">Operations · 30 days</p>
          <h1>Service usage: what needs attention today</h1>
          <p className="sub">{meta.from} to {meta.to} · {meta.services.length} services · Built for a ten-minute morning check.</p>
        </div>
        <div className="pill">Worst error rate: <strong>{worst ? worst.service + ' ' + (worst.errorRate * 100).toFixed(2) + '%' : '-'}</strong></div>
      </header>

      {summary.alerts.length > 0 && (
        <div className="alert">
          <span className="dot" />
          <div>
            <strong>Start here: search is getting worse</strong>
            <p>{summary.alerts.map(a => a.message).join(' ')}</p>
          </div>
        </div>
      )}

      <div className="cards">
        <div className="card"><span>Total requests</span><strong>{fmt(summary.requests)}</strong><small>Across {summary.rows} service-days</small></div>
        <div className="card"><span>Error rate</span><strong>{(summary.errorRate * 100).toFixed(2)}%</strong><small>{fmt(summary.errors)} errors in total</small></div>
        <div className="card"><span>Median p95</span><strong>{summary.p95MedianMs === null ? 'No data' : summary.p95MedianMs + ' ms'}</strong><small>Median across days, not the slowest day</small></div>
        <div className="card"><span>Total cost</span><strong>${fmt(summary.costUsd)}</strong><small>Negative cost row excluded, see below</small></div>
      </div>

      <div className="controls">
        <label>Service
          <select value={service} onChange={e => setService(e.target.value)}>
            <option value="all">All services</option>
            {meta.services.map(s => <option key={s} value={s}>{s}</option>)}
          </select>
        </label>
        <label>From <input type="date" value={from} min="2026-10-01" max="2026-10-30" onChange={e => setFrom(e.target.value)} /></label>
        <label>To <input type="date" value={to} min="2026-10-01" max="2026-10-30" onChange={e => setTo(e.target.value)} /></label>
        <label>Search <input type="search" value={q} placeholder="e.g. search" onChange={e => setQ(e.target.value)} /></label>
        <button onClick={() => { setService('all'); setFrom('2026-10-01'); setTo('2026-10-30'); setQ('') }}>Reset filters</button>
      </div>

      <section className="panel">
        <h2>Per service</h2>
        <p className="hint">Sorted by requests. The bar under each error rate is that service against the worst one on the page.</p>
        <table>
          <thead><tr><th>Service</th><th>Requests</th><th>Errors</th><th>Error rate</th><th>Median p95</th><th>Cost</th></tr></thead>
          <tbody>
            {services.map(s => {
              const maxRate = Math.max(...services.map(x => x.errorRate), 0.001)
              return (
                <tr key={s.service}>
                  <td><strong>{s.service}</strong>{badgeFor(s.errorRate)}</td>
                  <td>{fmt(s.requests)}</td>
                  <td>{fmt(s.errors)}</td>
                  <td>
                    {(s.errorRate * 100).toFixed(2)}%
                    <div className="ratebar"><i className={s.errorRate >= 0.01 ? 'hot' : ''} style={{ width: Math.round((s.errorRate / maxRate) * 100) + '%' }} /></div>
                  </td>
                  <td>{s.p95MedianMs === null ? '-' : s.p95MedianMs + ' ms'}</td>
                  <td>${fmt(s.costUsd)}</td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </section>

      <section className="panel">
        <h2>Daily error rate</h2>
        <p className="hint">One point per day. The last five days climb steeply, that is search degrading from 26 Oct onwards, not a one-day spike.</p>
        <div className="chart-wrap">
          <svg className="chart-svg" viewBox={`0 0 ${chart.W} ${chart.H}`} role="img" aria-label="Daily error rate chart">
            {[0, 0.25, 0.5, 0.75, 1].map(f => (
              <g key={f}>
                <line x1="48" x2={chart.W - 12} y1={chart.y(chart.max * f)} y2={chart.y(chart.max * f)} stroke="#e2e8f0" />
                <text x="40" y={chart.y(chart.max * f) + 4} textAnchor="end" fontSize="11" fill="#64748b">{(chart.max * f * 100).toFixed(1)}%</text>
              </g>
            ))}
            <polygon points={chart.area} fill="#eef2ff" />
            <polyline points={chart.points} fill="none" stroke="#4f46e5" strokeWidth="2.5" strokeLinejoin="round" strokeLinecap="round" />
            {daily.map((d, i) => (
              <circle key={d.date} cx={chart.x(i)} cy={chart.y(d.errorRate)} r={i >= daily.length - 5 ? 4.5 : 3} fill={i >= daily.length - 5 ? '#dc2626' : '#4f46e5'}>
                <title>{d.date}: {(d.errorRate * 100).toFixed(2)}% errors, {fmt(d.requests)} requests</title>
              </circle>
            ))}
            {daily.filter((_, i) => i % 5 === 0 || i === daily.length - 1).map((d, j) => {
              const i = daily.indexOf(d)
              return <text key={d.date} x={chart.x(i)} y={chart.H - 8} textAnchor="middle" fontSize="11" fill="#64748b">{d.date.slice(5)}</text>
            })}
          </svg>
        </div>
        <div className="chart-legend">
          <span><i className="swatch" style={{ background: '#4f46e5' }} />Daily error rate</span>
          <span><i className="swatch" style={{ background: '#dc2626' }} />Last 5 days, the climb</span>
        </div>
      </section>

      <section className="panel">
        <h2>Data quality: what was wrong, and what I did</h2>
        <p className="hint">The raw file was not edited. These fixes run in the backend and are listed here, so nothing is hidden.</p>
        <ul className="quality">{quality.map((issue, i) => <li key={i}>{issue}</li>)}</ul>
      </section>

      <footer>
        <p><strong>Next step today:</strong> look at search first. Its error rate rose from 0.84% to 2.7% and its median p95 from 264 ms to 1,102 ms in the last 7 days, starting 26 Oct.</p>
        <p>Source: service-usage.json, 1 to 30 Oct 2026, 8 services. Run it with <code>./run.sh</code>, then open http://localhost:8080</p>
      </footer>
    </main>
  )
}
