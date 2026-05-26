import { useEffect, useCallback } from 'react'
import { useTradingStore } from '../store/tradingStore'
import { useWebSocket } from '../hooks/useWebSocket'
import { WsMessage } from '../types'
import { Header } from './Header'
import { MarketOverview } from './MarketOverview'
import { RegimeDisplay } from './RegimeDisplay'
import { RiskMetrics } from './RiskMetrics'
import { PerformanceChart } from './PerformanceChart'
import { TradeLog } from './TradeLog'
import { SignalPanel } from './SignalPanel'
import { BacktestPanel } from './BacktestPanel'

export function Dashboard() {
  const { fetchAll, applyWsUpdate, setConnected } = useTradingStore()

  const handleMessage = useCallback((msg: WsMessage) => {
    applyWsUpdate(msg as Record<string, unknown>)
  }, [applyWsUpdate])

  const wsRef = useWebSocket(handleMessage)

  useEffect(() => {
    fetchAll()
    const interval = setInterval(fetchAll, 30_000)
    return () => clearInterval(interval)
  }, [fetchAll])

  useEffect(() => {
    const check = setInterval(() => {
      const ws = wsRef.current
      setConnected(ws !== null && ws.readyState === WebSocket.OPEN)
    }, 2000)
    return () => clearInterval(check)
  }, [wsRef, setConnected])

  return (
    <div className="min-h-screen bg-surface-900 text-white flex flex-col">
      <Header />

      <div className="flex-1 p-4 grid grid-cols-[300px_1fr_300px] gap-4 overflow-auto">
        {/* Left column */}
        <div className="flex flex-col gap-4 min-w-0">
          <MarketOverview />
          <RegimeDisplay />
        </div>

        {/* Centre column */}
        <div className="flex flex-col gap-4 min-w-0">
          <PerformanceChart />
          <TradeLog />
        </div>

        {/* Right column */}
        <div className="flex flex-col gap-4 min-w-0">
          <RiskMetrics />
          <SignalPanel />
          <BacktestPanel />
        </div>
      </div>
    </div>
  )
}
