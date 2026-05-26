import { Activity, Wifi, WifiOff, Play, Pause, AlertTriangle } from 'lucide-react'
import { useTradingStore } from '../store/tradingStore'
import clsx from 'clsx'

export function Header() {
  const { botStatus, connected, risk, pauseBot, resumeBot, resetCircuitBreaker } = useTradingStore()
  const running = botStatus?.running ?? false
  const cb = risk?.circuit_breaker ?? false

  return (
    <header className="flex items-center justify-between px-6 py-3 border-b border-surface-700 bg-surface-800">
      <div className="flex items-center gap-3">
        <Activity className="text-accent-green w-6 h-6" />
        <span className="font-mono font-bold text-white text-lg tracking-wide">
          AI TRADING BOT
        </span>
        <span className="text-xs px-2 py-0.5 rounded bg-surface-700 text-accent-blue font-mono uppercase">
          {botStatus?.mode ?? 'PAPER'}
        </span>
        <span className="text-xs px-2 py-0.5 rounded bg-surface-700 text-gray-400 font-mono uppercase">
          {botStatus?.broker ?? '—'}
        </span>
      </div>

      <div className="flex items-center gap-4">
        {cb && (
          <button
            onClick={resetCircuitBreaker}
            className="flex items-center gap-1.5 px-3 py-1.5 rounded bg-accent-red/20 border border-accent-red text-accent-red text-xs font-mono hover:bg-accent-red/30 transition-colors"
          >
            <AlertTriangle className="w-3.5 h-3.5" />
            CIRCUIT BREAKER ACTIVE — RESET
          </button>
        )}

        <div className={clsx(
          'flex items-center gap-1.5 text-xs font-mono px-2 py-1 rounded',
          connected ? 'text-accent-green bg-accent-green/10' : 'text-accent-red bg-accent-red/10'
        )}>
          {connected ? <Wifi className="w-3 h-3" /> : <WifiOff className="w-3 h-3" />}
          {connected ? 'LIVE' : 'OFFLINE'}
        </div>

        <div className={clsx(
          'flex items-center gap-1.5 text-xs font-mono px-2 py-1 rounded',
          running ? 'text-accent-green bg-accent-green/10' : 'text-yellow-400 bg-yellow-400/10'
        )}>
          <span className={clsx('w-2 h-2 rounded-full', running ? 'bg-accent-green animate-pulse' : 'bg-yellow-400')} />
          {running ? 'RUNNING' : 'PAUSED'}
        </div>

        <button
          onClick={running ? pauseBot : resumeBot}
          className={clsx(
            'flex items-center gap-1.5 px-3 py-1.5 rounded text-xs font-mono font-semibold transition-colors',
            running
              ? 'bg-yellow-400/20 text-yellow-400 hover:bg-yellow-400/30 border border-yellow-400/40'
              : 'bg-accent-green/20 text-accent-green hover:bg-accent-green/30 border border-accent-green/40'
          )}
        >
          {running ? <><Pause className="w-3.5 h-3.5" /> PAUSE</> : <><Play className="w-3.5 h-3.5" /> RESUME</>}
        </button>

        <div className="text-xs font-mono text-gray-500">
          {botStatus?.trades_today ?? 0}/5 trades
        </div>
      </div>
    </header>
  )
}
