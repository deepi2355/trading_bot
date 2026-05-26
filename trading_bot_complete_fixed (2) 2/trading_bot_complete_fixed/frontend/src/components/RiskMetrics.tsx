import clsx from 'clsx'
import { Shield, AlertTriangle, Thermometer, TrendingDown } from 'lucide-react'
import { useTradingStore } from '../store/tradingStore'

function Gauge({ label, value, max, format, warn, danger, icon: Icon }: {
  label: string
  value: number | null
  max: number
  format: (v: number) => string
  warn: number
  danger: number
  icon: React.ElementType
}) {
  const pct = value != null ? Math.min(100, Math.abs(value) / max * 100) : 0
  const color =
    pct >= danger * 100 / max ? 'text-accent-red' :
    pct >= warn * 100 / max   ? 'text-accent-yellow' :
    'text-accent-green'
  const barColor =
    pct >= danger * 100 / max ? 'bg-accent-red' :
    pct >= warn * 100 / max   ? 'bg-accent-yellow' :
    'bg-accent-green'

  return (
    <div className="flex flex-col gap-1.5">
      <div className="flex items-center justify-between text-xs font-mono">
        <div className="flex items-center gap-1.5 text-gray-400">
          <Icon className="w-3.5 h-3.5" />
          <span className="uppercase tracking-wider">{label}</span>
        </div>
        <span className={clsx('font-bold', color)}>
          {value != null ? format(value) : '—'}
        </span>
      </div>
      <div className="h-1.5 bg-surface-700 rounded-full overflow-hidden">
        <div className={clsx('h-full rounded-full transition-all duration-500', barColor)} style={{ width: `${pct}%` }} />
      </div>
    </div>
  )
}

function StatRow({ label, value, valueClass }: { label: string; value: string; valueClass?: string }) {
  return (
    <div className="flex items-center justify-between text-xs font-mono">
      <span className="text-gray-500">{label}</span>
      <span className={clsx('font-semibold', valueClass ?? 'text-white')}>{value}</span>
    </div>
  )
}

export function RiskMetrics() {
  const { risk, resetCircuitBreaker } = useTradingStore()

  const fmt = (n: number) => n >= 0
    ? `+₹${n.toLocaleString('en-IN', { maximumFractionDigits: 0 })}`
    : `-₹${Math.abs(n).toLocaleString('en-IN', { maximumFractionDigits: 0 })}`

  const pnlColor = (n: number | null) => n == null ? 'text-gray-500' : n >= 0 ? 'text-accent-green' : 'text-accent-red'

  return (
    <div className="bg-surface-800 border border-surface-700 rounded-xl p-4 flex flex-col gap-4">
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <Shield className="w-4 h-4 text-accent-blue" />
          <span className="text-xs font-mono text-gray-400 uppercase tracking-widest">Risk Dashboard</span>
        </div>
        {risk?.circuit_breaker && (
          <button
            onClick={resetCircuitBreaker}
            className="text-xs font-mono text-accent-red border border-accent-red/40 rounded px-2 py-0.5 hover:bg-accent-red/10"
          >
            CB ACTIVE — RESET
          </button>
        )}
      </div>

      <div className="grid grid-cols-2 gap-x-6 gap-y-2">
        <StatRow label="Capital" value={`₹${(risk?.capital ?? 0).toLocaleString('en-IN', { maximumFractionDigits: 0 })}`} />
        <StatRow label="Trades Today" value={`${risk?.trades_today ?? 0} / 5`} />
        <StatRow label="Daily PnL" value={risk ? fmt(risk.daily_pnl) : '—'} valueClass={pnlColor(risk?.daily_pnl ?? null)} />
        <StatRow label="Weekly PnL" value={risk ? fmt(risk.weekly_pnl) : '—'} valueClass={pnlColor(risk?.weekly_pnl ?? null)} />
        <StatRow label="Monthly PnL" value={risk ? fmt(risk.monthly_pnl) : '—'} valueClass={pnlColor(risk?.monthly_pnl ?? null)} />
        <StatRow label="Consec. Losses" value={String(risk?.consecutive_losses ?? 0)}
          valueClass={(risk?.consecutive_losses ?? 0) >= 2 ? 'text-accent-red' : 'text-white'} />
      </div>

      <div className="flex flex-col gap-3 border-t border-surface-700 pt-3">
        <Gauge
          label="Drawdown"
          value={risk ? risk.drawdown_pct * 100 : null}
          max={8}
          format={(v) => `${v.toFixed(2)}%`}
          warn={4} danger={6}
          icon={TrendingDown}
        />
        <Gauge
          label="Portfolio Heat"
          value={risk ? risk.portfolio_heat * 100 : null}
          max={20}
          format={(v) => `${v.toFixed(1)}%`}
          warn={12} danger={17}
          icon={Thermometer}
        />
        <Gauge
          label="Daily Loss Used"
          value={risk ? Math.abs(Math.min(0, risk.daily_pnl)) / ((risk.capital ?? 1) * 0.02) * 100 : null}
          max={100}
          format={(v) => `${v.toFixed(0)}%`}
          warn={60} danger={85}
          icon={AlertTriangle}
        />
      </div>
    </div>
  )
}
