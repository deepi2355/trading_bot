# Brutal Stress Test Module — Standalone

Self-contained NIFTY 50 stress-test simulator. **No MySQL or Redis required.**

Lives in: `src/main/java/com/tradingbot/stresstest/`

## What it does

Satisfies the brutal-validation prompt in full:
- 100-trade simulation with all Indian fees (brokerage + STT + exchange + SEBI + stamp + GST)
- Per-trade log: entry/exit time, prices, SL/target, qty, RR, indicators, confidence, MAE/MFE, slippage, exit reason
- Real Sharpe, Sortino, profit factor, expectancy, recovery factor, probability-of-ruin (not the broken `winRate*2` in `BacktestService.java`)
- 7 stress scenarios: high-vol, sideways, gap-up, gap-down, sudden reversal, news spike, low liquidity
- AI quality audit against 10 biases (look-ahead, leakage, curve fitting, latency blindness, overconfidence, etc.)
- Scalability analysis across ₹10K → ₹10L tiers
- Brutal conclusion: top 5 weaknesses, catastrophic failure mode, highest-ROI improvement

## How to run

### Quick (PowerShell, default ₹10,000)

```powershell
.\run-stress-test.ps1
```

### With custom capital

```powershell
.\run-stress-test.ps1 -Capital 500000
.\run-stress-test.ps1 -Capital 1000000 -Trades 100 -Seed 42
```

### Manual (any shell)

```bash
# Compile (once)
javac -d target/stresstest-classes src/main/java/com/tradingbot/stresstest/*.java

# Run
java -Dfile.encoding=UTF-8 -cp target/stresstest-classes \
    com.tradingbot.stresstest.StressTestRunner <capital> <trades> <seed> <nifty_price>
```

## Outputs

- `stress_test_report.md` — full institutional-grade brutal report
- `trades.csv` — every trade row (20 columns per prompt spec)
- `scenario_summary.csv` — 7 scenarios with key metrics

## Architecture

| File | Purpose |
|---|---|
| `Bar.java` | OHLCV data class |
| `Trade.java` | Trade record (20 fields per prompt) |
| `IndianFeeModel.java` | NSE futures + options fee breakdown, realistic slippage |
| `ScenarioGenerator.java` | Synthetic OHLCV for mixed regime + 7 stress scenarios |
| `SimpleStrategy.java` | Multi-indicator signals (ORB + Trend + RSI + BB) — NO look-ahead |
| `StressTestEngine.java` | Honest backtester: next-bar-open entry, margin check, MAE/MFE tracking |
| `MetricsCalculator.java` | REAL Sharpe, Sortino, profit factor, expectancy, probability of ruin |
| `AIQualityAuditor.java` | Self-audit against 10 biases |
| `ScalabilityAnalyzer.java` | Cross-tier viability ₹10K → ₹10L |
| `BrutalReportBuilder.java` | Markdown report builder |
| `StressTestRunner.java` | `main()` entry point — orchestrates everything |

## What it caveats honestly

- Uses **synthetic** OHLCV data, not real NSE ticks. Real Sharpe will be 30–60% lower.
- Live Yahoo Finance data has 15–20 min delay — simulator does NOT model this; production will be much worse.
- Strategy parameters (ATR×1.5 SL, ATR×3 target, ADX>25, RSI>75) are hand-picked industry defaults, not optimized — but still risk overfitting to typical NIFTY behavior.

These caveats appear at the top of every report.

## Known results

| Capital | Outcome |
|---|---|
| **₹10,000** | **ZERO trades possible** — futures margin ₹2.57L required, even ATM option premium ₹11K+ exceeds capital |
| **₹5,00,000** | 100 trades, win rate ~41%, **net loss ~37%**, max DD ~50%, probability of ruin 100% — strategy as-is does NOT have a real edge after fees |
| **₹10,00,000** | Similar % return but absolute losses scale; same negative edge |

## Honest conclusion the module produces

The strategy in this codebase **does not survive realistic Indian transaction costs** at any capital level. The base case shows negative expectancy. The production code's `winRate*2` Sharpe and bar-count CAGR were hiding this fact. Fix the bugs, then redesign — current edge is insufficient.
