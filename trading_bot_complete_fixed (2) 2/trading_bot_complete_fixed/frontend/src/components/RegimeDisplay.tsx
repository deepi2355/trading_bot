import clsx from 'clsx'
import { useTradingStore } from '../store/tradingStore'
import { Regime } from '../types'

const REGIME_CONFIG: Record<Regime, { label: string; color: string; bg: string; desc: string }> = {
  TRENDING_BULLISH:  { label: 'Trending Bullish',  color: 'text-accent-green',  bg: 'bg-accent-green/10 border-accent-green/30',  desc: 'Strong uptrend — momentum strategies active' },
  TRENDING_BEARISH:  { label: 'Trending Bearish',  color: 'text-accent-red',    bg: 'bg-accent-red/10 border-accent-red/30',    desc: 'Strong downtrend — short setups preferred' },
  RANGE_BOUND:       { label: 'Range Bound',        color: 'text-accent-blue',   bg: 'bg-accent-blue/10 border-accent-blue/30',   desc: 'Price consolidating — mean-reversion active' },
  VOLATILE:          { label: 'Volatile',           color: 'text-accent-yellow', bg: 'bg-yellow-400/10 border-yellow-400/30',     desc: 'High volatility — reduced size, wide SL' },
  NEWS_DRIVEN:       { label: 'News Driven',        color: 'text-accent-purple', bg: 'bg-purple-400/10 border-purple-400/30',     desc: 'Event risk elevated — no new entries' },
  LOW_LIQUIDITY:     { label: 'Low Liquidity',      color: 'text-gray-400',      bg: 'bg-gray-400/10 border-gray-400/30',         desc: 'Thin market — avoid large positions' },
  TRAP:              { label: 'Trap / Manipulation',color: 'text-accent-red',    bg: 'bg-red-900/20 border-red-500/30',           desc: 'Potential stop hunt — stand aside' },
  UNKNOWN:           { label: 'Unknown',            color: 'text-gray-500',      bg: 'bg-gray-700/20 border-gray-600/30',         desc: 'Insufficient data for regime classification' },
}

function ConfidenceBar({ value }: { value: number }) {
  const pct = Math.round(value * 100)
  const color = pct >= 75 ? 'bg-accent-green' : pct >= 55 ? 'bg-accent-yellow' : 'bg-accent-red'
  return (
    <div className="flex items-center gap-2">
      <div className="flex-1 h-1.5 bg-surface-700 rounded-full overflow-hidden">
        <div className={clsx('h-full rounded-full transition-all', color)} style={{ width: `${pct}%` }} />
      </div>
      <span className="text-xs font-mono text-gray-400 w-8 text-right">{pct}%</span>
    </div>
  )
}

export function RegimeDisplay() {
  const { regime } = useTradingStore()
  const key = (regime?.regime ?? 'UNKNOWN') as Regime
  const cfg = REGIME_CONFIG[key] ?? REGIME_CONFIG.UNKNOWN

  return (
    <div className={clsx('rounded-xl border p-4 flex flex-col gap-3', cfg.bg)}>
      <div className="flex items-center justify-between">
        <span className="text-xs font-mono text-gray-400 uppercase tracking-widest">Market Regime</span>
        <span className={clsx('text-xs font-mono font-bold px-2 py-0.5 rounded', cfg.color, 'bg-black/20')}>
          {cfg.label}
        </span>
      </div>

      <div className={clsx('font-mono text-xl font-bold', cfg.color)}>
        {cfg.label}
      </div>

      <p className="text-xs text-gray-400 font-mono">{cfg.desc}</p>

      {regime && (
        <div className="flex flex-col gap-2 mt-1">
          <div className="flex items-center justify-between text-xs font-mono text-gray-500">
            <span>Confidence</span>
          </div>
          <ConfidenceBar value={regime.confidence} />
          <div className="grid grid-cols-2 gap-2 mt-1 text-xs font-mono">
            <div className="flex flex-col">
              <span className="text-gray-500">Trend Strength</span>
              <span className="text-white">{regime.trend_strength?.toFixed(1) ?? '—'} ADX</span>
            </div>
            <div className="flex flex-col">
              <span className="text-gray-500">VIX</span>
              <span className="text-accent-yellow">{regime.vix?.toFixed(2) ?? '—'}</span>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
