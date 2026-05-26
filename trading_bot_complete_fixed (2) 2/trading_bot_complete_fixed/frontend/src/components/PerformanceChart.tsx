import {
  AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip,
  BarChart, Bar, ResponsiveContainer, ReferenceLine
} from 'recharts'
import { useTradingStore } from '../store/tradingStore'
import clsx from 'clsx'
import { useState } from 'react'

type Tab = 'equity' | 'daily' | 'monthly'

export function PerformanceChart() {
  const { dailyPerf, backtestResult } = useTradingStore()
  const [tab, setTab] = useState<Tab>('daily')

  const dailyData = [...dailyPerf].reverse().map((d) => ({
    date: d.date ? d.date.slice(5) : '',
    pnl: Math.round(d.pnl ?? 0),
    value: Math.round(d.portfolio_value ?? 0),
    winRate: Math.round((d.win_rate ?? 0) * 100),
  }))

  const equityData = backtestResult?.equity_curve
    ? backtestResult.equity_curve.map((v, i) => ({ i, value: Math.round(v) }))
    : []

  const monthlyData = backtestResult?.monthly_returns
    ? Object.entries(backtestResult.monthly_returns).map(([k, v]) => ({ month: k.slice(5), pnl: Math.round(v) }))
    : []

  const tooltipStyle = {
    backgroundColor: '#0f1629',
    border: '1px solid #1c2641',
    borderRadius: '8px',
    fontFamily: 'monospace',
    fontSize: '11px',
    color: '#e2e8f0',
  }

  return (
    <div className="bg-surface-800 border border-surface-700 rounded-xl p-4 flex flex-col gap-4">
      <div className="flex items-center justify-between">
        <span className="text-xs font-mono text-gray-400 uppercase tracking-widest">Performance</span>
        <div className="flex gap-1">
          {(['daily', 'equity', 'monthly'] as Tab[]).map((t) => (
            <button
              key={t}
              onClick={() => setTab(t)}
              className={clsx(
                'text-xs font-mono px-2.5 py-1 rounded transition-colors',
                tab === t
                  ? 'bg-accent-blue/20 text-accent-blue border border-accent-blue/30'
                  : 'text-gray-500 hover:text-gray-300'
              )}
            >
              {t.toUpperCase()}
            </button>
          ))}
        </div>
      </div>

      <div className="h-52">
        {tab === 'daily' && (
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={dailyData} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#1c2641" vertical={false} />
              <XAxis dataKey="date" tick={{ fill: '#6b7280', fontSize: 10, fontFamily: 'monospace' }} axisLine={false} tickLine={false} />
              <YAxis tick={{ fill: '#6b7280', fontSize: 10, fontFamily: 'monospace' }} axisLine={false} tickLine={false} tickFormatter={(v) => `₹${(v/1000).toFixed(0)}k`} />
              <Tooltip contentStyle={tooltipStyle} formatter={(v: number) => [`₹${v.toLocaleString('en-IN')}`, 'PnL']} />
              <ReferenceLine y={0} stroke="#1c2641" />
              <Bar dataKey="pnl" radius={[3, 3, 0, 0]}
                fill="#00d4a0"
                className="transition-all"
              />
            </BarChart>
          </ResponsiveContainer>
        )}

        {tab === 'equity' && equityData.length > 0 && (
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart data={equityData} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
              <defs>
                <linearGradient id="equityGrad" x1="0" y1="0" x2="0" y2="1">
                  <stop offset="5%" stopColor="#00d4a0" stopOpacity={0.2} />
                  <stop offset="95%" stopColor="#00d4a0" stopOpacity={0} />
                </linearGradient>
              </defs>
              <CartesianGrid strokeDasharray="3 3" stroke="#1c2641" vertical={false} />
              <XAxis dataKey="i" hide />
              <YAxis tick={{ fill: '#6b7280', fontSize: 10, fontFamily: 'monospace' }} axisLine={false} tickLine={false} tickFormatter={(v) => `₹${(v/100000).toFixed(1)}L`} />
              <Tooltip contentStyle={tooltipStyle} formatter={(v: number) => [`₹${v.toLocaleString('en-IN')}`, 'Portfolio']} />
              <Area type="monotone" dataKey="value" stroke="#00d4a0" strokeWidth={2} fill="url(#equityGrad)" dot={false} />
            </AreaChart>
          </ResponsiveContainer>
        )}

        {tab === 'monthly' && monthlyData.length > 0 && (
          <ResponsiveContainer width="100%" height="100%">
            <BarChart data={monthlyData} margin={{ top: 4, right: 4, left: 0, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#1c2641" vertical={false} />
              <XAxis dataKey="month" tick={{ fill: '#6b7280', fontSize: 10, fontFamily: 'monospace' }} axisLine={false} tickLine={false} />
              <YAxis tick={{ fill: '#6b7280', fontSize: 10, fontFamily: 'monospace' }} axisLine={false} tickLine={false} tickFormatter={(v) => `₹${(v/1000).toFixed(0)}k`} />
              <Tooltip contentStyle={tooltipStyle} formatter={(v: number) => [`₹${v.toLocaleString('en-IN')}`, 'Monthly PnL']} />
              <ReferenceLine y={0} stroke="#1c2641" />
              <Bar dataKey="pnl" radius={[3, 3, 0, 0]}
                fill="#4fc3f7"
              />
            </BarChart>
          </ResponsiveContainer>
        )}

        {(tab === 'equity' && equityData.length === 0) || (tab === 'monthly' && monthlyData.length === 0) ? (
          <div className="h-full flex items-center justify-center text-gray-600 text-xs font-mono">
            Run a backtest to see {tab} data
          </div>
        ) : null}
      </div>

      {backtestResult && (
        <div className="grid grid-cols-4 gap-2 border-t border-surface-700 pt-3">
          {[
            { label: 'CAGR',   value: `${(backtestResult.cagr ?? 0).toFixed(1)}%`,               pos: (backtestResult.cagr ?? 0) >= 0 },
            { label: 'Sharpe', value: (backtestResult.sharpe ?? 0).toFixed(2),                    pos: (backtestResult.sharpe ?? 0) >= 1 },
            { label: 'Max DD', value: `${(backtestResult.max_drawdown_pct ?? 0).toFixed(1)}%`,    pos: false },
            { label: 'Win %',  value: `${((backtestResult.win_rate ?? 0) * 100).toFixed(1)}%`,   pos: (backtestResult.win_rate ?? 0) >= 0.5 },
          ].map(({ label, value, pos }) => (
            <div key={label} className="flex flex-col items-center gap-0.5">
              <span className="text-xs font-mono text-gray-500">{label}</span>
              <span className={clsx('text-sm font-mono font-bold', pos ? 'text-accent-green' : 'text-accent-red')}>
                {value}
              </span>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
