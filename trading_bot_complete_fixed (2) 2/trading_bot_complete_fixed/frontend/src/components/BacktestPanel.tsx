import { useState } from 'react'
import clsx from 'clsx'
import { FlaskConical, Loader } from 'lucide-react'
import { useTradingStore } from '../store/tradingStore'

export function BacktestPanel() {
  const { runBacktest, loading, backtestResult } = useTradingStore()
  const [period, setPeriod] = useState('2y')
  const [capital, setCapital] = useState('1000000')

  const handleRun = () => {
    runBacktest({ symbol: 'NIFTY', period, capital: parseInt(capital) })
  }

  const r = backtestResult

  const metrics = r ? [
    { label: 'Total Trades',   value: String(r.total_trades ?? 0),                                               color: 'text-white' },
    { label: 'Win Rate',       value: `${((r.win_rate ?? 0) * 100).toFixed(1)}%`,                                color: (r.win_rate ?? 0) >= 0.5 ? 'text-accent-green' : 'text-accent-red' },
    { label: 'CAGR',           value: `${(r.cagr ?? 0).toFixed(1)}%`,                                           color: (r.cagr ?? 0) >= 0 ? 'text-accent-green' : 'text-accent-red' },
    { label: 'Sharpe',         value: (r.sharpe ?? 0).toFixed(2),                                               color: (r.sharpe ?? 0) >= 1 ? 'text-accent-green' : (r.sharpe ?? 0) >= 0 ? 'text-accent-yellow' : 'text-accent-red' },
    { label: 'Sortino',        value: (r.sortino ?? 0).toFixed(2),                                              color: (r.sortino ?? 0) >= 1.5 ? 'text-accent-green' : 'text-white' },
    { label: 'Calmar',         value: (r.calmar ?? 0).toFixed(2),                                               color: (r.calmar ?? 0) >= 1 ? 'text-accent-green' : 'text-white' },
    { label: 'Max DD',         value: `${(r.max_drawdown_pct ?? 0).toFixed(1)}%`,                               color: Math.abs(r.max_drawdown_pct ?? 0) <= 10 ? 'text-accent-green' : 'text-accent-red' },
    { label: 'Profit Factor',  value: (r.profit_factor ?? 0).toFixed(2),                                        color: (r.profit_factor ?? 0) >= 1.5 ? 'text-accent-green' : (r.profit_factor ?? 0) >= 1 ? 'text-accent-yellow' : 'text-accent-red' },
    { label: 'Expectancy',     value: `₹${Math.round(r.expectancy ?? 0).toLocaleString('en-IN')}`,              color: (r.expectancy ?? 0) >= 0 ? 'text-accent-green' : 'text-accent-red' },
    { label: 'Total PnL',      value: `₹${Math.round(r.total_pnl ?? 0).toLocaleString('en-IN')}`,              color: (r.total_pnl ?? 0) >= 0 ? 'text-accent-green' : 'text-accent-red' },
  ] : []

  return (
    <div className="bg-surface-800 border border-surface-700 rounded-xl p-4 flex flex-col gap-4">
      <div className="flex items-center gap-2">
        <FlaskConical className="w-4 h-4 text-accent-purple" />
        <span className="text-xs font-mono text-gray-400 uppercase tracking-widest">Backtesting</span>
      </div>

      <div className="flex gap-3 items-end">
        <div className="flex flex-col gap-1">
          <label className="text-xs font-mono text-gray-500">Period</label>
          <select
            value={period}
            onChange={(e) => setPeriod(e.target.value)}
            className="bg-surface-700 border border-surface-600 text-white text-xs font-mono rounded px-2 py-1.5 outline-none focus:border-accent-blue"
          >
            {['3mo','6mo','1y','2y','3y','5y'].map((p) => (
              <option key={p} value={p}>{p}</option>
            ))}
          </select>
        </div>
        <div className="flex flex-col gap-1">
          <label className="text-xs font-mono text-gray-500">Capital (₹)</label>
          <input
            type="number"
            value={capital}
            onChange={(e) => setCapital(e.target.value)}
            className="bg-surface-700 border border-surface-600 text-white text-xs font-mono rounded px-2 py-1.5 outline-none focus:border-accent-blue w-32"
          />
        </div>
        <button
          onClick={handleRun}
          disabled={loading}
          className="flex items-center gap-1.5 px-4 py-1.5 rounded bg-accent-purple/20 border border-accent-purple/40 text-accent-purple text-xs font-mono font-semibold hover:bg-accent-purple/30 disabled:opacity-50 transition-colors"
        >
          {loading ? <Loader className="w-3.5 h-3.5 animate-spin" /> : <FlaskConical className="w-3.5 h-3.5" />}
          RUN BACKTEST
        </button>
      </div>

      {r && (
        <div className="grid grid-cols-2 gap-x-4 gap-y-2 border-t border-surface-700 pt-3">
          {metrics.map(({ label, value, color }) => (
            <div key={label} className="flex items-center justify-between text-xs font-mono">
              <span className="text-gray-500">{label}</span>
              <span className={clsx('font-bold', color)}>{value}</span>
            </div>
          ))}
        </div>
      )}

      {!r && !loading && (
        <div className="flex items-center justify-center h-16 text-gray-600 text-xs font-mono">
          Configure parameters and run backtest
        </div>
      )}
    </div>
  )
}
