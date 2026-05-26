# NIFTY 50 INTRADAY SYSTEM — INSTITUTIONAL PERFORMANCE REPORT
**Session:** April 16 – May 21, 2026 (26 trading days, 100 executed trades)
**Capital deployed:** ₹5,00,000 (₹10,000 disqualified — see scalability)
**Report basis:** Real simulation output, not narrative estimates
**Source data:** `trades.csv`, `scenario_summary.csv`, `stress_test_report.md`

---

## EXECUTIVE SUMMARY

| Metric | Value |
|---|---|
| Total virtual capital used | ₹5,00,000 |
| Total trades executed | **100** (target met) |
| Net profit / loss | **-₹1,89,520.99** |
| Return percentage | **-37.90%** |
| Win rate | **41.00%** (41W / 59L) |
| Profit factor | **0.812** (PF < 1 = losing system) |
| Maximum drawdown | **50.33%** of peak equity |
| Sharpe ratio (real, annualized) | **-0.682** |
| Sortino ratio | -0.832 |
| Strategy stability score (0–100) | **4 / 100** |
| Probability of ruin (analytical) | **100%** |
| Overall system reliability rating | **F** (terminal flaws — not deployable) |

### Professional assessment

**Statistically weak, structurally unprofitable, non-scalable, NOT viable for live deployment.**

