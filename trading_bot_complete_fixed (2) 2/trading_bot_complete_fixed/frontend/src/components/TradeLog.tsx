import clsx from 'clsx'
import { X, TrendingUp, TrendingDown } from 'lucide-react'
import { useTradingStore } from '../store/tradingStore'
import { Trade } from '../types'

function TradeBadge({ status }: { status: Trade['status'] }) {
  const map: Record<Trade['status'], string> = {
    OPEN: 'text-accent-blue bg-accent-blue/10 border-accent-blue/30',
    CLOSED: 'text-gray-400 bg-gray-400/10 border-gray-400/20',
    PENDING: 'text-accent-yellow bg-yellow-400/10 border-yellow-400/30',
    CANCELLED: 'text-gray-600 bg-gray-600/10 border-gray-600/20',
    REJECTED: 'text-accent-red bg-accent-red/10 border-accent-red/30',
  }
  return (
    <span className={clsx('text-[10px] font-mono font-bold px-1.5 py-0.5 rounded border', map[status])}>
      {status}
    </span>
  )
}

function TradeRow({ trade }: { trade: Trade }) {
  const { closeTrade } = useTradingStore()
  const isLong = trade.direction === 'LONG'
  const pnlColor = (trade.pnl ?? 0) >= 0 ? 'text-accent-green' : 'text-accent-red'

  return (
    <div className="grid grid-cols-[auto_1fr_auto_auto_auto_auto] items-center gap-3 px-3 py-2.5 hover:bg-surface-700/50 rounded-lg transition-colors group">
      <div className={clsx('w-1.5 h-1.5 rounded-full flex-shrink-0', isLong ? 'bg-accent-green' : 'bg-accent-red')} />
      <div className="flex flex-col min-w-0">
        <div className="flex items-center gap-2">
          <span className="font-mono font-semibold text-white text-sm">{trade.symbol}</span>
          <span className={clsx('text-xs font-mono font-bold', isLong ? 'text-accent-green' : 'text-accent-red')}>
            {trade.direction}
          </span>
          <TradeBadge status={trade.status} />
        </div>
        <span className="text-xs font-mono text-gray-500 truncate">
          {trade.strategy} · conf {((trade.confidence_score ?? 0) * 100).toFixed(0)}%
        </span>
      </div>
      <div className="flex flex-col items-end text-xs font-mono">
        <span className="text-gray-300">
          {trade.entry_price ? `₹${trade.entry_price.toLocaleString('en-IN', { maximumFractionDigits: 2 })}` : '—'}
        </span>
        <span className="text-gray-600">
          {trade.exit_price ? `₹${trade.exit_price.toLocaleString('en-IN', { maximumFractionDigits: 2 })}` : '—'}
        </span>
      </div>
      <div className="flex flex-col items-end text-xs font-mono">
        <span className="text-gray-500">SL</span>
        <span className="text-accent-red">{trade.stop_loss ? `₹${trade.stop_loss.toFixed(0)}` : '—'}</span>
      </div>
      <div className={clsx('text-sm font-mono font-bold', pnlColor)}>
        {trade.pnl != null
          ? `${trade.pnl >= 0 ? '+' : ''}₹${Math.round(trade.pnl).toLocaleString('en-IN')}`
          : '—'}
      </div>
      {trade.status === 'OPEN' && (
        <button
          onClick={() => closeTrade(trade.id)}
          className="opacity-0 group-hover:opacity-100 text-gray-500 hover:text-accent-red transition-all"
          title="Close trade"
        >
          <X className="w-3.5 h-3.5" />
        </button>
      )}
    </div>
  )
}

export function TradeLog() {
  const { trades } = useTradingStore()
  const openTrades = trades.filter((t) => t.status === 'OPEN')
  const closedTrades = trades.filter((t) => t.status === 'CLOSED').slice(0, 10)

  return (
    <div className="bg-surface-800 border border-surface-700 rounded-xl p-4 flex flex-col gap-3">
      <div className="flex items-center justify-between">
        <span className="text-xs font-mono text-gray-400 uppercase tracking-widest">Trades</span>
        <div className="flex gap-2 text-xs font-mono">
          <span className="text-accent-blue">{openTrades.length} open</span>
          <span className="text-gray-600">·</span>
          <span className="text-gray-500">{closedTrades.length} recent</span>
        </div>
      </div>

      {openTrades.length > 0 && (
        <div className="flex flex-col gap-0.5">
          <div className="text-xs font-mono text-gray-600 uppercase px-3 mb-1">Open Positions</div>
          {openTrades.map((t) => <TradeRow key={t.id} trade={t} />)}
        </div>
      )}

      {closedTrades.length > 0 && (
        <div className="flex flex-col gap-0.5">
          <div className="text-xs font-mono text-gray-600 uppercase px-3 mb-1">Recent Closed</div>
          {closedTrades.map((t) => <TradeRow key={t.id} trade={t} />)}
        </div>
      )}

      {trades.length === 0 && (
        <div className="flex items-center justify-center h-24 text-gray-600 text-xs font-mono">
          No trades yet
        </div>
      )}
    </div>
  )
}
