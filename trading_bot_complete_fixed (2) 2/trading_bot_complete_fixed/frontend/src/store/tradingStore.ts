import { create } from 'zustand'
import {
  MarketSnapshot, GlobalContext, RegimeData, Trade,
  Signal, RiskSummary, DailyPerf, BotStatus, BacktestResult,
} from '../types'

const API = '/api/v1'

interface TradingStore {
  nifty: MarketSnapshot | null
  sensex: MarketSnapshot | null
  globalCtx: GlobalContext | null
  vixRegime: string
  regime: RegimeData | null

  trades: Trade[]
  signals: Signal[]
  risk: RiskSummary | null
  botStatus: BotStatus | null

  dailyPerf: DailyPerf[]
  backtestResult: BacktestResult | null

  loading: boolean
  error: string | null
  connected: boolean

  setConnected: (v: boolean) => void
  applyWsUpdate: (msg: Record<string, unknown>) => void
  fetchAll: () => Promise<void>
  fetchTrades: () => Promise<void>
  fetchSignals: () => Promise<void>
  fetchRisk: () => Promise<void>
  fetchPerformance: () => Promise<void>
  fetchBotStatus: () => Promise<void>
  pauseBot: () => Promise<void>
  resumeBot: () => Promise<void>
  closeTrade: (id: string) => Promise<void>
  runBacktest: (params: Record<string, unknown>) => Promise<void>
  resetCircuitBreaker: () => Promise<void>
}

async function api<T>(path: string, opts?: RequestInit): Promise<T> {
  const res = await fetch(`${API}${path}`, {
    headers: { 'Content-Type': 'application/json' },
    ...opts,
  })

  if (!res.ok) {
    const text = await res.text()
    console.error("API ERROR:", text)
    throw new Error(`${res.status} ${res.statusText}`)
  }

  return res.json() as Promise<T>
}

export const useTradingStore = create<TradingStore>((set, get) => ({

  nifty: null,
  sensex: null,
  globalCtx: null,
  vixRegime: 'NORMAL',
  regime: null,

  trades: [],
  signals: [],
  risk: null,
  botStatus: null,

  dailyPerf: [],
  backtestResult: null,

  loading: false,
  error: null,
  connected: false,

  setConnected: (v) => set({ connected: v }),

  applyWsUpdate: (msg) => {
    if (msg.type === 'market_update') {
      const m = msg as Record<string, unknown>

      const n = m.nifty as Partial<MarketSnapshot>
      const s = m.sensex as Partial<MarketSnapshot>

      set((state) => ({
        nifty: state.nifty ? { ...state.nifty, ...n } : null,
        sensex: state.sensex ? { ...state.sensex, ...s } : null,
        risk: m.risk
          ? { ...(state.risk ?? {}), ...(m.risk as Partial<RiskSummary>) } as RiskSummary
          : state.risk,
      }))
    } else if (msg.type === 'new_trade' || msg.type === 'trade_closed') {
      get().fetchTrades()
      get().fetchRisk()
    }
  },

  fetchAll: async () => {
    set({ loading: true, error: null })

    try {
      await Promise.all([
        get().fetchTrades(),
        get().fetchSignals(),
        get().fetchRisk(),
        get().fetchPerformance(),
        get().fetchBotStatus(),
      ])

      const snap = await api<{
        nifty: MarketSnapshot | null
        sensex: MarketSnapshot | null
        global: GlobalContext
        vix_regime: string
      }>('/market/snapshot')

      set({
        nifty: snap.nifty,
        sensex: snap.sensex,
        globalCtx: snap.global,
        vixRegime: snap.vix_regime,
      })

      const regime = await api<RegimeData>('/market/regime')
      set({ regime })

    } catch (e) {
      set({ error: String(e) })
    } finally {
      set({ loading: false })
    }
  },

  fetchTrades: async () => {
    const trades = await api<Trade[]>('/trades?limit=50')
    set({ trades })
  },

  fetchSignals: async () => {
    const signals = await api<Signal[]>('/signals?limit=20')
    set({ signals })
  },

  fetchRisk: async () => {
    const risk = await api<RiskSummary>('/risk/summary')
    set({ risk })
  },

  fetchPerformance: async () => {
    const dailyPerf = await api<DailyPerf[]>('/performance/daily?days=30')
    set({ dailyPerf })
  },

  fetchBotStatus: async () => {
    const botStatus = await api<BotStatus>('/bot/status')
    set({ botStatus })
  },

  pauseBot: async () => {
    await api('/bot/pause', { method: 'POST' })
    set((s) => ({
      botStatus: s.botStatus ? { ...s.botStatus, running: false } : s.botStatus
    }))
  },

  resumeBot: async () => {
    await api('/bot/resume', { method: 'POST' })
    set((s) => ({
      botStatus: s.botStatus ? { ...s.botStatus, running: true } : s.botStatus
    }))
  },

  closeTrade: async (id) => {
    await api(`/trades/${id}/close`, { method: 'POST' })
    await get().fetchTrades()
    await get().fetchRisk()
  },

  // ✅ ✅ ✅ FIXED BACKTEST FUNCTION
  runBacktest: async (params) => {
    set({ loading: true, error: null })

    try {
      // ✅ ALWAYS SEND CORRECT PARAMS
      const payload = {
        symbol: params.symbol || "NIFTY",
        period: params.period || "2y",
        capital: Number(params.capital || 1000000),
      }

      console.log("✅ BACKTEST REQUEST:", payload)

      const result = await api<BacktestResult>('/backtest/run', {
        method: 'POST',
        body: JSON.stringify(payload),
      })

      console.log("✅ BACKTEST RESPONSE:", result)

      set({
        backtestResult: result,
        loading: false
      })

    } catch (e) {
      console.error("❌ BACKTEST ERROR:", e)

      set({
        loading: false,
        error: String(e)
      })
    }
  },

  resetCircuitBreaker: async () => {
    await api('/risk/reset-circuit-breaker', { method: 'POST' })
    await get().fetchRisk()
  },

}))