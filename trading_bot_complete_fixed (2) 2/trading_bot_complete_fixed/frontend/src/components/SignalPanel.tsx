import clsx from 'clsx'
import { Zap } from 'lucide-react'
import { useTradingStore } from '../store/tradingStore'
import { Signal } from '../types'

function ConfidencePill({ value }: { value: number }) {
  const pct = Math.round(value * 100)
  const color =
    pct >= 75 ? 'text-accent-green bg-accent-green/10 border-accent-green/30' :
    pct >= 65 ? 'text-accent-yellow bg-yellow-400/10 border-yellow-400/30' :
                'text-accent-red bg-accent-red/10 border-accent-red/30'
  return (
    <span className={clsx('text-[10px] font-mono font-bold px-1.5 py-0.5 rounded border', color)}>
      {pct}%
    </span>
  )
}

function SignalRow({ signal }: { signal: Signal }) {
  const isLong = signal.direction === 'LONG'
  return (
    <div className={clsx(
      'rounded-lg border px-3 py-2.5 flex flex-col gap-1.5',
      signal.acted_on ? 'border-surface-700 opacity-50' : 'border-surface-600 bg-surface-700/30'
    )}>
      <div className="flex items-center justify-between">
        <div className="flex items-center gap-2">
          <span className={clsx('w-2 h-2 rounded-full', isLong ? 'bg-accent-green' : 'bg-accent-red')} />
          <span className="font-mono font-bold text-white text-sm">{signal.symbol}</span>
          <span className={clsx('text-xs font-mono font-bold', isLong ? 'text-accent-green' : 'text-accent-red')}>
            {signal.direction}
          </span>
        </div>
        <div className="flex items-center gap-2">
          <ConfidencePill value={signal.confidence} />
          {signal.acted_on && <span className="text-[10px] font-mono text-gray-600">ACTED</span>}
        </div>
      </div>

      <div className="flex items-center justify-between text-xs font-mono text-gray-400">
        <span>{signal.strategy}</span>
        <span className="text-gray-600">{signal.regime?.replace('_', ' ')}</span>
      </div>

      <div className="grid grid-cols-3 gap-2 text-xs font-mono mt-0.5">
        <div className="flex flex-col">
          <span className="text-gray-600">Entry Zone</span>
          <span className="text-white">{signal.entry_zone_low?.toFixed(1)} – {signal.entry_zone_high?.toFixed(1)}</span>
        </div>
        <div className="flex flex-col">
          <span className="text-gray-600">Stop Loss</span>
          <span className="text-accent-red">{signal.stop_loss?.toFixed(1)}</span>
        </div>
        <div className="flex flex-col">
          <span className="text-gray-600">Target</span>
          <span className="text-accent-green">{signal.target1?.toFixed(1)}</span>
        </div>
      </div>
    </div>
  )
}

export function SignalPanel() {
  const { signals } = useTradingStore()
  const fresh = signals.filter((s) => !s.acted_on)
  const acted = signals.filter((s) => s.acted_on).slice(0, 5)

  return (
    <div className="bg-surface-800 border border-surface-700 rounded-xl p-4 flex flex-col gap-3">
      <div className="flex items-center gap-2">
        <Zap className="w-4 h-4 text-accent-yellow" />
        <span className="text-xs font-mono text-gray-400 uppercase tracking-widest">Signals</span>
        {fresh.length > 0 && (
          <span className="text-xs font-mono bg-accent-yellow/20 text-accent-yellow border border-yellow-400/30 rounded px-1.5 py-0.5">
            {fresh.length} NEW
          </span>
        )}
      </div>

      {fresh.length === 0 && acted.length === 0 && (
        <div className="flex items-center justify-center h-20 text-gray-600 text-xs font-mono">
          Awaiting signal generation...
        </div>
      )}

      <div className="flex flex-col gap-2 max-h-80 overflow-y-auto pr-0.5">
        {fresh.map((s) => <SignalRow key={s.id} signal={s} />)}
        {acted.map((s) => <SignalRow key={s.id} signal={s} />)}
      </div>
    </div>
  )
}
