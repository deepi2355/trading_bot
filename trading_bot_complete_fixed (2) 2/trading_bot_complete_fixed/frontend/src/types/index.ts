export type Direction = 'LONG' | 'SHORT'
export type TradeStatus = 'PENDING' | 'OPEN' | 'CLOSED' | 'CANCELLED' | 'REJECTED'
export type Regime =
  | 'TRENDING_BULLISH'
  | 'TRENDING_BEARISH'
  | 'RANGE_BOUND'
  | 'VOLATILE'
  | 'NEWS_DRIVEN'
  | 'LOW_LIQUIDITY'
  | 'TRAP'
  | 'UNKNOWN'

export interface MarketSnapshot {
  symbol: string
  ltp: number
  open: number
  high: number
  low: number
  close: number
  volume: number
  vix: number
  pcr: number
  change?: number
}

export interface GlobalContext {
  india_vix: number
  usdinr: number
  crude_oil: number
  gold: number
  dow_futures: number
  nasdaq_futures: number
  fii_net: number
  dii_net: number
  timestamp: string
}

export interface RegimeData {
  regime: Regime
  confidence: number
  vix: number
  trend_strength: number
  timestamp: string
}

export interface Trade {
  id: string
  symbol: string
  direction: Direction
  status: TradeStatus
  entry_price: number
  exit_price: number | null
  stop_loss: number
  target: number
  pnl: number
  pnl_pct: number
  strategy: string
  confidence_score: number
  entry_time: string
  exit_time: string | null
}

export interface Signal {
  id: string
  symbol: string
  direction: Direction
  strategy: string
  confidence: number
  entry_zone_low: number
  entry_zone_high: number
  stop_loss: number
  target1: number
  target2: number
  regime: Regime
  acted_on: boolean
  created_at: string
}

export interface RiskSummary {
  capital: number
  daily_pnl: number
  weekly_pnl: number
  monthly_pnl: number
  drawdown_pct: number
  trades_today: number
  consecutive_losses: number
  circuit_breaker: boolean
  circuit_breaker_reason: string
  portfolio_heat: number
}

export interface DailyPerf {
  date: string
  pnl: number
  pnl_pct: number
  trades: number
  wins: number
  losses: number
  win_rate: number
  sharpe: number | null
  max_drawdown: number
  portfolio_value: number
}

export interface BotStatus {
  running: boolean
  mode: 'paper' | 'live'
  broker: string
  started_at: string | null
  trades_today: number
  last_signal: {
    symbol: string
    direction: Direction
    strategy: string
    confidence: number
    entry: number
    sl: number
    target: number
  } | null
}

export interface WsMessage {
  type: 'market_update' | 'new_trade' | 'trade_closed' | 'regime_change'
  [key: string]: unknown
}

export interface BacktestResult {
  total_trades: number
  win_rate: number
  total_pnl: number
  cagr: number
  sharpe: number
  sortino: number
  calmar: number
  max_drawdown_pct: number
  profit_factor: number
  expectancy: number
  equity_curve: number[]
  monthly_returns: Record<string, number>
}