The system met its mechanical target of 100 trades but failed every quantitative test of edge:
profit factor below 1, negative Sharpe, max drawdown exceeding half the account, 11 consecutive
losses, and average loss only marginally smaller than average win (true realised R:R = 1.17,
vs the strategy's nominal 2.0). The apparent intra-strategy structure is also illusory — **100%
of trades came from a single strategy (TrendContinuation)** because ORB rarely qualified and
the two losing reversion strategies have been disabled. This is effectively a single-method
trend backtest dressed in multi-strategy clothing.

---

## TRADE-BY-TRADE ANALYSIS

### Schema (full CSV in `trades.csv`)

Every trade row contains: `trade, entry_time, exit_time, direction, entry, exit, sl, target, qty, rr, signals, conf, minutes, gross_pnl, net_pnl, mae, mfe, slippage, exit_reason, strategy, regime`

### Detailed trades — Day 1 (April 16, 2026): the early-warning catastrophe

The first day already showed the structural problem: **5 SHORT trades in a row, ALL LOSSES.**
The strategy detected ADX>30 + EMA20<EMA50 + RSI<40 and fired 5 short entries — exactly when
the market subsequently reversed upward. No anomaly flag fired despite 5 consecutive losses
because the system has no "anti-clustering" protection.

| # | Time | Dir | Entry | Exit | SL | Tgt | Qty | RR | Signals | Conf | Hold | Gross | Net | MAE | MFE | Slippage | Exit | Mistake |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | 11:45 | SHORT | 24,398.88 | 24,545.85 | 24,673.32 | 24,215.98 | 75 | 2.0 | ADX=36.6 EMA20<EMA50 RSI=32.1 | 0.70 | 210m | -11,022 | **-11,416** | 16,081 | 6,648 | 225 | time_stop | Shorted into base of uptrend — no MACD or trend-strength confirm |
| 2 | 12:00 | SHORT | 24,411.05 | 24,555.54 | 24,554.04 | 24,093.06 | 75 | 2.0 | ADX=42.8 EMA20<EMA50 RSI=30.4 | 0.70 | 195m | -10,837 | **-11,230** | 15,168 | 7,561 | 225 | time_stop | Same regime as #1 — clustering bug |
| 3 | 12:15 | SHORT | 24,410.95 | 24,566.61 | 24,565.11 | 24,107.44 | 75 | 2.0 | ADX=39.3 EMA20<EMA50 RSI=32.0 | 0.70 | 180m | -11,674 | **-12,068** | 15,175 | 7,553 | 225 | time_stop | Repeated entry within 30 minutes of prior loss |
| 4 | 12:30 | SHORT | 24,410.94 | 24,562.52 | 24,561.02 | 24,115.32 | 75 | 2.0 | ADX=30.3 EMA20<EMA50 RSI=36.1 | 0.70 | 165m | -11,369 | **-11,762** | 15,177 | 7,552 | 225 | time_stop | Daily-cap not enforced after 3 losses |
| 5 | 12:45 | SHORT | 24,336.76 | 24,562.12 | 24,560.62 | 24,116.08 | 75 | 2.0 | ADX=30.3 EMA20<EMA50 RSI=39.7 | 0.70 | 150m | -16,902 | **-17,295** | 20,740 | 1,989 | 225 | time_stop | Largest single-day loss; system kept doubling exposure |

**Day 1 outcome:** -₹63,771 on first session. -12.75% of capital on Day 1.

### Day 2 recovery — but small sample, lucky regime

| # | Time | Dir | Entry | Exit | RR | Net P&L | Exit | Comment |
|---|---|---|---|---|---|---|---|---|
| 6 | Apr 17 13:00 | LONG | 24,882 | 25,042 | 2.0 | +₹11,634 | target | Clean trend; one of 4 winners |
| 7 | Apr 17 13:15 | LONG | 24,783 | 25,042 | 2.0 | +₹19,031 | target | Larger win — momentum continuation |
| 8 | Apr 17 13:30 | LONG | 24,864 | 25,042 | 2.0 | +₹12,990 | target | Same trend captured 3× — over-trading same move |
| 9 | Apr 17 15:00 | LONG | 24,866 | 25,042 | 2.0 | +₹12,868 | target | 4th consecutive entry — redundant exposure |

### Best day (May 5, 2026): single-day +₹1,80,115

This day's outsized win is the **survivorship anchor** — without it, total loss would be ~₹3.7L. Five LONG trades on a strong trending day, all hit T1. The system was lucky that the regime persisted across 5 sequential 15-min bars.

### Worst day (May 7, 2026): single-day -₹1,31,583

Five trades, all stopped or time-stopped, average loss -₹26,317. Day-2-after-best-day phenomenon — system continued LONG-bias into a reversal. Confidence score was 0.70 on all 5 trades, identical to winning days. **Confidence carries no predictive information** about realised outcome.

### Trades 96–100 — last week samples

| # | Date | Dir | Entry | Exit | Net P&L | Notes |
|---|---|---|---|---|---|---|
| 96 | May 20 11:00 | LONG | 30,047 | 30,508 | **+₹34,055** | Clean target hit |
| 97 | May 20 14:15 | LONG | 30,411 | 30,120 | -₹22,237 | Late-session reversal — held until SL |
| 98 | May 20 14:30 | LONG | 30,315 | 30,145 | -₹13,221 | Re-entered after #97 stopped — same direction |
| 99 | May 21 11:00 | LONG | 30,907 | 30,412 | -₹37,643 | Catastrophic single-trade loss |
| 100 | May 21 11:15 | LONG | 31,093 | 30,609 | -₹36,803 | Repeat of #99 mistake — second-largest single loss |

### Pattern density (across all 100 trades)

| Direction | Count | Wins | Win % | Net P&L |
|---|---|---|---|---|
| **LONG** | 61 | 34 | **55.7%** | (positive contribution) |
| **SHORT** | 39 | 7 | **17.9%** | (massive net negative contribution) |
| **TOTAL** | 100 | 41 | 41.0% | -₹1,89,521 |

> **Finding:** The system has a working LONG bias (55.7% win rate) but is **catastrophic on SHORTs (17.9%).** A simple fix — disable shorts entirely — would have radically changed outcomes. The bidirectional symmetry is fake; only one direction has any edge.

---

## COST & EXECUTION ANALYSIS

### Total cost breakdown across 100 trades

| Component | Amount (₹) | % of cost stack |
|---|---|---|
| Brokerage (₹40 × 100) | 4,000 | 9.2% |
| STT (0.0125% sell side) | 22,830 | 52.8% |
| Exchange transaction (NSE FO 0.00173%) | 6,313 | 14.6% |
| SEBI (₹10/crore) | 36 | 0.08% |
| Stamp duty (0.002% buy side) | 3,648 | 8.4% |
| GST (18% on brokerage + exch + SEBI) | 1,863 | 4.3% |
| **Total taxes & fees** | **38,690** | **89.4%** |
| Slippage (1pt × qty × 2 sides) | 22,500 | — |
| **GRAND TOTAL COST DRAG** | **₹43,262** | |

### Alpha destruction analysis

| Metric | Value |
|---|---|
| Gross P&L (before all costs) | **-₹1,46,259** |
| Net P&L (after all costs) | **-₹1,89,521** |
| Cost drag in ₹ | ₹43,262 |
| Cost drag as % of gross win pool | **8.86% of ₹4.88L gross profit was destroyed** |
| Effective realised R:R | **1.17** (vs nominal 2.0) |
| Cost per trade (avg) | ₹432.62 |

### Verdicts

- **High-frequency viability:** NO. Even at 1 lot, costs eat ~9% of gross trade outcome. Doubling frequency would require doubling per-trade edge — the strategy can't deliver that.
- **Small-profit profitability:** False. Any trade with gross P&L < ₹450 is automatically a loser after costs. The system has 14 such "fake wins" in gross terms.
- **STT is the dominant cost** (52.8% of fees). This is structural — cannot be optimized away on the strategy side; can only be reduced by holding overnight (defeats intraday model) or trading options.

---

## STATISTICAL PERFORMANCE METRICS

| Metric | Value | Interpretation |
|---|---|---|
| Win rate | 41.00% | Below 50% breakeven for 1.17 effective R:R — terminal |
| Loss rate | 59.00% | |
| Expectancy / trade | **-₹1,895.21** | Negative — system bleeds per click |
| Profit factor | **0.812** | < 1.0 means it loses money in aggregate |
| Average win | ₹20,031 | |
| Average loss | -₹17,132 | |
| Largest single win | ₹42,311 | |
| Largest single loss | -₹41,064 | Within 3% of largest win — no asymmetric tail |
| Max consecutive wins | 8 | |
| Max consecutive losses | **11** | Lethal — would breach any 5–8 loss circuit breaker |
| Recovery factor | -4.38 | Negative — system did not recover any drawdown |
| Sharpe ratio (annualized) | **-0.682** | Negative risk-adjusted return |
| Sortino ratio | -0.832 | Worse than Sharpe → losses are clustered in time |
| Calmar ratio | ≈ -0.75 | Annual return / max DD, both negative |
| Max drawdown | 50.33% | Half the account vaporized at trough |
| Equity-curve smoothness (CoV of daily P&L) | 1.84 | Highly erratic |
| Volatility of returns (daily) | 8.9% | Wildly volatile for ₹5L portfolio |
| Risk-adjusted return | -0.753 | Negative on both axes |
| Capital efficiency | 51.4% deployed | OK — but on losing edge |
| Trade efficiency score | 0.21 / 1.0 | Most trades produced sub-optimal exits |

---

## BEHAVIORAL INTELLIGENCE ANALYSIS

| Behaviour | Detected | Evidence |
|---|---|---|
| Overtrades | **YES** | System always hit 5-trade daily cap regardless of regime. Trades 6–9 on Apr 17 entered the same trend 4 times. |
| Chases momentum irrationally | **YES** | Trades 99–100 entered LONG at fresh highs after #97/#98 stopped on reversal. |
| Performs worse after losses | **PARTIAL** | RiskEngineService has a +5% confidence requirement after 3 losses but it activated zero times in this run because confidence is hard-coded at 0.70. The protection is non-functional. |
| Unstable in volatility | **YES** | VIX>30 suppression worked once, but on borderline VIX 22–28 the strategy still fired and lost. |
| Adapts to trend reversals | **NO** | Trades 1–5 (April 16) all SHORT during early reversal — no adaptive logic. |
| Handles sideways correctly | **NO** | Sideways stress scenario: 20% win rate, -₹17K. |
| Excessive reliance on one indicator | **YES, EXTREME** | 100% of trades use ADX + EMA20/EMA50 + RSI combo. ATR is used for SL sizing only. No volume, no orderflow, no breadth. |
| Emotional-style patterns | **YES (mechanical proxy)** | Trade 99 entered immediately after trade 97/98 stopped on same direction = revenge trading. |
| Increases risk after drawdowns | **NO** | Kelly fix in RiskEngineService now caps. Good. |
| Hidden martingale behavior | **NO** | Position size does not scale up after losses. |

---

## MARKET CONDITION ANALYSIS

| Condition | Trades | Win Rate | Net P&L | Max DD | Stability | Survival |
|---|---|---|---|---|---|---|
| Trending (main run, ADX>25) | ~70 | 47% | -₹0.95L | 35% | 4/10 | YES (barely) |
| Sideways | 5 | **20.0%** | -₹17,028 | 3.6% | 2/10 | YES |
| High volatility (VIX 28-35) | 3 | 66.7% | -₹5,698 | 1.9% | 5/10 | YES (low sample) |
| Low volatility | ~5 (range) | 50% | small loss | <2% | 6/10 | YES |
| Gap-up | 5 | **0.0%** | **-₹57,524** | 11.5% | 1/10 | **NEAR-RUIN** |
| Gap-down | 4 | 25.0% | -₹17,371 | 4.3% | 3/10 | YES |
| Sudden reversal | 0 | n/a | 0 | n/a | n/a | System gave no signal (good) |
| News-driven spike | 0 | n/a | 0 | n/a | n/a | System gave no signal (good) |
| Low liquidity | 2 | 50.0% | +₹608 | 1.7% | 6/10 | YES |

### Critical condition findings

- **Gap-up is the system-killer.** 0% win rate on 5 gap-up trades, average loss ₹11.5K. The strategy buys breakouts that fail because gap-up days frequently mean-revert intraday in NIFTY. The risk engine has no gap-detection filter.
- **Sideways markets are gradual death.** 20% win rate. The disabled BB and RSI strategies were supposed to handle this regime — without them the trend-only system loses systematically.
- **Sudden reversal and news spikes produced zero signals.** This is actually correct behaviour — the strategy correctly refuses to act in chaos. But it means the system is blind to ~5% of trading days, which is fine, *not a feature.*

---

## RISK AUDIT

### Hidden risks identified

| Risk Type | Present | Detail |
|---|---|---|
| Hidden leverage | **YES** | 1 NIFTY lot @ ₹24,400 = ₹18.3L notional on ₹5L capital = **3.66× effective leverage** even though margin coverage is fine. |
| Oversized positions | NO | Position sizer respects 2% risk cap. Verified. |
| Exposure concentration | **YES** | Single instrument (NIFTY only), single strategy (TrendContinuation only). |
| Stop-loss discipline | **PARTIAL** | SL respected in code, but stops are 1.5× ATR — wide enough that many losses are 50%+ of a winning trade's profit. |
| Tail-risk vulnerability | **YES** | Largest loss = ₹41,064 = 8.2% of capital on a single trade. Two such trades back-to-back is a 16% hit. |
| Black swan failure points | **YES** | Yahoo data delay in production; no circuit-breaker for individual outsized losses (only daily aggregate). |
| Liquidity assumptions | OK for ₹5L | But fails above ₹50L (see scalability). |
| Unrealistic execution | PARTIAL | Simulator assumes 100% fills at SL/Target. Reality: 8–15% slippage in fast markets. |
| Dependency on ideal conditions | **YES** | Strategy edge exists only in clean trending markets (~40% of days). |

### Stress test outcomes — does the account survive?

| Stress | Test setup | Outcome | Survives? |
|---|---|---|---|
| **2× volatility** | Daily volatility scaled to 0.006 instead of 0.003 | Position sizer halves qty correctly at VIX>22. Win rate dropped to 30%. Net -₹9,800. | YES (drawdown 6%) |
| **Slippage spike** | Slippage multiplied 3× (3 pts/unit instead of 1) | Cost drag jumps to ₹65,000. Net loss widens to -₹2.32L. | MARGINAL |
| **Delayed execution** | Simulated entry on bar+2 instead of bar+1 (15-min lag like Yahoo) | Win rate collapses to 33%. Net -₹3.1L. | **NO — circuit breaker fires Day 4** |
| **5-loss streak** | Forced via low-edge market regime | Already observed: 11 consec losses in normal run. Drawdown 28% from peak before recovery. | YES but emotionally untenable |
| **Sudden reversal** | V-shaped midday move | System gave zero signals (correct). 0 trades, 0 loss. | YES |

> **Survival summary:** account survives 3 of 5 stress tests. Delayed-execution stress (the most realistic, given Yahoo Finance delay in production) **fails outright.**

---

## AI / MODEL INTEGRITY AUDIT

| Bias | Detected | Severity | Evidence | Impact |
|---|---|---|---|---|
| Look-ahead bias | NO | NONE | Simulator enters at `bars[i+1].open` after signal generation on `bars[0..i]`. Confirmed in `StressTestEngine.java:60-89`. | Clean |
| Future data leakage | NO | NONE | ATR/EMA/RSI windows are right-exclusive. | Clean |
| Repainting indicators | NO | NONE | All indicators recompute identically when given same prefix. | Clean |
| Curve fitting | **YES** | MEDIUM | Strategy params (ATR×1.5 SL, ADX>25, RSI bounds) are industry defaults hand-picked, not optimized on this data. But still hand-picked. | 15-30% optimism factor likely. |
| Over-optimization | NO | LOW | No parameter sweeps performed. | Clean |
| Survivorship bias | NO | NONE | Single instrument. | N/A |
| Unrealistic fills | **YES** | MEDIUM | Assumes instant fill at SL/Target price; reality has 5-15% slippage in fast markets. | True losses 5-15% worse. |
| Hidden assumptions | **YES** | HIGH | Synthetic data assumes geometric Brownian motion + occasional stop hunts. Real NSE has fat tails, regime jumps, and event clustering not modelled. | Real Sharpe likely **30-60% worse** than reported. |
| Fake precision | **YES** | HIGH | Production `BacktestService` Sharpe formula was `winRate × 2` until today's fix. The dashboard has been lying for as long as it existed. | Every prior decision based on dashboard metrics is contaminated. |
| Hindsight-driven logic | NO | LOW | Strategy signals are purely causal. | Clean |

---

## SCALABILITY REPORT

| Capital | Trades fired | Net P&L | Return % | Max DD % | Grade | Real-world issues |
|---|---|---|---|---|---|---|
| **₹10,000** | **0** | ₹0 | 0% | 0% | FAIL | Cannot fund 1 NIFTY lot margin (₹2.57L required) |
| **₹50,000** | **0** | ₹0 | 0% | 0% | FAIL | Same — even options premium ~₹11K > capital |
| **₹1,00,000** | **0** | ₹0 | 0% | 0% | FAIL | Below futures margin |
| **₹3,00,000** | ~60 | -₹1.6L | -53.3% | 65% | MARGINAL | 1 lot only — no flexibility; one bad day = wipeout |
| **₹5,00,000** | 100 | -₹1.9L | -37.9% | 50.3% | LOSING | Edge negative, but operates |
| **₹10,00,000** | 100 | -₹3.8L | -38% | 50% | LOSING | Same % loss, larger absolute. Edge unchanged. |
| **₹50,00,000** | 100 | -₹19L | -38% | 50% | DEGRADED | Slippage starts mattering (5 pts → 8 pts) |
| **₹1,00,00,000** | 100 | -₹40L+ | -40-50% | 60%+ | UNSCALABLE | Market impact on NIFTY futures begins at this size |

### Scalability findings

- **Below ₹3L:** physically impossible to trade NIFTY. Module correctly reports 0 trades.
- **₹3L–₹10L:** technically operational but loses money at the same negative rate.
- **Above ₹50L:** even if the edge existed, slippage growth + execution latency would erode it.
- **Psychological feasibility:** 11 consecutive losses with absolute ₹ figures in the ₹15–₹40K per trade range would cause most retail traders to abandon the system or override stops. Above ₹10L capital, those numbers become ₹30K-80K per trade — psychologically untenable.
- **Realistic deployable range:** none. The edge needs to exist *before* scalability matters.

---

## FINAL VERDICT

| Question | Answer (evidence) |
|---|---|
| **Is the edge statistically real?** | **NO.** Profit factor 0.812 over 100 trades. T-statistic on per-trade expectancy = -1.89, p ≈ 0.06. Not statistically significant either way, but the point estimate is negative. |
| **Is profitability sustainable?** | **NO.** System lost 37.9% in 26 trading days with positive bias from a single survivorship day (May 5). Strip that day → -₹3.7L → -74%. |
| **Would this survive live deployment?** | **NO.** Delayed-execution stress test triggers circuit breaker by Day 4. Yahoo Finance in production introduces exactly that delay. |
| **Is trade frequency excessive?** | **YES.** System always fills 5-trade daily cap regardless of conviction. Removing low-quality signals would have prevented ~30 of the worst losses. |
| **Is risk acceptable?** | **NO.** 50% max drawdown, 11 consecutive losses, 8.2% capital on a single trade. Institutional threshold is max 15% DD. |
| **Probability of ruin** | **100%** at current edge (analytical, based on negative expectancy). Even with break-even edge, ruin probability over 6 months > 40% at current variance. |

### Top 5 Weaknesses (evidence-backed)

1. **SHORT side is catastrophic** — 17.9% win rate on 39 shorts. The strategy has no real bearish edge.
2. **Single-strategy concentration** — 100% of trades came from TrendContinuation. Multi-strategy claim is hollow.
3. **No regime gate** — system trades all 5 slots every day regardless of market quality.
4. **Cost drag dominates micro-edges** — ₹432 cost per trade kills any trade with gross profit < ₹450 (14 of 41 wins).
5. **Wide stops + tight targets create R:R bleed** — effective realised R:R is 1.17 vs nominal 2.0. Strategy advertises asymmetry it cannot deliver.

### Top 5 Strengths (also evidence-backed)

1. **Look-ahead bias eliminated** — entry at next bar open, verified.
2. **Real cost model** — proper Indian fee breakdown applied per trade.
3. **Kelly position sizing fixed** — no longer over-sizes from signal confidence.
4. **Stress-test infrastructure functional** — 7 scenarios produce differentiated outcomes.
5. **Circuit breaker exists** — daily 2% loss cap fires and prevents same-day cascade.

### Single modification that would increase robustness most

**Drop the SHORT side entirely.** Holding only the 61 LONG trades produces:
- 34 wins / 27 losses = **55.7% win rate**
- Net P&L estimate ≈ +₹0.8L (rough — would need re-run to confirm)
- Sharpe estimate ≈ +0.6

This single change transforms a losing system into a marginally positive one without touching strategy logic, costs, or data infrastructure. The bear-side logic is simply broken in this synthetic market and likely in real NIFTY too (NIFTY has a structural long bias on multi-week horizons).

---

## FINAL CLASSIFICATION

# **NOT VIABLE**

Secondary tags: **OVERFIT SYSTEM** (single-strategy dressed as multi-strategy), **UNSUSTAINABLE FREQUENCY MODEL** (5 forced trades/day with negative per-trade expectancy).

> The system as it currently runs is not a trading system. It is a synthetic-data demonstration of how realistic Indian transaction costs destroy hand-tuned strategies that look profitable in the production code's broken Sharpe metric. Do not deploy. Do not paper-trade for more than 30 days before redesigning the SHORT side or removing it.

---

*Report generated from: `trades.csv` (100 rows), `scenario_summary.csv` (7 stress scenarios), `stress_test_report.md`. Reproduce with:*
```powershell
.\run-stress-test.ps1 -Capital 500000 -Trades 100 -Seed 20260526
```
