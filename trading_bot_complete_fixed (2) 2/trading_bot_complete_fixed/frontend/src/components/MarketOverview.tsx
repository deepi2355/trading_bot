import { TrendingUp, TrendingDown, Minus } from 'lucide-react'
import { useTradingStore } from '../store/tradingStore'
import clsx from 'clsx'

function IndexCard({ name, ltp, change, volume, pcr, vix }: {
  name: string; ltp: number | null; change: number | null
  volume?: number; pcr?: number; vix?: number
}) {
  const up = (change ?? 0) >= 0
  const neutral = change === null
  return (
    <div className="bg-surface-800 border border-surface-700 rounded-xl p-4 flex flex-col gap-2">
      <div className="flex items-center justify-between">
        <span className="text-xs font-mono text-gray-400 uppercase tracking-widest">{name}</span>
        {!neutral && (up
          ? <TrendingUp className="w-4 h-4 text-accent-green" />
          : <TrendingDown className="w-4 h-4 text-accent-red" />
        )}
      </div>
      <div className="font-mono text-2xl font-bold text-white">
        {ltp != null ? ltp.toLocaleString('en-IN', { maximumFractionDigits: 2 }) : '—'}
      </div>
      <div className={clsx(
        'text-sm font-mono font-semibold',
        neutral ? 'text-gray-500' : up ? 'text-accent-green' : 'text-accent-red'
      )}>
        {change != null ? `${up ? '+' : ''}${change.toFixed(2)}%` : '—'}
      </div>
      {(pcr != null || vix != null || volume != null) && (
        <div className="flex gap-3 mt-1 text-xs font-mono text-gray-500">
          {vix != null && <span>VIX <span className="text-accent-yellow">{vix.toFixed(2)}</span></span>}
          {pcr != null && <span>PCR <span className="text-accent-blue">{pcr.toFixed(3)}</span></span>}
          {volume != null && <span>Vol <span className="text-gray-300">{(volume / 1e6).toFixed(1)}M</span></span>}
        </div>
      )}
    </div>
  )
}

function GlobalCard({ label, value, suffix = '', colorClass = 'text-white' }: {
  label: string; value: number | null; suffix?: string; colorClass?: string
}) {
  return (
    <div className="flex flex-col gap-0.5">
      <span className="text-xs font-mono text-gray-500 uppercase tracking-wider">{label}</span>
      <span className={clsx('font-mono text-sm font-semibold', colorClass)}>
        {value != null ? `${value.toLocaleString('en-IN', { maximumFractionDigits: 2 })}${suffix}` : '—'}
      </span>
    </div>
  )
}

export function MarketOverview() {
  const { nifty, sensex, globalCtx, vixRegime } = useTradingStore()

  const vixColor =
    (globalCtx?.india_vix ?? 0) > 25 ? 'text-accent-red' :
    (globalCtx?.india_vix ?? 0) > 18 ? 'text-accent-yellow' : 'text-accent-green'

  return (
    <div className="flex flex-col gap-4">
      <div className="grid grid-cols-2 gap-3">
        <IndexCard
          name="NIFTY 50"
          ltp={nifty?.ltp ?? null}
          change={nifty?.change ?? null}
          volume={nifty?.volume}
          pcr={nifty?.pcr}
          vix={nifty?.vix || globalCtx?.india_vix}
        />
        <IndexCard
          name="SENSEX"
          ltp={sensex?.ltp ?? null}
          change={sensex?.change ?? null}
          volume={sensex?.volume}
        />
      </div>

      <div className="bg-surface-800 border border-surface-700 rounded-xl p-4">
        <div className="text-xs font-mono text-gray-400 uppercase tracking-widest mb-3">Global Context</div>
        <div className="grid grid-cols-3 gap-x-4 gap-y-3">
          <GlobalCard label="India VIX" value={globalCtx?.india_vix ?? null} colorClass={vixColor} />
          <GlobalCard label="USD/INR" value={globalCtx?.usdinr ?? null} colorClass="text-accent-blue" />
          <GlobalCard label="Crude Oil" value={globalCtx?.crude_oil ?? null} suffix=" $" />
          <GlobalCard label="Gold" value={globalCtx?.gold ?? null} suffix=" $" />
          <GlobalCard label="Dow Fut" value={globalCtx?.dow_futures ?? null} />
          <GlobalCard label="Nasdaq Fut" value={globalCtx?.nasdaq_futures ?? null} />
          <GlobalCard
            label="FII Net"
            value={globalCtx?.fii_net ?? null}
            suffix=" Cr"
            colorClass={(globalCtx?.fii_net ?? 0) >= 0 ? 'text-accent-green' : 'text-accent-red'}
          />
          <GlobalCard
            label="DII Net"
            value={globalCtx?.dii_net ?? null}
            suffix=" Cr"
            colorClass={(globalCtx?.dii_net ?? 0) >= 0 ? 'text-accent-green' : 'text-accent-red'}
          />
          <div className="flex flex-col gap-0.5">
            <span className="text-xs font-mono text-gray-500 uppercase tracking-wider">VIX Regime</span>
            <span className={clsx('font-mono text-sm font-semibold', vixColor)}>{vixRegime || '—'}</span>
          </div>
        </div>
      </div>
    </div>
  )
}
